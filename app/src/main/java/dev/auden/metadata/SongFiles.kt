package dev.auden.metadata

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import dev.auden.library.LibraryIndexer
import dev.auden.metadata.tags.ReadTags
import dev.auden.metadata.tags.TagChanges
import dev.auden.metadata.tags.TagEditing
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A song's file on this device, of a kind whose tags the app can write. */
class SongFile(val uri: Uri, val extension: String)

/** What Android wants before the app may change a file. */
sealed interface WriteAccess {
    data object Granted : WriteAccess
    class Ask(val sender: IntentSender) : WriteAccess
    data object NeedsStoragePermission : WriteAccess
}

/** The listener's own files: finding them, asking to change them and changing them through [SafeRewrite]. */
object SongFiles {

    private const val TAG = "SongFiles"

    /** How far the duration of a rewritten file may be from the one it had. */
    private const val DURATION_SLACK_US = 500_000L

    private val lock = Mutex()

    /** The file [song] is played from, or null when it is streamed or of a kind that cannot be tagged. */
    suspend fun of(context: Context, song: Song): SongFile? = withContext(Dispatchers.IO) {
        val address = song.localUri
            ?: song.videoId.takeIf { it.startsWith("content:") || it.startsWith("file:") }
            ?: Downloads.verifiedSavedUri(song.videoId)
            ?: return@withContext null
        val uri = if (address.startsWith("/")) Uri.fromFile(File(address)) else Uri.parse(address)
        val extension = nameOf(context, uri)?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (!TagEditing.handles(extension)) return@withContext null
        val readable = runCatching { context.contentResolver.openInputStream(uri)?.use { true } }.getOrNull() == true
        SongFile(uri, extension).takeIf { readable }
    }

    private fun nameOf(context: Context, uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
    }

    /** The tags of [file] that a [Song] does not carry, for the editor's fields. */
    class FileTags(val albumArtist: String?, val genre: String?, val year: Int?, val disc: Int?)

