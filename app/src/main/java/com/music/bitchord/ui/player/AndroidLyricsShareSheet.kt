package com.music.bitchord.ui.player

import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.draw.blur
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.canvas.CanvasSource
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import com.music.bitchord.ui.components.ALERT_ACTION_INSET
import com.music.bitchord.ui.components.ShareAlert
import com.music.bitchord.ui.components.ShareCapsule
import com.music.bitchord.ui.components.ShareOption
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.continuous
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.replay.cacheForSharing
import com.music.bitchord.ui.replay.saveToGallery
import com.music.bitchord.ui.replay.sendIntent
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The picked lines, drawn, with the looks the picture can take and the two things to do with it.
 *
 * One of the app's alerts ([ShareAlert]), drawn in the player's overlays.
 *
 * The render happens on a background dispatcher and the preview draws the same
 * painter — no second layout pass, no offscreen Compose, and the identical
 * pixels that the Save and Share buttons then write to disk.
 */
@Composable
internal fun AndroidLyricsShareSheet(
    hazeState: HazeState,
    request: LyricsShareRequest,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var failed by remember(request) { mutableStateOf(false) }
    var saved by remember(request) { mutableStateOf(false) }
    // The 9:16 story is what these are mostly made for, so it is where the
    // sheet opens; the card cut to its lines is one tap away.
    var story by remember(request) { mutableStateOf(true) }
    // Remembered across shares: someone who takes the mark off wants it off.
    val showLogo by AppSettings.lyricsCardLogo.collectAsStateWithLifecycle()

    // The song's animated covers, each offered as a background when it exists.
    // The player's own gradient is the default, and all there is until these
    // come back (or when neither does).
    // The player's own clip is in hand already, so it is offered from the
    // first frame; the other source fills in when its search comes back.
    var clips by remember(request) {
        mutableStateOf(
            CanvasRepository.onlineCached(request.song)?.let { mapOf(it.source to it) }.orEmpty(),
        )
    }
    LaunchedEffect(request) {
        clips = clips + runCatching { CanvasRepository.shareClipsFor(request.song) }.getOrDefault(emptyMap())
    }
    var background by remember(request) { mutableStateOf(ShareBackground.GRADIENT) }
    // Video — the song, the words sweeping with it, on the gradient or a
    // Canvas — or Image: the still card, every line lit white. Image has no
    // background choice; the clip only exists in motion.
    var asVideo by remember(request) { mutableStateOf(true) }
    val clip = background.source?.takeIf { asVideo }?.let(clips::get)?.let { found ->
        // A story is 9:16: the 3:4 rendition crops to it with less thrown away.
        if (story) found.copy(url = found.portraitUrl ?: found.url) else found
    }
    // Synced lines carry where they are sung: the share becomes a video of
    // that stretch of the song, each line lighting up as the vocal reaches it.
    val timeline = remember(request) { shareTimeline(request.lines) }
    // Nothing would move in a video with no vocal to follow and no clip.
    val videoPossible = timeline != null || clips.isNotEmpty()
    val isVideo = asVideo && (clip != null || timeline != null)
    // Saving runs from the tap until the file is in the gallery: the export,
    // then the copy. "Saved!" only once both are done.
    var saving by remember(request) { mutableStateOf(false) }

    // The card laid out once and drawable at any moment of the song: the
    // preview runs it on the song's own clock, so what is shared is what was
    // seen. The last one drawn stays up while the next look is made, so a
    // change of look never blanks the preview.
    var drawn by remember(request) { mutableStateOf<DrawnCard?>(null) }
    val look = listOf(story, showLogo, background, asVideo, clip)
    // Save and Share only ever send the look that is chosen now.
    val ready = drawn?.look == look
    LaunchedEffect(request, look) {
        failed = false
        saved = false
        try {
            val paint = lyricsCardPainter(context, request, story, showLogo, transparent = clip != null)
            val still = withContext(Dispatchers.Default) { paint.render(null) }
            drawn = DrawnCard(look, still, paint, clip, moving = isVideo)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    // One export per look, reused by Save and Share alike.
    var exporting by remember(request) { mutableStateOf(false) }
    var exportProgress by remember(request) { mutableStateOf<Int?>(null) }
    var exported by remember(request) { mutableStateOf<Pair<Any, File>?>(null) }
    suspend fun videoFile(): File? {
        val cut = listOf(clip, story, showLogo)
        exported?.takeIf { it.first == cut && it.second.exists() }?.let { return it.second }
        exporting = true
        exportProgress = 0
        return try {
            // The export lays its own background — the clip, or the backdrop —
            // so the card it is handed is always the bare one.
            val overlay = lyricsCardPainter(context, request, story, showLogo, transparent = true)
            exportLyricsVideo(context, request, clip, overlay, portrait = story) { progress ->
                exportProgress = progress
            }?.also { exported = cut to it }
        } finally {
            exporting = false
            exportProgress = null
        }
    }

    // What Image shows is the gradient; the clip chosen comes back with Video.
    val motionPossible = asVideo && videoPossible
    val shown = if (motionPossible) background else ShareBackground.GRADIENT
    // Only the backgrounds this song has: the player's gradient, and whichever clips were found.
    val choices = ShareBackground.entries.filter { it.source == null || it.source in clips }
    val working = exporting || saving

    ShareAlert(
        hazeState = hazeState,
        title = stringResource(R.string.lyrics_share_title),
        onDismiss = onDismiss,
        overPlayerLive = true,
        previewHeight = PREVIEW_SCREEN_SHARE,
        options = {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = ALERT_ACTION_INSET)) {
                ShareOption(
                    icon = rememberVectorPainter(if (motionPossible) Icons.Rounded.Videocam else Icons.Rounded.Image),
                    label = stringResource(
                        if (motionPossible) R.string.lyrics_share_video else R.string.lyrics_share_image,
                    ),
                    lit = false,
                    enabled = videoPossible && !working,
                    onClick = { asVideo = !asVideo },
                )
                ShareOption(
                    icon = if (story) {
                        painterResource(R.drawable.ic_instagram)
                    } else {
                        rememberVectorPainter(Icons.Rounded.CropLandscape)
                    },
                    label = stringResource(
                        if (story) R.string.lyrics_share_shape_story else R.string.lyrics_share_shape_card,
                    ),
                    lit = false,
                    enabled = !working,
                    onClick = { story = !story },
                )
                ShareOption(
                    icon = rememberVectorPainter(
                        if (shown.source == null) Icons.Rounded.Palette else Icons.Rounded.Movie,
                    ),
                    label = stringResource(shown.label),
                    lit = shown.source != null,
                    enabled = motionPossible && choices.size > 1 && !working,
                    onClick = { background = choices[(choices.indexOf(background) + 1) % choices.size] },
                )
                ShareOption(
                    icon = painterResource(R.drawable.ic_logo),
                    label = stringResource(R.string.lyrics_share_logo),
                    lit = showLogo,
                    enabled = !working,
                    checked = showLogo,
                    onClick = { AppSettings.setLyricsCardLogo(!showLogo) },
                )
            }
            if (failed) {
                Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        },
        actions = {
            // Ahead of the player's own back handlers, so back closes this before the lyrics under it.
            PlayerBackHandler(enabled = true, onBack = animatedExit(onDismiss))
            ShareCapsule(
                label = stringResource(R.string.share),
                icon = SfIcons.Share,
                emphasised = true,
                enabled = ready && !working,
                busy = exporting && !saving,
                progress = if (exporting && !saving) exportProgress else null,
                onClick = {
                    val card = drawn?.takeIf { ready }?.still
                    if (card != null) {
                        haptics.play(Haptic.Tap)
                        scope.launch {
                            val send = if (isVideo) {
                                videoFile()?.let { shareVideoIntent(context, it) }
                            } else {
                                cacheForSharing(context, card, LYRICS_FILE_NAME)?.let(::sendIntent)
                            }
                            if (send == null) {
                                failed = true
                                saved = false
                            } else {
                                context.startActivity(
                                    Intent.createChooser(send, context.getString(R.string.share_your_lyrics)),
                                )
                            }
                        }
                    }
                },
            )
            ShareCapsule(
                label = stringResource(R.string.save),
                icon = SfIcons.Download,
                emphasised = false,
                enabled = ready && !working,
                // Until the file is in the gallery the button says it's working;
                // once it is, a check and "Saved!".
                busy = saving,
                progress = if (saving) exportProgress else null,
                done = saved,
                onClick = {
                    val card = drawn?.takeIf { ready }?.still
                    if (card != null) {
                        haptics.play(Haptic.Tap)
                        saved = false
                        saving = true
                        scope.launch {
                            val done = try {
                                if (isVideo) {
                                    val video = videoFile()
                                    video != null && saveVideoToGallery(context, video, request.song.title)
                                } else {
                                    saveToGallery(context, card, request.song.title, LYRICS_FILE_PREFIX)
                                }
                            } finally {
                                saving = false
                            }
                            if (!done) failed = true
                            saved = done
                        }
                    }
                },
            )
        },
    ) {
        val card = drawn
        // The card is only as tall as its lines, so the frame follows it: a
        // strip comes out wide, a full verse narrow, inside the slot either way.
        val ratio = card?.let { it.still.width.toFloat() / it.still.height } ?: (9f / 16f)
        val frame = Modifier
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(18.dp).continuous())
        if (card == null) {
            Box(
                modifier = frame.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!failed) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                }
            }
        } else {
            Box(modifier = frame, contentAlignment = Alignment.Center) {
                val behind = card.clip
                if (behind != null) {
                    // The clip live under the card, blurred and dimmed the way the
                    // export draws it.
                    CanvasArtworkPlayer(
                        canvas = behind,
                        isPlaying = true,
                        modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR),
                    )
                    // As dark as the export's: about the player's own backdrop.
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                }
                // Words move only over what will be shared as a video.
                CardPreview(card.painter, card.still, timeline.takeIf { card.moving }, Modifier.matchParentSize())
                if (exporting) ExportSpinner(exportProgress)
            }
        }
    }
}

