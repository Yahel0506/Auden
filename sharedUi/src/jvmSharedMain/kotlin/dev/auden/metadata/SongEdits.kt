package dev.auden.metadata

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.EntityType

/**
 * What the listener changed about one song. Only the changed fields are set: null is "as the song says",
 * an empty text or a zero number is "cleared".
 */
data class SongEdit(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    /** A cover the player can load: a file of this app's, or an address. */
    val cover: String? = null,
) {
    val isEmpty: Boolean
        get() = this == NONE

    private companion object {
        val NONE = SongEdit()
    }
}

/**
 * One stored edit and the names a song may be asked for under: its stable key (video id, or file uri) and, for
 * a song that is also a file, that file's uri.
 */
data class KeyedSongEdit(val key: String, val localUri: String?, val edit: SongEdit)

/**
 * The edits in force, in memory.
 *
 * An edit is how a song is shown, never what it is: every [Song] kept, matched to a source or sent to another
 * device carries the original fields, and [edited] is applied where a song is put in front of someone. Reading
 * it in a composition subscribes to it, so a saved edit redraws what shows the song.
 */
object SongEdits {
    private val flow = MutableStateFlow<Map<String, SongEdit>>(emptyMap())

    /** Every edit, under each name its song answers to. */
    val all: StateFlow<Map<String, SongEdit>> = flow.asStateFlow()

    // The same map as snapshot state, which is what a composable reading [edited] subscribes to.
    private var snapshot by mutableStateOf<Map<String, SongEdit>>(emptyMap())

    /** Replaces everything held with [edits]; where two name the same song, the later one wins. */
    fun publish(edits: List<KeyedSongEdit>) {
        val index = HashMap<String, SongEdit>()
        for (row in edits) {
            if (row.edit.isEmpty) continue
            row.localUri?.let { index[it] = row.edit }
            index[row.key] = row.edit
        }
        snapshot = index
        flow.value = index
    }

    /** The edit of a song known by [videoId] and, if it is a file, [localUri]. */
    fun of(videoId: String, localUri: String? = null): SongEdit? {
        val index = snapshot
        if (index.isEmpty()) return null
        return index[videoId] ?: localUri?.let(index::get)
    }
}

/** The name an edit is stored under: the video id, or the file's uri for a song that has no id of its own. */
fun Song.editKey(): String =
    videoId.takeUnless { it.isBlank() || it.startsWith("content:") || it.startsWith("file:") } ?: localUri ?: videoId

/** [this] with [edit] laid over it. */
fun Song.with(edit: SongEdit): Song {
    val newArtist = edit.artist ?: artist
    return copy(
        title = edit.title?.takeIf { it.isNotBlank() } ?: title,
        artist = newArtist,
        // The per-artist links name the old credits.
        artists = if (newArtist != artist) emptyList() else artists,
        albumName = if (edit.album == null) albumName else edit.album.ifBlank { null },
        thumbnailUrl = edit.cover ?: thumbnailUrl,
        localGenre = if (edit.genre == null) localGenre else edit.genre.ifBlank { null },
        trackNumber = if (edit.trackNumber == null) trackNumber else edit.trackNumber.takeIf { it > 0 },
        discNumber = if (edit.discNumber == null) discNumber else edit.discNumber.takeIf { it > 0 },
    )
}

/**
 * The song as the listener wants to read it. For showing and sorting only: what is stored, matched or shared
 * stays the song as it came.
 */
fun Song.edited(): Song = SongEdits.of(videoId, localUri)?.let(::with) ?: this

/** A card for a song, drawn with the listener's edit. */
fun ShelfItem.edited(): ShelfItem {
    val edit = videoId?.let { SongEdits.of(it, localUri) } ?: return this
    return copy(title = edit.title?.takeIf { it.isNotBlank() } ?: title, thumbnailUrl = edit.cover ?: thumbnailUrl)
}

/** A song among the recent searches, drawn with the listener's edit; its second line is its artist. */
fun SearchHistoryEntity.edited(): SearchHistoryEntity {
    val edit = (if (entityType == EntityType.TRACK) SongEdits.of(id) else null) ?: return this
    return copy(
        title = edit.title?.takeIf { it.isNotBlank() } ?: title,
        subtitle = edit.artist ?: subtitle,
        artworkUrl = edit.cover ?: artworkUrl,
    )
}
