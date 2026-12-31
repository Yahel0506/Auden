package dev.auden.library.db

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import dev.auden.library.LibraryKind
import java.io.File

/**
 * The real migration path, on the host JVM: a database laid out exactly as the exported v8 schema says,
 * holding rows, opened by the generated [AudenDb] (which runs the 8 -> 9 auto-migration and then checks
 * every table against what v9 expects — the same check that throws on a phone).
 */
class AudenDbMigrationTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "auden-db-test-" + System.nanoTime()).apply { mkdirs() }
    private val file = File(dir, "auden.db")
    private var db: AudenDb? = null

    /** Room asks the context for little more than where the file is. */
    private val context: Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getDatabasePath(name: String): File = if (File(name).isAbsolute) File(name) else File(dir, name)
    }

    @After
    fun tearDown() {
        db?.close()
        dir.deleteRecursively()
    }

    private fun schema(version: Int): kotlinx.serialization.json.JsonObject {
        val path = listOf("schemas", "app/schemas").map { File(it, "dev.auden.library.db.AudenDb/$version.json") }.first { it.exists() }
        return Json.parseToJsonElement(path.readText()).jsonObject["database"]!!.jsonObject
    }

    /** Creates [file] as version [version] of the exported schema, with nothing in it. */
    private fun createAt(version: Int, rows: List<String>) {
        val database = schema(version)
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            database["entities"]!!.jsonArray.forEach { entity ->
                val table = entity.jsonObject["tableName"]!!.jsonPrimitive.content
                connection.execSQL(entity.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                entity.jsonObject["indices"]?.jsonArray?.forEach { index ->
                    connection.execSQL(index.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            database["setupQueries"]!!.jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            rows.forEach { connection.execSQL(it) }
            connection.execSQL("PRAGMA user_version = $version")
        }
    }

    private fun open(): AudenDb = AudenDb.configure(Room.databaseBuilder(context, AudenDb::class.java, file.absolutePath))
        .setDriver(BundledSQLiteDriver())
        .build()
        .also { db = it }

    @Test
    fun v8DatabaseMigratesToV9KeepingEveryRow() = runBlocking {
        createAt(
            8,
            listOf(
                "INSERT INTO track (id, videoId, title, artist, isVideo, origin, addedAt) VALUES (1, 'vid1', 'Song', 'Artist', 0, 'YTM', 10)",
                "INSERT INTO track (id, localUri, title, artist, isVideo, origin, addedAt) VALUES (2, 'content://x/2', 'File', 'Me', 0, 'LOCAL', 11)",
                "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, sourceId, coverUrl) VALUES ('sp_local_1', 'Mix', 1, 2, 0, 'PL123', 'https://c')",
                "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, sourceId) VALUES ('sp_local_2', 'Mine', 3, 4, 1, NULL)",
                "INSERT INTO playlist_entry (playlistId, trackId, position) VALUES ('sp_local_1', 1, 0)",
                "INSERT INTO playlist_entry (playlistId, trackId, position) VALUES ('sp_local_1', 2, 1)",
                "INSERT INTO spotify_match (spotifyId, status, songJson, matchedAt) VALUES ('sp1', 'AUTO', '{}', 5)",
            ),
        )

        val database = open()
        val backup = database.backup()

        assertEquals(listOf(1L, 2L), backup.tracks().map { it.id })
        assertEquals(listOf("sp_local_1", "sp_local_2"), backup.playlists().map { it.id })
        assertEquals("PL123", backup.playlists().first().sourceId)
        assertEquals(listOf("vid1", null), database.playlists().tracksOf("sp_local_1").map { it.videoId })
        assertEquals(1, backup.spotifyMatches().size)
        // The new tables are there, and empty: existing copies get no snapshot.
        assertEquals(emptyList<PlaylistOriginEntity>(), backup.playlistOrigins())
        assertEquals(emptyList<FollowedArtistEntity>(), backup.followedArtists())
    }

    /** 9 -> 10: what was saved before is converted once — albums become albums, the rest stay playlists — and nothing is lost. */
    @Test
    fun v9DatabaseMigratesToV10ConvertingAlbumsAndKeepingEveryRow() = runBlocking {
        fun list(id: String, title: String, source: String?) =
            "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, sourceId) VALUES ('$id', '$title', 1, 2, 0, ${source?.let { "'$it'" } ?: "NULL"})"
        fun track(id: Int, album: String?) =
            "INSERT INTO track (id, videoId, title, artist, album, isVideo, origin, addedAt) VALUES ($id, 'v$id', 'T$id', 'A', ${album?.let { "'$it'" } ?: "NULL"}, 0, 'YTM', 1)"
        fun entry(list: String, track: Int, position: Int) =
            "INSERT INTO playlist_entry (playlistId, trackId, position) VALUES ('$list', $track, $position)"
        createAt(
            9,
            listOf(
                list("ytAlbum", "Alb", "MPREb_abc"),
                list("ytAlbumPlaylist", "Alb2", "OLAK5uy_xyz"),
                list("ytAlbumVl", "Alb3", "VLOLAK5uy_xyz"),
                list("spAlbum", "Alb4", "spotify:album:123"),
                list("deezerAlbum", "Alb5", "deezer:album:9"),
                list("ytPlaylist", "Mix", "PL123"),
                list("spPlaylist", "Mix2", "spotify:playlist:abc"),
                list("liked", "Liked", "LM"),
                list("mine", "Mine", null),
                // A pasted YouTube Music album link used to be saved with no source: every song names the list's own title.
                list("lostAlbum", "Lost Album", null),
                // The same songs under a different title are somebody's playlist.
                list("notAlbum", "Road trip", null),
                list("single", "One song", null),
                track(1, "Lost Album"), track(2, "lost album "), track(3, "Other"), track(4, "One song"), track(5, null),
                entry("lostAlbum", 1, 0), entry("lostAlbum", 2, 1),
                entry("notAlbum", 1, 0), entry("notAlbum", 2, 1),
                entry("single", 4, 0),
                entry("mine", 1, 0), entry("mine", 3, 1),
            ),
        )

        val database = open()
        val kinds = database.backup().playlists().associate { it.id to it.kind }

        assertEquals(12, kinds.size)
        listOf("ytAlbum", "ytAlbumPlaylist", "ytAlbumVl", "spAlbum", "deezerAlbum", "lostAlbum").forEach {
            assertEquals("$it should be an album", LibraryKind.ALBUM, kinds[it])
        }
        listOf("ytPlaylist", "spPlaylist", "liked", "mine", "notAlbum", "single").forEach {
            assertEquals("$it should stay a playlist", LibraryKind.PLAYLIST, kinds[it])
        }
        // Songs and entries are untouched.
        assertEquals(5, database.backup().tracks().size)
        assertEquals(7, database.backup().entries().size)
    }

    /** The SQL of the migration and [LibraryKind.of] (used for every list saved from now on) say the same thing. */
    @Test
    fun migrationSqlAndLibraryKindAgree() = runBlocking {
        val sources = listOf(
            "MPREb_1", "OLAK5uy_1", "VLMPREb_1", "VLOLAK5uy_1", "spotify:album:1", "apple:album:1", "tidal:album:1", "deezer:album:1",
            "PL1", "VLPL1", "LM", "VLLM", "spotify:playlist:1", "spotify:playlist:liked", "apple:playlist:1", "tidal:playlist:1", "deezer:playlist:1", "UC1", "spotify:album:",
        )
        createAt(9, sources.mapIndexed { i, source ->
            "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, sourceId) VALUES ('p$i', 't$i', 1, 1, 0, '$source')"
        })
        val kinds = open().backup().playlists().associate { it.sourceId to it.kind }
        sources.forEach { assertEquals("kind of $it", LibraryKind.of(it), kinds[it]) }
    }

    /** Entries from before v11 keep their order and read "unknown" (0) for when they went in; new ones carry it. */
    @Test
    fun v10EntriesMigrateWithAnUnknownAddDate() = runBlocking {
        createAt(
            10,
            listOf(
                "INSERT INTO track (id, videoId, title, artist, isVideo, origin, addedAt) VALUES (1, 'v1', 'A', 'x', 0, 'YTM', 1)",
                "INSERT INTO track (id, videoId, title, artist, isVideo, origin, addedAt) VALUES (2, 'v2', 'B', 'x', 0, 'YTM', 1)",
                "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, kind) VALUES ('p1', 'Mix', 1, 1, 0, 'PLAYLIST')",
                "INSERT INTO playlist_entry (playlistId, trackId, position) VALUES ('p1', 2, 0)",
                "INSERT INTO playlist_entry (playlistId, trackId, position) VALUES ('p1', 1, 1)",
            ),
        )
        val playlists = open().playlists()
        assertEquals(listOf("v2", "v1"), playlists.tracksOf("p1").map { it.videoId })
        assertEquals(listOf(0L, 0L), playlists.addedAtOf("p1"))

        playlists.insertEntries(listOf(PlaylistEntryEntity(playlistId = "p1", trackId = 1, position = 2, addedAt = 500)))
        assertEquals(listOf(0L, 0L, 500L), playlists.addedAtOf("p1"))
    }

    @Test
    fun anEntityWrittenWithoutAKindIsAPlaylist() = runBlocking {
        val database = open()
        database.playlists().upsert(PlaylistEntity("p", "Mine"))
        assertEquals(LibraryKind.PLAYLIST, database.playlists().byId("p")?.kind)
    }

    @Test
    fun originSurvivesPlaylistUpdatesAndGoesWithItsPlaylist() = runBlocking {
        val database = open()
        val playlists = database.playlists()
        val origins = database.origins()
        playlists.upsert(PlaylistEntity("p1", "Mix", sourceId = "spotify:playlist:abc"))
        origins.putOrigin(PlaylistOriginEntity("p1", snapshot = """["t1","t2"]""", syncedAt = 7, originTitle = "Mix"))

        // What LocalPlaylists does on every edit: the row written again with a new time and cover.
        playlists.upsert(playlists.byId("p1")!!.copy(updatedAt = 99, coverUrl = "https://new"))
        assertEquals("""["t1","t2"]""", origins.origin("p1")?.snapshot)
        assertEquals("https://new", playlists.byId("p1")?.coverUrl)

        playlists.delete("p1")
        assertNull(origins.origin("p1"))
    }

    /** Why [PlaylistDao.upsert] is not an `INSERT OR REPLACE` any more: the replace is a delete, and it cascades. */
    @Test
    fun replacingAPlaylistRowWouldHaveDroppedItsOrigin() {
        createAt(9, emptyList())
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.execSQL("PRAGMA foreign_keys = ON")
            connection.execSQL("INSERT INTO playlist (id, title, createdAt, updatedAt, pinned) VALUES ('p1', 'Mix', 1, 1, 0)")
            connection.execSQL("INSERT INTO playlist_origin (playlistId, snapshot) VALUES ('p1', '[]')")
            connection.execSQL("INSERT OR REPLACE INTO playlist (id, title, createdAt, updatedAt, pinned) VALUES ('p1', 'Mix', 1, 2, 0)")
            val left = connection.prepare("SELECT COUNT(*) FROM playlist_origin").use { it.step(); it.getLong(0) }
            assertEquals(0L, left)
        }
    }

    @Test
    fun followingTwiceKeepsTheFirst() = runBlocking {
        val origins = open().origins()
        origins.followAll(listOf(FollowedArtistEntity("UC1", "A", originService = "YT_MUSIC", originId = "UC1", addedAt = 1)))
        origins.followAll(listOf(FollowedArtistEntity("UC1", "A again", addedAt = 2), FollowedArtistEntity("UC2", "B", addedAt = 3)))
        assertEquals(listOf("UC2" to "B", "UC1" to "A"), origins.artists().map { it.id to it.name })
    }

    @Test
    fun backupRestoreCarriesTheNewTablesAndAnOlderFileKeepsTheDevicesOwn() = runBlocking {
        val database = open()
        val backup = database.backup()
        val track = TrackEntity(id = 1, videoId = "v1", title = "t", artist = "a")
        val playlist = PlaylistEntity("p1", "Mix", sourceId = "PL1")
        val origin = PlaylistOriginEntity("p1", snapshot = """["v1"]""", syncedAt = 5, originTitle = "Mix")
        val artist = FollowedArtistEntity("UC1", "A", originService = "YT_MUSIC", originId = "UC1", addedAt = 1)
        val entry = PlaylistEntryEntity(entryId = 1, playlistId = "p1", trackId = 1, position = 0)

        backup.replaceAll(listOf(track), listOf(playlist), listOf(entry), emptyList(), emptyList(), emptyList(), listOf(origin), listOf(artist))
        assertEquals(listOf(origin), backup.playlistOrigins())
        assertEquals(listOf(artist), backup.followedArtists())

        // A file from before v9 has neither: the device's own stay, the origin only for a playlist that came back.
        val other = PlaylistEntity("p2", "Other")
        backup.replaceAll(listOf(track), listOf(playlist, other), listOf(entry), emptyList(), emptyList(), emptyList(), null, null)
        assertEquals(listOf(origin), backup.playlistOrigins())
        assertEquals(listOf(artist), backup.followedArtists())
        backup.replaceAll(listOf(track), listOf(other), emptyList(), emptyList(), emptyList(), emptyList(), null, null)
        assertEquals(emptyList<PlaylistOriginEntity>(), backup.playlistOrigins())

        // A new file that carries none replaces with none.
        backup.replaceAll(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertNotNull(backup.followedArtists())
        assertEquals(0, backup.followedArtists().size)
    }

    /** 11 -> 12 only adds the table of edits: everything already there stays, and the table starts empty and works. */
    @Test
    fun v11DatabaseMigratesToV12AddingTheEditsTable() = runBlocking {
        createAt(
            11,
            listOf(
                "INSERT INTO track (id, videoId, title, artist, isVideo, origin, addedAt) VALUES (1, 'v1', 'A', 'x', 0, 'YTM', 1)",
                "INSERT INTO playlist (id, title, createdAt, updatedAt, pinned, kind) VALUES ('p1', 'Mix', 1, 1, 0, 'PLAYLIST')",
                "INSERT INTO playlist_entry (playlistId, trackId, position, addedAt) VALUES ('p1', 1, 0, 9)",
            ),
        )
        val database = open()
        assertEquals(listOf("v1"), database.playlists().tracksOf("p1").map { it.videoId })
        assertEquals(emptyList<TrackEditEntity>(), database.edits().all())

        val first = TrackEditEntity("v1", localUri = "content://x/1", title = "B", year = 1999, cover = "cover:a.jpg", updatedAt = 1)
        database.edits().replace("v1", "content://x/1", first)
        assertEquals(listOf(first), database.edits().of("v1", null))
        // Asked for by its file alone, the same row answers.
        assertEquals(listOf(first), database.edits().of("content://x/1", "content://x/1"))

        // Saving again from the file's side leaves one row, not two.
        val second = TrackEditEntity("content://x/1", localUri = "content://x/1", artist = "Z", updatedAt = 2)
        database.edits().replace("content://x/1", "content://x/1", second)
        assertEquals(listOf(second), database.edits().all())
        database.edits().replace("v1", "content://x/1", null)
        assertEquals(emptyList<TrackEditEntity>(), database.edits().all())
    }

    @Test
    fun backupRestoreCarriesEditsAndAnOlderFileKeepsTheDevicesOwn() = runBlocking {
        val database = open()
        val mine = TrackEditEntity("v1", title = "Mine", updatedAt = 1)
        database.edits().put(mine)
        val none = emptyList<Nothing>()

        database.backup().replaceAll(none, none, none, none, none, none, null, null, null)
        assertEquals(listOf(mine), database.backup().trackEdits())

        val theirs = TrackEditEntity("v2", artist = "Theirs", updatedAt = 2)
        database.backup().replaceAll(none, none, none, none, none, none, null, null, listOf(theirs))
        assertEquals(listOf(theirs), database.edits().all())
    }
}
