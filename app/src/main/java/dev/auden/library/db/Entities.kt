package dev.auden.library.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Where a [TrackEntity] first came from. */
object TrackOrigin {
    const val YTM = "YTM"
    const val LOCAL = "LOCAL"
    const val DOWNLOAD = "DOWNLOAD"
    const val SPOTIFY = "SPOTIFY"
}

/**
 * One song in the Auden library, whatever way it can be played.
 *
 * A row may have a [videoId] (streamable), a [localUri] (a file on the device),
 * or both once the two have been matched. Album and artist stay as plain
 * strings for now; the Phase 2 indexer normalises them into their own tables.
 */
@Entity(
    tableName = "track",
    indices = [
        Index("videoId"),
        Index("spotifyId"),
        Index("isrc"),
        Index("localUri", unique = true),
        Index("path"),
    ],
)
@Serializable
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String? = null,
    val spotifyId: String? = null,
    val isrc: String? = null,
    val localUri: String? = null,
    /** Absolute path of the file, for matching imported playlists. */
    val path: String? = null,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    /** The row's own "3:45" text, kept as YouTube Music gave it. */
    val durationText: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    /** Folder the file sits in (relative path, for the Folders view). */
    val folder: String? = null,
    val sizeBytes: Long? = null,
    /** File's last-modified time in ms, the indexer's change check. */
    val modifiedAt: Long? = null,
    val isVideo: Boolean = false,
    val origin: String = TrackOrigin.YTM,
    val addedAt: Long = System.currentTimeMillis(),
    /** Null until identification has looked at this file; see [IdentStatus]. */
    val identStatus: String? = null,
    /** How [videoId] was found: the file name, a search, or the listener. */
    val identSource: String? = null,
    /** A probable match awaiting the listener's yes or no. */
    val suggestedVideoId: String? = null,
    val suggestedTitle: String? = null,
    val suggestedArtist: String? = null,
    val identifiedAt: Long? = null,
)

/** Where identification left a local file. */
object IdentStatus {
    const val MATCHED = "MATCHED"
    /** A candidate was found but is not certain enough to apply unasked. */
    const val REVIEW = "REVIEW"
    const val NOT_FOUND = "NOT_FOUND"
    /** The listener said the suggestion was wrong; it is not offered again. */
    const val REJECTED = "REJECTED"
}

object IdentSource {
    const val FILE_NAME = "FILE_NAME"
    const val SEARCH = "SEARCH"
    const val MANUAL = "MANUAL"
}

@Entity(tableName = "playlist")
@Serializable
data class PlaylistEntity(
    /** Same id the old `LocalPlaylistStore` used, so existing pages keep resolving. */
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val pinned: Boolean = false,
    /** The cloud page this was saved from (a browse id), so saving it again syncs instead of duplicating. */
    val sourceId: String? = null,
    /** The cover of the cloud page this was saved from (a Spotify playlist's own image, say), if it had one. */
    val coverUrl: String? = null,
    /**
     * What the list is in Auden's own library: `PLAYLIST` or `ALBUM` (see `dev.auden.library.LibraryKind`). Stored,
     * not read off [sourceId] each time, so an album stays an album whatever its source id looks like and the
     * source is only a hidden hint for refreshing.
     */
    @ColumnInfo(defaultValue = "'PLAYLIST'") val kind: String = "PLAYLIST",
)

/**
 * What Auden remembers about the remote list a [PlaylistEntity] was imported from, beyond its
 * [PlaylistEntity.sourceId]: the service and kind are read off that id (see
 * `dev.auden.transfer.PlaylistOrigin.of`), so nothing here repeats them.
 *
 * A row of its own rather than columns on `playlist` so the [snapshot] — every remote id, possibly
 * thousands — never rides along on the reads that draw the library.
 *
 * Deleted with its playlist (CASCADE). That is also why the playlist row must never be written with
 * `REPLACE`: SQLite carries a replace out as a delete and an insert, and the delete takes this row
 * with it. [PlaylistDao.upsert] is an `@Upsert` for that reason.
 */
@Entity(
    tableName = "playlist_origin",
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
)
@Serializable
data class PlaylistOriginEntity(
    @PrimaryKey val playlistId: String,
    /**
     * The remote ids the source listed at the last import or refresh and the copy took in (a Spotify
     * track with no match is left out), in its order, as a JSON array of strings (YouTube Music video
     * ids, Spotify track ids); the base of `dev.auden.library.PlaylistMerge`. Null when unknown — a copy made before
     * origins were recorded, or a source that names no ids — which a refresh treats as "only add".
     */
    val snapshot: String? = null,
    /** When the source was last read into this copy, in ms; null when unknown. */
    val syncedAt: Long? = null,
    /** What the source called itself then; the copy's own title may have been renamed since. */
    val originTitle: String? = null,
)

