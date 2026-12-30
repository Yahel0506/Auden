package com.music.bitchord.data.feedback

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.Mp4LocationData
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** The one video a report can carry: how long it may be, and how it is made small enough for Discord. */
object FeedbackVideo {
    const val MAX_SECONDS = 30

    /** A recording stopped at the thirtieth second runs a little over it. */
    private const val SLACK_MS = 999L
    private const val AUDIO_BITRATE = 192_000L
    private const val MAX_BITRATE = 2_500_000L
    private const val MIN_BITRATE = 300_000L

    fun durationMs(context: Context, uri: Uri): Long? = read(context, uri) {
        it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    }

    fun fits(durationMs: Long): Boolean = durationMs <= MAX_SECONDS * 1000L + SLACK_MS

    fun thumbnail(context: Context, uri: Uri): Bitmap? = read(context, uri) { it.getFrameAtTime(0) }

    private fun <T> read(context: Context, uri: Uri, block: (MediaMetadataRetriever) -> T): T? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            block(retriever)
        } finally {
            retriever.release()
        }
    }.getOrNull()

    /**
     * The video re-encoded to at most [budget] bytes, without where it was taken; null when the phone can't read or
     * encode it, or it is longer than it may be.
     */
    @OptIn(UnstableApi::class)
    suspend fun compress(context: Context, uri: Uri, budget: Long): ByteArray? {
        val duration = durationMs(context, uri)?.takeIf { it > 0 && fits(it) } ?: return null
        // A tenth is left over: the encoder only aims at the bitrate it is asked for.
        val bitrate = (budget * 8 * 1000 / duration * 9 / 10 - AUDIO_BITRATE).coerceIn(MIN_BITRATE, MAX_BITRATE)
        val shortSide = if (bitrate < 1_500_000L) 540 else 720
        val out = File.createTempFile("feedback", ".mp4", context.cacheDir)
        return try {
            val done = withContext(Dispatchers.Main) { export(context, uri, out, bitrate.toInt(), shortSide) }
            if (done) withContext(Dispatchers.IO) { out.readBytes() } else null
        } finally {
            out.delete()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun export(context: Context, uri: Uri, out: File, bitrate: Int, shortSide: Int): Boolean =
        suspendCancellableCoroutine { waiting ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                // Asking for a bitrate is also what makes it re-encode a video that is already H.264.
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                        .build(),
                )
                .setMuxerFactory(InAppMp4Muxer.Factory { entries -> entries.removeAll { it is Mp4LocationData } })
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (waiting.isActive) waiting.resume(true)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        com.music.bitchord.data.TrackLog.w("Feedback", "video not compressed: ${exportException.errorCodeName}")
                        if (waiting.isActive) waiting.resume(false)
                    }
                })
                .build()
            val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(shortSide))))
                .build()
            val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()
            waiting.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post(transformer::cancel) }
            transformer.start(composition, out.absolutePath)
        }
}
