package dev.auden.metadata.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import dev.auden.library.db.TrackEditEntity
import dev.auden.metadata.CoverImages
import dev.auden.metadata.EditorFields
import dev.auden.metadata.FileLeftDamaged
import dev.auden.metadata.SaveChoices
import dev.auden.metadata.SongEditStore
import dev.auden.metadata.SongFile
import dev.auden.metadata.SongFiles
import dev.auden.metadata.SongForm
import dev.auden.metadata.editKey
import dev.auden.metadata.editRow
import dev.auden.metadata.edited
import dev.auden.metadata.keeping
import dev.auden.metadata.saveChoices
import dev.auden.metadata.tagChanges
import androidx.media3.common.Player
import com.music.bitchord.playback.EXTRA_LOCAL_URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A cover picked in the editor and not yet kept. */
sealed interface PickedCover {
    class Photo(val bitmap: Bitmap) : PickedCover
    class Address(val url: String) : PickedCover
}

/**
 * One song being edited. It lives outside the composition, so what was typed survives the activity being made
 * again while Android asks for a permission, and so does the work of saving, which runs in [SongEditorRequest.work]
 * and is not cut off if the sheet goes.
 */
class SongEditorSession(val song: Song) {
    class Loaded(
        /** What the song says without any edit. */
        val original: SongForm,
        val stored: TrackEditEntity?,
        /** Null for a song that has no file the app can tag. */
        val file: SongFile?,
        /** Whether the file already says the whole of [stored], so that removing the edit would change nothing. */
        val storedInFile: Boolean,
    ) {
        val restorable: Boolean get() = stored != null && !storedInFile
    }

    val key: String = song.editKey()
    val localUri: String? = song.localUri
        ?: song.videoId.takeIf { it.startsWith("content:") || it.startsWith("file:") }

    val fields = EditorFields(song.edited().let { SongForm.of(it, null, null, null, null) })
    var loaded by mutableStateOf<Loaded?>(null)
        private set
    var picked by mutableStateOf<PickedCover?>(null)

    /** What the installed sources say the song might be; null until they have answered once. */
    var matches by mutableStateOf<List<Song>?>(null)

    /** The cover search: what is asked for (null until it is first opened), and what came of [coversFor]. */
    var coverQuery by mutableStateOf<String?>(null)
    var covers by mutableStateOf<List<String>?>(null)
    var coversFor: String? = null

    var busy by mutableStateOf(false)
    var failure by mutableStateOf<Int?>(null)

    /** Saved: the sheet has only to go. */
    var done by mutableStateOf(false)
        private set

    private val storedCover: String? get() = loaded?.stored?.cover

    /** The row for what the fields say, with [cover] as its cover. */
    private fun row(cover: String?): TrackEditEntity? =
        loaded?.let { editRow(it.original, fields.form, cover, key, localUri) }

    fun choices(): SaveChoices {
        val state = loaded ?: return SaveChoices()
        return saveChoices(
            form = fields.form,
            row = row(storedCover),
            stored = state.stored,
            newCover = picked != null,
            hasFile = state.file != null,
            storedInFile = state.storedInFile,
        )
    }

    /** Whether closing would lose something. */
    val unsaved: Boolean get() = if (loaded == null) fields.touched.isNotEmpty() else choices().onlyAuden

    /** Reads the file, its tags and the stored edit, all of it off the main thread. */
    suspend fun read(context: Context): Loaded = withContext(Dispatchers.IO) {
        SongFiles.recoverPending(context)
        val file = SongFiles.of(context, song)
        val tags = file?.let { SongFiles.tags(context, it) }
        val original = SongForm.of(song, tags?.albumArtist, tags?.genre, tags?.year, tags?.disc)
        val stored = SongEditStore.rowFor(context, song)
        val inFile = stored != null && file != null && fileSays(context, file, stored)
        Loaded(original, stored, file, inFile)
    }

    fun show(context: Context, read: Loaded) {
        val edit = read.stored?.let { SongEditStore.editOf(context, it) }
        fields.settle(edit?.let { read.original.with(it) } ?: read.original)
        loaded = read
    }

    /** The reference the chosen cover is stored under, keeping a new one first; null is the song's own. */
    private suspend fun keptCover(context: Context): String? {
        val bitmap = when (val cover = picked) {
            null -> return storedCover
            is PickedCover.Photo -> cover.bitmap
            is PickedCover.Address -> requireNotNull(CoverImages.load(context, cover.url)) { "cover unavailable" }
        }
        return SongEditStore.keepCover(context, CoverImages.squareJpeg(bitmap))
    }

    private fun work(job: suspend () -> Unit) {
        busy = true
        SongEditorRequest.work.launch {
            try {
                withContext(NonCancellable) { job() }
            } finally {
                busy = false
            }
        }
    }

    /** Keeps the edit in Auden, leaving the file alone. */
    fun saveInAuden(context: Context) = work {
        runCatching { SongEditStore.store(context, song, row(keptCover(context))) }
            .onSuccess { done = true }
            .onFailure {
                Log.w(TAG, "could not save the edit", it)
                failure = R.string.edit_info_cover_failed
            }
    }

    fun restore(context: Context) = work {
        runCatching { SongEditStore.store(context, song, null) }
            .onSuccess { done = true }
            .onFailure { Log.w(TAG, "could not restore the song", it) }
    }

    /** Writes the fields into the file's tags and keeps them in Auden too. Android has allowed it by now. */
    fun saveInFile(context: Context, onRewritten: (uri: String, audioInPlace: Boolean) -> Unit) {
        val state = loaded ?: return
        val file = state.file ?: return
        work {
            val cover = runCatching { keptCover(context) }.getOrElse {
                failure = R.string.edit_info_cover_failed
                return@work
            }
            val row = row(cover) ?: return@work
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    SongEditStore.coverFile(context, row.cover)?.readBytes()
                }
                check(row.cover == null || bytes != null) { "cover missing" }
                SongFiles.write(context, file) { tagChanges(row, bytes).keeping(it, state.original) }
            }.onSuccess { inPlace ->
                SongEditStore.store(context, song, row)
                onRewritten(file.uri.toString(), inPlace)
                Toast.makeText(context, R.string.edit_info_updated, Toast.LENGTH_SHORT).show()
                done = true
            }.onFailure {
                Log.w(TAG, "could not write ${file.uri}", it)
                failure = if (it is FileLeftDamaged) R.string.edit_info_write_damaged else R.string.edit_info_write_failed
            }
        }
    }

    /** Whether [file] already carries the whole of [stored], so that Auden's own copy of it adds nothing. */
    private suspend fun fileSays(context: Context, file: SongFile, stored: TrackEditEntity): Boolean {
        val cover = SongEditStore.coverFile(context, stored.cover)?.readBytes()
        if (stored.cover != null && cover == null) return false
        return SongFiles.alreadySays(context, file, tagChanges(stored, cover))
    }

    private companion object {
        const val TAG = "SongEditor"
    }
}

object SongEditorRequest {
    var pending by mutableStateOf<SongEditorSession?>(null)
        private set

    /** Outlives every sheet. */
    internal val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun show(song: Song) {
        pending = SongEditorSession(song)
    }

    fun close() {
        pending = null
    }
}

/** Has the player read [uri] again, from where it is, when the audio in it moved. */
fun Player.reopen(uri: String) {
    val item = currentMediaItem ?: return
    if (item.mediaId != uri && item.mediaMetadata.extras?.getString(EXTRA_LOCAL_URI) != uri) return
    stop()
    prepare()
}
