package dev.auden.metadata

import com.music.bitchord.data.model.Song
import dev.auden.library.db.TrackEditEntity
import dev.auden.metadata.tags.ReadTags
import dev.auden.metadata.tags.TagChanges

/** The fields of the editor, as text. */
data class SongForm(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val track: String = "",
    val disc: String = "",
    /** What the cover shows: an address, a file of the app's, or null for none. */
    val cover: String? = null,
) {
    fun value(field: SongField): String = when (field) {
        SongField.TITLE -> title
        SongField.ARTIST -> artist
        SongField.ALBUM -> album
        SongField.ALBUM_ARTIST -> albumArtist
        SongField.GENRE -> genre
        SongField.YEAR -> year
        SongField.TRACK -> track
        SongField.DISC -> disc
    }

    fun with(field: SongField, value: String): SongForm {
        val text = if (field.number) value.filter { it.isDigit() }.take(field.maxDigits) else value
        return when (field) {
            SongField.TITLE -> copy(title = text)
            SongField.ARTIST -> copy(artist = text)
            SongField.ALBUM -> copy(album = text)
            SongField.ALBUM_ARTIST -> copy(albumArtist = text)
            SongField.GENRE -> copy(genre = text)
            SongField.YEAR -> copy(year = text)
            SongField.TRACK -> copy(track = text)
            SongField.DISC -> copy(disc = text)
        }
    }

    /** A song cannot be left without a name. */
    val isValid: Boolean get() = title.isNotBlank()

    companion object {
        /** What the fields say for [song] as it came, plus the tags a [Song] does not carry. */
        fun of(song: Song, albumArtist: String?, genre: String?, year: Int?, disc: Int?): SongForm = SongForm(
            title = song.title,
            artist = song.artist,
            album = song.albumName.orEmpty(),
            albumArtist = albumArtist.orEmpty(),
            genre = (genre ?: song.localGenre).orEmpty(),
            year = year?.takeIf { it > 0 }?.toString().orEmpty(),
            track = song.trackNumber?.takeIf { it > 0 }?.toString().orEmpty(),
            disc = (disc ?: song.discNumber)?.takeIf { it > 0 }?.toString().orEmpty(),
            cover = song.thumbnailUrl,
        )
    }

    /** These fields with [edit] laid over them. [coverShown] is what its cover looks like. */
    fun with(edit: SongEdit): SongForm = SongForm(
        title = edit.title ?: title,
        artist = edit.artist ?: artist,
        album = edit.album ?: album,
        albumArtist = edit.albumArtist ?: albumArtist,
        genre = edit.genre ?: genre,
        year = edit.year?.let { if (it > 0) it.toString() else "" } ?: year,
        track = edit.trackNumber?.let { if (it > 0) it.toString() else "" } ?: track,
        disc = edit.discNumber?.let { if (it > 0) it.toString() else "" } ?: disc,
        cover = edit.cover ?: cover,
    )
}

enum class SongField(val number: Boolean = false, val maxDigits: Int = 0) {
    TITLE, ARTIST, ALBUM, ALBUM_ARTIST, GENRE, YEAR(true, 4), TRACK(true, 4), DISC(true, 3)
}

/**
 * The row to store so that [original] reads as [form]: only what differs, or null when nothing does.
 * [cover] is the kept picture or address chosen for it, or null to leave the song's own.
 */
fun editRow(
    original: SongForm,
    form: SongForm,
    cover: String?,
    key: String,
    localUri: String?,
    now: Long = System.currentTimeMillis(),
): TrackEditEntity? {
    fun text(field: SongField): String? =
        form.value(field).trim().takeIf { it != original.value(field).trim() }
    fun number(field: SongField): Int? = text(field)?.let { it.toIntOrNull() ?: 0 }
    val row = TrackEditEntity(
        songKey = key,
        localUri = localUri,
        // Never emptied: an empty title is the song's own.
        title = text(SongField.TITLE)?.takeIf { it.isNotEmpty() },
        artist = text(SongField.ARTIST),
        album = text(SongField.ALBUM),
        albumArtist = text(SongField.ALBUM_ARTIST),
        genre = text(SongField.GENRE),
        year = number(SongField.YEAR),
        trackNumber = number(SongField.TRACK),
        discNumber = number(SongField.DISC),
        cover = cover,
        updatedAt = now,
    )
    val changes = listOfNotNull<Any>(
        row.title ?: row.artist ?: row.album ?: row.albumArtist ?: row.genre ?: row.cover,
        row.year ?: row.trackNumber ?: row.discNumber,
    )
    return row.takeIf { changes.isNotEmpty() }
}

/**
 * These changes plus what a rewrite would otherwise lose sight of: a file with no title or artist tag is read by
 * its name, and stops being read that way as soon as one of the two is written. So the other one, and the track
 * number taken from the name, are written along with it, as the song shows them in [original].
 */
fun TagChanges.keeping(current: ReadTags, original: SongForm): TagChanges {
    if (title == null && artist == null) return this
    return TagChanges(
        title = title ?: original.title.takeIf { current.title == null && it.isNotBlank() },
        artist = artist ?: original.artist.takeIf { current.artist == null && it.isNotBlank() && it != UNKNOWN_ARTIST },
        album = album,
        albumArtist = albumArtist,
        genre = genre,
        year = year,
        track = track ?: original.track.toIntOrNull()?.takeIf { current.track == null },
        disc = disc,
        cover = cover,
    )
}

/** What a device file with no artist is listed as. */
private const val UNKNOWN_ARTIST = "Unknown Artist"

/** What [row] asks of the file's own tags; [cover] is the picture it keeps, if it has one. */
fun tagChanges(row: TrackEditEntity, cover: ByteArray?): TagChanges = TagChanges(
    title = row.title,
    artist = row.artist,
    album = row.album,
    albumArtist = row.albumArtist,
    genre = row.genre,
    year = row.year,
    track = row.trackNumber,
    disc = row.discNumber,
    cover = cover?.let { TagChanges.Cover(it) },
)
