package dev.auden.metadata.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import dev.auden.library.db.TrackEditEntity
import dev.auden.metadata.SongFile
import dev.auden.metadata.SongForm
import dev.auden.metadata.editKey
import dev.auden.metadata.editRow
import androidx.media3.common.Player
import com.music.bitchord.playback.EXTRA_LOCAL_URI

/** A cover picked in the editor and not yet kept. */
sealed interface PickedCover {
    class Photo(val bitmap: Bitmap) : PickedCover
    class Address(val url: String) : PickedCover
}

/**
 * One song being edited. It lives outside the composition, so what was typed survives the activity being made
 * again while Android asks for a permission.
 */
class SongEditorSession(val song: Song) {
    class Loaded(
        /** What the song says without any edit. */
        val original: SongForm,
        val stored: TrackEditEntity?,
        /** Null for a song that has no file the app can tag. */
        val file: SongFile?,
        /** Whether removing the edit would change what is read: not once the file says the same itself. */
        val restorable: Boolean,
    )

    val key: String = song.editKey()
    val localUri: String? = song.localUri
        ?: song.videoId.takeIf { it.startsWith("content:") || it.startsWith("file:") }

    var loaded by mutableStateOf<Loaded?>(null)
    var form by mutableStateOf(SongForm())
    var picked by mutableStateOf<PickedCover?>(null)

    /** The row for what the fields say, with [cover] as its cover. */
    fun row(cover: String?): TrackEditEntity? = loaded?.let { editRow(it.original, form, cover, key, localUri) }

    val storedCover: String? get() = loaded?.stored?.cover

    val changed: Boolean
        get() {
            val state = loaded ?: return false
            return picked != null || row(storedCover)?.copy(updatedAt = 0) != state.stored?.copy(updatedAt = 0)
        }

    /** Whether there is anything to write into the file. */
    val differs: Boolean get() = picked != null || row(storedCover) != null
}

object SongEditorRequest {
    var pending by mutableStateOf<SongEditorSession?>(null)
        private set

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
