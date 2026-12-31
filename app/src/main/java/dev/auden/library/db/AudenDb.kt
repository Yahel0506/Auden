package dev.auden.library.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.execSQL

/**
 * Auden's own library database. Everything that needs to be queried (tracks,
 * playlists, lyrics variants, listens) lives here instead of in preferences.
 *
 * Schemas are exported to `app/schemas` so every migration can be tested.
 */
@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        LyricsVariantEntity::class,
        SongLyricsPrefEntity::class,
        SpotifyMatchEntity::class,
        PlayEventEntity::class,
        PlaylistOriginEntity::class,
        FollowedArtistEntity::class,
        TrackEditEntity::class,
    ],
    version = 12,
    exportSchema = true,
    // 8 -> 9 only adds two tables (where imported playlists came from, followed artists); Room writes and
    // checks it against the exported schemas. 9 -> 10 also converts data, so it is written by hand below.
    autoMigrations = [AutoMigration(from = 8, to = 9)],
)
abstract class AudenDb : RoomDatabase() {
    abstract fun tracks(): TrackDao
    abstract fun playlists(): PlaylistDao
    abstract fun playlistWrites(): PlaylistWriteDao
    abstract fun lyrics(): LyricsDao
    abstract fun spotifyMatches(): SpotifyMatchDao
    abstract fun backup(): BackupDao
    abstract fun origins(): OriginDao
    abstract fun edits(): TrackEditDao

    companion object {
        @Volatile private var instance: AudenDb? = null

        fun get(context: Context): AudenDb = instance ?: synchronized(this) {
            instance ?: configure(Room.databaseBuilder(context.applicationContext, AudenDb::class.java, "auden.db"))
                .build()
                .also { instance = it }
        }

        /** Every hand-written migration (8 -> 9 is automatic); shared with the migration test. */
        internal fun configure(builder: Builder<AudenDb>): Builder<AudenDb> =
            builder.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)

        /** Adds the file-level columns the library indexer fills. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "durationText TEXT", "discNumber INTEGER", "albumArtist TEXT", "genre TEXT",
                    "year INTEGER", "folder TEXT", "sizeBytes INTEGER", "modifiedAt INTEGER",
                ).forEach { db.execSQL("ALTER TABLE track ADD COLUMN $it") }
            }
        }

        /** Remembers each file's path so playlist files can be matched against the library. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE track ADD COLUMN path TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_track_path ON track(path)")
            }
        }

        /** Playlists remember the cloud page they were saved from. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlist ADD COLUMN sourceId TEXT")
            }
        }

        /** Identification state for local files. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "identStatus TEXT", "identSource TEXT", "suggestedVideoId TEXT",
                    "suggestedTitle TEXT", "suggestedArtist TEXT", "identifiedAt INTEGER",
                ).forEach { db.execSQL("ALTER TABLE track ADD COLUMN $it") }
            }
        }

        /** Lyrics variants keyed by song instead of by library row, and per-song lyrics choices. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // The earlier table was never written to.
                db.execSQL("DROP TABLE IF EXISTS lyrics_variant")
                db.execSQL("CREATE TABLE IF NOT EXISTS `lyrics_variant` (`songKey` TEXT NOT NULL, `provider` TEXT NOT NULL, `format` TEXT NOT NULL, `content` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`songKey`, `provider`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `song_lyrics_pref` (`songKey` TEXT NOT NULL, `activeProvider` TEXT, `offsetMs` INTEGER, PRIMARY KEY(`songKey`))")
            }
        }

        /** The remembered Spotify-to-YouTube Music matches. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `spotify_match` (`spotifyId` TEXT NOT NULL, `status` TEXT NOT NULL, `songJson` TEXT, `matchedAt` INTEGER NOT NULL, PRIMARY KEY(`spotifyId`))")
            }
        }

        /** Playlists saved from the cloud keep the cover the page had. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlist ADD COLUMN coverUrl TEXT")
            }
        }

        /**
         * The library becomes Auden's own: every list says what it is (`kind`) instead of leaving that to be read off a
         * service's id, and what was saved before is converted here, once. Never downgraded.
         *
         * An album is a list whose source id is an album's — a Spotify, Apple Music, Tidal or Deezer one, or a
         * YouTube Music `MPREb…` page or the `OLAK5uy…` playlist behind it (with or without `VL`) — or, where the
         * save lost its source (a pasted YouTube Music album link used to be kept with none), a list of two or
         * more songs that all name one album, the list's own title. Everything else stays a playlist.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) = MIGRATION_9_10_SQL.forEach(db::execSQL)

            // The same, for the driver-based build the migration test opens the database with.
            override fun migrate(connection: SQLiteConnection) = MIGRATION_9_10_SQL.forEach { connection.execSQL(it) }
        }

        /**
         * When each song went into its playlist, for the "Date added" sort: until now it read the song's file date,
         * which a song downloaded long ago and added today does not have. Entries already there are left at 0,
         * unknown: nothing recorded when they were added, and their position is the best order left for them.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(MIGRATION_10_11_SQL)

            override fun migrate(connection: SQLiteConnection) = connection.execSQL(MIGRATION_10_11_SQL)
        }

        /** The listener's own changes to songs' details; a new, empty table. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(MIGRATION_11_12_SQL)

            override fun migrate(connection: SQLiteConnection) = connection.execSQL(MIGRATION_11_12_SQL)
        }

        private const val MIGRATION_11_12_SQL = "CREATE TABLE IF NOT EXISTS `track_edit` (`songKey` TEXT NOT NULL, `localUri` TEXT, " +
            "`title` TEXT, `artist` TEXT, `album` TEXT, `albumArtist` TEXT, `genre` TEXT, `year` INTEGER, `trackNumber` INTEGER, " +
            "`discNumber` INTEGER, `cover` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songKey`))"

        private const val MIGRATION_10_11_SQL = "ALTER TABLE playlist_entry ADD COLUMN addedAt INTEGER NOT NULL DEFAULT 0"

        private val MIGRATION_9_10_SQL = listOf(
            "ALTER TABLE playlist ADD COLUMN kind TEXT NOT NULL DEFAULT 'PLAYLIST'",
            ALBUMS_BY_SOURCE_SQL,
            ALBUMS_BY_SONGS_SQL,
        )

        internal const val ALBUMS_BY_SOURCE_SQL = "UPDATE playlist SET kind = 'ALBUM' WHERE " +
            "sourceId GLOB 'spotify:album:?*' OR sourceId GLOB 'apple:album:?*' OR sourceId GLOB 'tidal:album:?*' OR sourceId GLOB 'deezer:album:?*' OR " +
            "(sourceId NOT LIKE '%:%' AND (sourceId GLOB 'MPREb*' OR sourceId GLOB 'OLAK5uy*' OR sourceId GLOB 'VLMPREb*' OR sourceId GLOB 'VLOLAK5uy*'))"

        internal const val ALBUMS_BY_SONGS_SQL = "UPDATE playlist SET kind = 'ALBUM' WHERE sourceId IS NULL AND kind = 'PLAYLIST' AND id IN (" +
            "SELECT p.id FROM playlist p JOIN playlist_entry e ON e.playlistId = p.id JOIN track t ON t.id = e.trackId " +
            "GROUP BY p.id HAVING COUNT(*) >= 2 AND MIN(t.album IS NOT NULL) = 1 AND MIN(lower(trim(t.album))) = MAX(lower(trim(t.album))) " +
            "AND MIN(lower(trim(t.album))) = lower(trim(p.title)))"
    }
}
