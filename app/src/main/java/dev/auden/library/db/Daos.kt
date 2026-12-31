package dev.auden.library.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class LocalRef(
    val id: Long,
    val localUri: String,
    val modifiedAt: Long?,
    val sizeBytes: Long?,
    val videoId: String?,
    val path: String?,
    val title: String,
    val artist: String,
    val origin: String,
)

@Dao
interface TrackDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(track: TrackEntity): Long

    @Query("SELECT * FROM track WHERE videoId = :videoId LIMIT 1")
    suspend fun byVideoId(videoId: String): TrackEntity?

    @Query("SELECT * FROM track WHERE localUri = :uri LIMIT 1")
    suspend fun byLocalUri(uri: String): TrackEntity?

    @Query("SELECT COUNT(*) FROM track")
    suspend fun count(): Int

    /** What the indexer needs to tell new, changed and vanished files apart. */
    @Query("SELECT id, localUri, modifiedAt, sizeBytes, videoId, path, title, artist, origin FROM track WHERE localUri IS NOT NULL")
    suspend fun localRefs(): List<LocalRef>

    @androidx.room.Update
    suspend fun update(track: TrackEntity)

    @Query("DELETE FROM track WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    /** A file that is gone but whose song can still be streamed stays, as a streamable row. */
    @Query("UPDATE track SET localUri = NULL, path = NULL, folder = NULL, sizeBytes = NULL, modifiedAt = NULL, thumbnailUrl = CASE WHEN thumbnailUrl LIKE 'content:%' THEN NULL ELSE thumbnailUrl END WHERE id IN (:ids)")
    suspend fun detachFiles(ids: List<Long>)

    /**
     * Streamed songs whose cover is not a real one: none, the address of a file's MediaStore
     * art or of a picture file saved on the phone (either of which may be gone), or a video frame an earlier repair
     * stood in with. Their official cover is asked for.
     */
    @Query(
        "SELECT * FROM track WHERE localUri IS NULL AND videoId IS NOT NULL AND length(videoId) = 11 AND isVideo = 0 AND " +
            "(thumbnailUrl IS NULL OR thumbnailUrl = '' OR thumbnailUrl LIKE 'content:%' OR thumbnailUrl LIKE 'file:%' OR " +
            "thumbnailUrl LIKE 'https://i.ytimg.com/vi/%')",
    )
    suspend fun needingCover(): List<TrackEntity>

    @Query("UPDATE track SET thumbnailUrl = :url WHERE id = :id")
    suspend fun setCover(id: Long, url: String?)

    @Query("SELECT * FROM track WHERE localUri IS NOT NULL")
    fun observeLocal(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM track")
    suspend fun all(): List<TrackEntity>

    @Query("SELECT * FROM track WHERE path IS NOT NULL")
    suspend fun withPath(): List<TrackEntity>

    /** Local files nobody has tried to identify yet. */
    @Query("SELECT * FROM track WHERE localUri IS NOT NULL AND videoId IS NULL AND identStatus IS NULL")
    suspend fun unidentified(): List<TrackEntity>

    @Query("SELECT localUri FROM track WHERE localUri IS NOT NULL AND videoId IS NULL AND identStatus IS NULL")
    fun observeUnidentifiedUris(): Flow<List<String>>

    @Query("SELECT * FROM track WHERE identStatus = 'REVIEW'")
    suspend fun reviewNow(): List<TrackEntity>

    @Query("SELECT * FROM track WHERE identStatus = 'REVIEW' ORDER BY title COLLATE NOCASE")
    fun observeReview(): Flow<List<TrackEntity>>

    /** Forgets earlier "not found" and "rejected" verdicts so those files are looked at again. */
    @Query("UPDATE track SET identStatus = NULL, identSource = NULL, suggestedVideoId = NULL, suggestedTitle = NULL, suggestedArtist = NULL WHERE videoId IS NULL AND identStatus IN ('NOT_FOUND', 'REJECTED')")
    suspend fun resetVerdicts()

    @Query("UPDATE track SET spotifyId = :spotifyId WHERE id = :id AND spotifyId IS NULL")
    suspend fun linkSpotify(id: Long, spotifyId: String)

    @Query("SELECT * FROM track WHERE id = :id")
    suspend fun byId(id: Long): TrackEntity?

    /**
     * The row for this song, created from [track] on first sighting. Found by
     * video id, then by file, so the same song never gets two rows.
     */
    @Transaction
    suspend fun upsertByVideoId(track: TrackEntity): Long {
        track.videoId?.let { byVideoId(it) }?.let {
            // The same song, now known to be a Spotify track too.
            track.spotifyId?.let { id -> linkSpotify(it.id, id) }
            return it.id
        }
        track.localUri?.let { byLocalUri(it) }?.let { return it.id }
        val id = insert(track)
        return if (id > 0) id else error("track could not be stored: ${track.title}")
    }
}

@Dao
interface PlaylistDao {
    /**
     * Insert or update in place. Not `@Insert(REPLACE)`: SQLite replaces by deleting the row first, and that
     * delete cascades to the playlist's [PlaylistOriginEntity] (and its entries).
     */
    @Upsert
    suspend fun upsert(playlist: PlaylistEntity)

    @Insert
    suspend fun insertEntries(entries: List<PlaylistEntryEntity>)

    @Query("SELECT * FROM playlist ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT COUNT(*) FROM playlist")
    suspend fun count(): Int

    @Query("SELECT * FROM playlist WHERE id = :id")
    suspend fun byId(id: String): PlaylistEntity?

    @Query(
        "SELECT track.* FROM playlist_entry JOIN track ON track.id = playlist_entry.trackId " +
            "WHERE playlist_entry.playlistId = :playlistId ORDER BY playlist_entry.position"
    )
    suspend fun tracksOf(playlistId: String): List<TrackEntity>

    /** When each of [tracksOf]'s songs went in, in the same order (see [PlaylistEntryEntity.addedAt]). */
    @Query(
        "SELECT playlist_entry.addedAt FROM playlist_entry JOIN track ON track.id = playlist_entry.trackId " +
            "WHERE playlist_entry.playlistId = :playlistId ORDER BY playlist_entry.position"
    )
    suspend fun addedAtOf(playlistId: String): List<Long>

    @Query("DELETE FROM playlist WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface PlaylistWriteDao {
    @Query("SELECT * FROM playlist ORDER BY createdAt DESC")
    suspend fun all(): List<PlaylistEntity>

    @Query("DELETE FROM playlist_entry WHERE playlistId = :playlistId")
    suspend fun clearEntries(playlistId: String)

    @Query("UPDATE playlist SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, title: String, now: Long)
}

@Dao
interface LyricsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(variant: LyricsVariantEntity)

    @Query("SELECT * FROM lyrics_variant WHERE songKey = :songKey ORDER BY fetchedAt")
    suspend fun variantsOf(songKey: String): List<LyricsVariantEntity>

    @Query("SELECT * FROM lyrics_variant WHERE songKey = :songKey ORDER BY fetchedAt")
    fun observeVariants(songKey: String): Flow<List<LyricsVariantEntity>>

    @Query("SELECT * FROM lyrics_variant WHERE songKey = :songKey AND provider = :provider")
    suspend fun variant(songKey: String, provider: String): LyricsVariantEntity?

    @Query("DELETE FROM lyrics_variant WHERE songKey = :songKey AND provider = :provider")
    suspend fun deleteVariant(songKey: String, provider: String)

    @Query("SELECT songKey FROM lyrics_variant GROUP BY songKey")
    suspend fun songsWithVariants(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPref(pref: SongLyricsPrefEntity)

    @Query("SELECT * FROM song_lyrics_pref WHERE songKey = :songKey")
    suspend fun pref(songKey: String): SongLyricsPrefEntity?

    @Query("SELECT * FROM song_lyrics_pref WHERE songKey = :songKey")
    fun observePref(songKey: String): Flow<SongLyricsPrefEntity?>
}

@Dao
interface SpotifyMatchDao {
    @Query("SELECT * FROM spotify_match WHERE spotifyId = :id")
    suspend fun get(id: String): SpotifyMatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(match: SpotifyMatchEntity)

    @Query("DELETE FROM spotify_match WHERE spotifyId = :id")
    suspend fun delete(id: String)
}

/** Where imported playlists came from, and the artists followed in Auden. */
@Dao
interface OriginDao {
    @Query("SELECT * FROM playlist_origin WHERE playlistId = :playlistId")
    suspend fun origin(playlistId: String): PlaylistOriginEntity?

    /** Only for a playlist row that exists: the foreign key refuses any other. */
    @Upsert
    suspend fun putOrigin(origin: PlaylistOriginEntity)


    @Query("SELECT * FROM followed_artist ORDER BY addedAt DESC")
    fun observeArtists(): Flow<List<FollowedArtistEntity>>

    @Query("SELECT * FROM followed_artist ORDER BY addedAt DESC")
    suspend fun artists(): List<FollowedArtistEntity>

    /** Adds the artists not already followed; one already there keeps its row (and when it was added). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun followAll(artists: List<FollowedArtistEntity>): List<Long>

    /** Writes the rows over whatever is under their ids: a linked device's follows. */
    @Upsert
    suspend fun putArtists(artists: List<FollowedArtistEntity>)

    @Query("DELETE FROM followed_artist WHERE id = :id")
    suspend fun unfollow(id: String)
}

@Dao
interface TrackEditDao {
    @Query("SELECT * FROM track_edit ORDER BY updatedAt")
    fun observeAll(): Flow<List<TrackEditEntity>>

    @Query("SELECT * FROM track_edit ORDER BY updatedAt")
    suspend fun all(): List<TrackEditEntity>

    /** The rows that name the song known by [key] or, if it is a file, [localUri]. */
    @Query("SELECT * FROM track_edit WHERE songKey = :key OR localUri = :localUri OR songKey = :localUri ORDER BY updatedAt")
    suspend fun of(key: String, localUri: String?): List<TrackEditEntity>

    @Query("DELETE FROM track_edit WHERE songKey = :key OR localUri = :localUri OR songKey = :localUri")
    suspend fun delete(key: String, localUri: String?)

    @Upsert
    suspend fun put(edit: TrackEditEntity)

    @Transaction
    suspend fun replace(key: String, localUri: String?, edit: TrackEditEntity?) {
        delete(key, localUri)
        if (edit != null) put(edit)
    }
}

/**
 * Everything a backup carries, read whole and written back whole. Restoring is a replace, in one
 * transaction: a library half from the file and half from the device would be worse than either.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM track ORDER BY id") suspend fun tracks(): List<TrackEntity>
    @Query("SELECT * FROM playlist ORDER BY createdAt") suspend fun playlists(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_entry ORDER BY entryId") suspend fun entries(): List<PlaylistEntryEntity>
    @Query("SELECT * FROM lyrics_variant") suspend fun lyricsVariants(): List<LyricsVariantEntity>
    @Query("SELECT * FROM song_lyrics_pref") suspend fun lyricsPrefs(): List<SongLyricsPrefEntity>
    @Query("SELECT * FROM spotify_match") suspend fun spotifyMatches(): List<SpotifyMatchEntity>
    @Query("SELECT * FROM playlist_origin") suspend fun playlistOrigins(): List<PlaylistOriginEntity>
    @Query("SELECT * FROM followed_artist ORDER BY addedAt") suspend fun followedArtists(): List<FollowedArtistEntity>
    @Query("SELECT * FROM track_edit ORDER BY updatedAt") suspend fun trackEdits(): List<TrackEditEntity>

    @Query("DELETE FROM playlist_entry") suspend fun clearEntries()
    @Query("DELETE FROM playlist_origin") suspend fun clearPlaylistOrigins()
    @Query("DELETE FROM playlist") suspend fun clearPlaylists()
    @Query("DELETE FROM lyrics_variant") suspend fun clearLyricsVariants()
    @Query("DELETE FROM song_lyrics_pref") suspend fun clearLyricsPrefs()
    @Query("DELETE FROM spotify_match") suspend fun clearSpotifyMatches()
    @Query("DELETE FROM followed_artist") suspend fun clearFollowedArtists()
    @Query("DELETE FROM track") suspend fun clearTracks()
    @Query("DELETE FROM track_edit") suspend fun clearTrackEdits()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTracks(rows: List<TrackEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPlaylists(rows: List<PlaylistEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEntries(rows: List<PlaylistEntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLyricsVariants(rows: List<LyricsVariantEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLyricsPrefs(rows: List<SongLyricsPrefEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSpotifyMatches(rows: List<SpotifyMatchEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPlaylistOrigins(rows: List<PlaylistOriginEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFollowedArtists(rows: List<FollowedArtistEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTrackEdits(rows: List<TrackEditEntity>)

    /**
     * [playlistOrigins], [followedArtists] and [trackEdits] are null in a file from before they existed: the device's own are
     * then kept (an origin only where its playlist came back too), so restoring an older backup loses neither.
     */
    @Transaction
    suspend fun replaceAll(
        tracks: List<TrackEntity>,
        playlists: List<PlaylistEntity>,
        entries: List<PlaylistEntryEntity>,
        lyricsVariants: List<LyricsVariantEntity>,
        lyricsPrefs: List<SongLyricsPrefEntity>,
        spotifyMatches: List<SpotifyMatchEntity>,
        playlistOrigins: List<PlaylistOriginEntity>? = null,
        followedArtists: List<FollowedArtistEntity>? = null,
        trackEdits: List<TrackEditEntity>? = null,
    ) {
        val origins = playlistOrigins ?: playlistOrigins()
        val artists = followedArtists ?: followedArtists()
        val edits = trackEdits ?: trackEdits()
        clearEntries(); clearPlaylistOrigins(); clearPlaylists(); clearLyricsVariants(); clearLyricsPrefs()
        clearSpotifyMatches(); clearFollowedArtists(); clearTracks(); clearTrackEdits()
        putTracks(tracks); putPlaylists(playlists); putEntries(entries)
        putLyricsVariants(lyricsVariants); putLyricsPrefs(lyricsPrefs); putSpotifyMatches(spotifyMatches)
        // The foreign key refuses an origin whose playlist is not in the file.
        val restored = playlists.mapTo(HashSet()) { it.id }
        putPlaylistOrigins(origins.filter { it.playlistId in restored })
        putFollowedArtists(artists)
        putTrackEdits(edits)
    }
}