/**
 * An artist followed in Auden. Brought in from a service's follows or subscriptions, or followed here
 * ([originService] null). [id] is the key Auden opens the artist by: a YouTube Music channel id when
 * one is known, else `"<service>:<originId>"`.
 */
@Entity(tableName = "followed_artist")
@Serializable
data class FollowedArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val thumb: String? = null,
    /** `dev.auden.transfer.Service` name, or null for an artist followed in Auden itself. */
    val originService: String? = null,
    /** The artist's id on [originService]. */
    val originId: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
)

/**
 * A track's place in a playlist. [entryId] is its own identity, so the same
 * song twice is two entries; [position] is dense and zero-based.
 */
@Entity(
    tableName = "playlist_entry",
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlistId", "position"), Index("trackId")],
)
@Serializable
data class PlaylistEntryEntity(
    @PrimaryKey(autoGenerate = true) val entryId: Long = 0,
    val playlistId: String,
    val trackId: Long,
    val position: Int,
    /**
     * When the song went into the playlist, in ms: what its "Date added" sort reads, since [position] follows any
     * reorder and the song's own date is its file's. 0 when unknown (an entry from before v11, or a backup made
     * before then); those sort by [position], ahead of every dated entry.
     */
    @ColumnInfo(defaultValue = "0")
    val addedAt: Long = 0,
)

/**
 * A lyrics response kept for a song; several providers may coexist, one per provider.
 *
 * Keyed by [songKey] (the song's video id, or its file uri for a file with no id) rather than by a row of
 * `track`, so a song that was never added to the library — streamed, in a playlist — can still keep
 * the lyrics the listener chose to download.
 */
@Entity(tableName = "lyrics_variant", primaryKeys = ["songKey", "provider"])
@Serializable
data class LyricsVariantEntity(
    val songKey: String,
    /** A [com.music.bitchord.data.lyrics.LyricsSource] name. */
    val provider: String,
    /** A [com.music.bitchord.data.lyrics.LyricsArtifactFormat] name. */
    val format: String,
    val content: String,
    val fetchedAt: Long = System.currentTimeMillis(),
)

/**
 * What the listener decided about one song's lyrics: which stored variant is the one to show, and how
 * far its timing is off. Either may be unset.
 */
@Entity(tableName = "song_lyrics_pref")
@Serializable
data class SongLyricsPrefEntity(
    @PrimaryKey val songKey: String,
    val activeProvider: String? = null,
    /** Replaces the global lyrics offset for this song when set. */
    val offsetMs: Int? = null,
)

/** One listen, the table the stats screens will read from. */
@Entity(
    tableName = "play_event",
    foreignKeys = [ForeignKey(TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("trackId"), Index("startedAt")],
)
@Serializable
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long,
    val startedAt: Long,
    val listenedMs: Long,
    val completed: Boolean,
)

/**
 * The YouTube Music song a Spotify track was matched to, kept so the same track is never searched for twice
 * and so a correction made by hand is never undone by a later automatic search.
 */
@Entity(tableName = "spotify_match")
@Serializable
data class SpotifyMatchEntity(
    @PrimaryKey val spotifyId: String,
    /** [SpotifyMatchStatus]. */
    val status: String,
    /** The matched song as JSON; null for a miss. */
    val songJson: String? = null,
    val matchedAt: Long = System.currentTimeMillis(),
)

object SpotifyMatchStatus {
    /** Found by the automatic search. */
    const val AUTO = "AUTO"
    /** Chosen by the listener; never replaced automatically. */
    const val MANUAL = "MANUAL"
    /** The search found nothing; tried again after a few days. */
    const val MISSING = "MISSING"
}

/**
 * What the listener changed about one song's details; see `dev.auden.metadata`. Only the changed fields are set
 * (null: as the song says; empty or zero: cleared). Keyed by [songKey], the video id or the file's uri, and also
 * findable by [localUri] for a song that is both. It is its own table, so neither a re-index of the file nor a
 * sync of a playlist can write over it.
 */
@Entity(tableName = "track_edit")
@Serializable
data class TrackEditEntity(
    @PrimaryKey val songKey: String,
    val localUri: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    /** `cover:<file name>` for a picture this app keeps, or a web address. */
    val cover: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