/** A card as last drawn, and the look it was drawn for. */
private class DrawnCard(
    val look: Any,
    val still: Bitmap,
    val painter: LyricsCardPainter,
    val clip: CanvasArtwork?,
    val moving: Boolean,
)

/**
 * Two names, deliberately not the Replay's.
 *
 * The cache name so a replay share and a lyrics share cannot overwrite each
 * other while the receiving app is still reading the first, and the gallery
 * prefix so a saved card in the pictures folder says which feature produced it.
 */
private const val LYRICS_FILE_NAME = "lyrics.png"

/**
 * What the card sits on: the player's gradient, or one of the song's animated
 * covers — which turns Save and Share into a video.
 */
private enum class ShareBackground(@param:StringRes val label: Int, val source: CanvasSource?) {
    GRADIENT(R.string.lyrics_share_gradient, null),
    APPLE(R.string.lyrics_share_apple_canvas, CanvasSource.APPLE),
    SPOTIFY(R.string.lyrics_share_spotify_canvas, CanvasSource.SPOTIFY),

    /** The player's clip when it came from Tidal or the community index: offered only then. */
    OTHER(R.string.lyrics_share_canvas, CanvasSource.OTHER),
}

/** Over the preview while the video is being made. */
@Composable
private fun ExportSpinner(progress: Int? = null) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null && progress > 0) {
            CircularProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp,
                color = Color.White,
            )
            Text(
                text = "$progress%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

/**
 * The card as the video will play it: [painter] drawn every frame at the
 * moment of the song the loop has reached — the syllable sweep, the lifts and
 * the held words, as in the player. The still [card] when there's no vocal to
 * follow, or until the painter is ready.
 */
@Composable
private fun CardPreview(
    painter: LyricsCardPainter?,
    card: Bitmap,
    timeline: ShareTimeline?,
    modifier: Modifier,
) {
    val description = stringResource(R.string.your_lyrics_card)
    if (painter == null || timeline == null) {
        Image(bitmap = card.asImageBitmap(), contentDescription = description, modifier = modifier)
        return
    }
    var elapsedNanos by remember(painter, timeline) { mutableLongStateOf(0L) }
    LaunchedEffect(painter, timeline) {
        val start = withFrameNanos { it }
        val lengthNanos = ((timeline.durationMs + PREVIEW_REST_MS).coerceAtLeast(1L)) * 1_000_000L
        while (true) withFrameNanos { elapsedNanos = (it - start) % lengthNanos }
    }
    val previewBitmap = remember(painter) {
        Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888)
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        val elapsedUs = elapsedNanos / 1000L
        val at = timeline.trackMsAt(elapsedUs)
        painter.render(at, previewBitmap)
        drawImage(
            image = previewBitmap.asImageBitmap(),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Low,
        )
    }
}

/** The preview's height, as a share of the screen's. */
private const val PREVIEW_SCREEN_SHARE = 0.42f

/** A beat on the finished verse before the preview loops back to the start. */
private const val PREVIEW_REST_MS = 1_200L

/** The black over the Canvas clip in the preview: the export's 60% dim. */
private const val CLIP_SCRIM = 0.4f

/** About the blur the export draws, at the preview's size. */
private val PREVIEW_BLUR = 10.dp

private const val LYRICS_FILE_PREFIX = "auden-lyrics"