    suspend fun tags(context: Context, file: SongFile): FileTags = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, file.uri)
            fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            FileTags(
                albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                genre = text(MediaMetadataRetriever.METADATA_KEY_GENRE),
                year = (text(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: text(MediaMetadataRetriever.METADATA_KEY_DATE))
                    ?.take(4)?.toIntOrNull()?.takeIf { it > 1000 },
                disc = text(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.toIntOrNull(),
            )
        } catch (e: Exception) {
            FileTags(null, null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Whether [file] may be written now, and what to ask for when not. */
    fun access(context: Context, file: SongFile): WriteAccess {
        val media = file.uri.authority == MediaStore.AUTHORITY
        if (media && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Only items of the media collections can be asked about; for anything else the write itself tells.
            return runCatching {
                WriteAccess.Ask(MediaStore.createWriteRequest(context.contentResolver, listOf(file.uri)).intentSender)
            }.getOrElse { WriteAccess.Granted }
        }
        if (media && Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            return try {
                context.contentResolver.openFileDescriptor(file.uri, "rw")?.close()
                WriteAccess.Granted
            } catch (e: SecurityException) {
                (e as? RecoverableSecurityException)?.let { WriteAccess.Ask(it.userAction.actionIntent.intentSender) }
                    ?: WriteAccess.Granted
            } catch (e: Exception) {
                WriteAccess.Granted
            }
        }
        val old = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        val held = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        return if (old && !held) WriteAccess.NeedsStoragePermission else WriteAccess.Granted
    }

    private class ContentTarget(private val resolver: ContentResolver, private val uri: Uri) : RewriteTarget {
        override val id: String get() = uri.toString()

        override fun open(): InputStream = requireNotNull(resolver.openInputStream(uri)) { "cannot read $uri" }

        override fun overwrite(from: File) {
            // In place, without emptying it first: the song may be playing from it.
            val descriptor = try {
                resolver.openFileDescriptor(uri, "rw")
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (descriptor != null) {
                descriptor.use { FileOutputStream(it.fileDescriptor).use { out -> overwriteInPlace(out.channel, from) } }
            } else {
                requireNotNull(resolver.openOutputStream(uri, "wt")) { "cannot write $uri" }
                    .use { out ->
                        from.inputStream().use { it.copyTo(out) }
                        out.flush()
                        // The copies are deleted once this returns, so it has to be on the disk by then.
                        (out as? FileOutputStream)?.fd?.sync()
                    }
            }
        }
    }

    private fun target(context: Context, uri: Uri): RewriteTarget =
        if (uri.scheme == ContentResolver.SCHEME_FILE) PlainFileTarget(File(requireNotNull(uri.path)))
        else ContentTarget(context.contentResolver, uri)

    private fun rewrite(context: Context) = SafeRewrite(File(context.filesDir, "metadata-rewrite"))

    /** Whether [file]'s own tags already say everything [changes] would write. False when it cannot be read. */
    suspend fun alreadySays(context: Context, file: SongFile, changes: TagChanges): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            requireNotNull(context.contentResolver.openFileDescriptor(file.uri, "r")).use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    TagEditing.says(TagEditing.read(input.channel, file.extension), changes)
                }
            }
        }.getOrDefault(false)
    }

    /**
     * Writes what [ask] wants, given the tags the file has now, into [file]'s tags. The file is left exactly as it was when this throws, except for
     * [FileLeftDamaged], after which the app keeps the original and writes it back later.
     *
     * @return whether the audio stayed where it was, so whatever is playing it can carry on as it is.
     */
    suspend fun write(context: Context, file: SongFile, ask: (ReadTags) -> TagChanges): Boolean = withContext(Dispatchers.IO) {
        val inPlace = lock.withLock {
            var audioInPlace = true
            var changes = TagChanges()
            rewrite(context).run(
                target = target(context, file.uri),
                build = { original, edited ->
                    changes = ask(TagEditing.read(original, file.extension))
                    val plan = TagEditing.plan(original, file.extension, changes)
                    audioInPlace = plan.audioInPlace
                    edited.outputStream().buffered().use { plan.apply(original, it) }
                },
                check = { original, edited -> verify(original, edited, file.extension, changes) },
            )
            audioInPlace
        }
        rescan(context, file.uri)
        inPlace
    }

    /** The new file has to say what was asked and still be audio that runs as long as it did. */
    private fun verify(original: File, edited: File, extension: String, changes: TagChanges) {
        check(TagEditing.says(TagEditing.read(edited, extension), changes)) { "the tags did not read back" }
        val before = audioDuration(original)
        val after = requireNotNull(audioDuration(edited)) { "no readable audio" }
        if (before != null && before > 0) {
            check(abs(after - before) <= DURATION_SLACK_US) { "duration changed from $before to $after" }
        }
    }

    /** The length in microseconds of the first audio track, 0 when unstated; null when there is none to read. */
    private fun audioDuration(file: File): Long? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            (0 until extractor.trackCount)
                .firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.let { index ->
                    val format = extractor.getTrackFormat(index)
                    extractor.selectTrack(index)
                    val sample = java.nio.ByteBuffer.allocate(1 shl 20)
                    check(extractor.readSampleData(sample, 0) > 0) { "no samples" }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                }
        } catch (e: Exception) {
            Log.w(TAG, "${file.name} is not readable audio", e)
            null
        } finally {
            extractor.release()
        }
    }

    /** Tells Android and the library that the file says something else now. */
    private suspend fun rescan(context: Context, uri: Uri) {
        runCatching {
            val path = if (uri.scheme == ContentResolver.SCHEME_FILE) {
                uri.path
            } else {
                context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }
            if (path != null) MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
            context.contentResolver.notifyChange(uri, null)
        }
        runCatching { LibraryIndexer.sync(context) }.onFailure { Log.w(TAG, "re-index after a write failed", it) }
    }

    /**
     * Writes originals back over files a rewrite was cut off in. One the app may no longer write keeps its copy
     * until the next rewrite of it, which recovers it first.
     */
    suspend fun recoverPending(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val rewrite = rewrite(context)
            for (id in rewrite.pending()) {
                runCatching { rewrite.recover(target(context, Uri.parse(id))) }
                    .onFailure { Log.w(TAG, "could not restore $id yet", it) }
            }
        }
    }
}
