package com.music.bitchord.data.stats

import android.content.Context
import android.net.Uri
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SearchHistory
import dev.auden.library.LocalPlaylists
import dev.auden.library.db.AudenDb
import dev.auden.library.db.FollowedArtistEntity
import dev.auden.library.db.LyricsVariantEntity
import dev.auden.library.db.PlaylistEntity
import dev.auden.library.db.PlaylistEntryEntity
import dev.auden.library.db.PlaylistOriginEntity
import dev.auden.library.db.SongLyricsPrefEntity
import dev.auden.library.db.SpotifyMatchEntity
import dev.auden.library.db.TrackEditEntity
import dev.auden.library.db.TrackEntity
import dev.auden.metadata.SongEditStore
import dev.auden.profile.ProfileStore
import dev.auden.sync.LibrarySyncs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The whole of what Auden knows about you, as one JSON file you own.
 *
 * Two errands, and they are the same errand: moving to a new phone, and being
 * able to see what is being kept. Everything Replay counts lives only on this
 * device, which is the point of it — and the flip side of that is that a factory
 * reset takes it with no way back, so there has to be a way out.
 *
 * ## What is in it
 *
 * Every preference except credentials (see [AppSettings.exportPrefs]), every
 * month of listening, and the local library: the songs it knows (with how they
 * were identified and matched), the playlists and their order, the lyrics kept
 * for each song with the chosen provider and timing, and the remembered Spotify
 * matches, and the changes made to songs' details with their covers. Also the likes and playlists kept on the device (`OfflinePlaylists`),
 * the Listen Together nickname and, inside the settings, the Auden profile —
 * so a restore on a second device makes it the same listener to a party and to
 * Connect. Not the audio cache, the downloaded files or the artwork: those are
 * megabytes that re-fetch themselves, and a backup that is mostly cache is one
 * nobody keeps. Rows that point at a file keep their pointer; the library
 * indexer drops those that no longer resolve on the device it is restored to.
 *
 * Files written by BitChord (schema 1, no library) still import: their
 * settings and listening are restored and the library is left alone.
 *
 * ## Typed values rather than a JSON object
 *
 * Preferences come off Android as `Map<String, Any?>` and go back the same way,
 * where the *type* decides which `put` is called. Written as plain JSON, `0.5`
 * comes back a Double and lands in a Float preference as a class-cast crash the
 * first time it is read — weeks later, in a settings screen, with nothing
 * pointing at the import. So each value carries its type and is parsed back into
 * exactly the type it left as, and anything unrecognised is skipped rather than
 * guessed at.
 */
object Backup {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /** The same rules without the indentation, for copies no one reads by eye. */
    private val compactJson = Json(json) { prettyPrint = false }

    /** A suggested filename, dated so successive exports don't collide. */
    fun suggestedName(): String =
        "auden-backup-${DateTimeFormatter.ofPattern("yyyy-MM-dd").format(
            Instant.now().atZone(ZoneId.systemDefault()),
        )}.json"

    /**
     * Writes a backup to [target], a document the user picked.
     *
     * Through the content resolver rather than a [java.io.File] because the
     * destination is wherever they chose — Drive, a USB stick, a folder this app
     * has no path to and no permission for. The picker grants access to that one
     * document and nothing else, which is the correct amount.
     */
    suspend fun exportTo(context: Context, target: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target, "wt")
                ?.use { writeTo(context, it, pretty = true) }
                ?: error("Couldn't open that file for writing")
        }
    }

    /**
     * Writes a backup into [out], returning how many months of listening it
     * held. [out] is left open: the caller owns it.
     *
     * Streamed rather than built as one String and then copied to bytes, which
     * held the whole file in memory twice over. [pretty] is for a file someone
     * may open and read; the Drive copy is compressed and never read by a
     * person, so it goes without.
     */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun writeTo(context: Context, out: OutputStream, pretty: Boolean): Int = withContext(Dispatchers.IO) {
        val buckets = ListeningStats.exportAll()
        val db = AudenDb.get(context).backup()
        val library = LibraryData(
            tracks = db.tracks(),
            playlists = db.playlists(),
            entries = db.entries(),
            lyricsVariants = db.lyricsVariants(),
            lyricsPrefs = db.lyricsPrefs(),
            spotifyMatches = db.spotifyMatches(),
            playlistOrigins = db.playlistOrigins(),
            followedArtists = db.followedArtists(),
            trackEdits = db.trackEdits(),
        ).let { it.copy(editCovers = SongEditStore.exportCovers(context, it.trackEdits.orEmpty())) }
        val file = BackupFile(
            versionName = BuildConfig.VERSION_NAME,
            exportedAt = Instant.now().toString(),
            settings = AppSettings.exportPrefs().mapNotNull { (key, value) ->
                PrefValue.of(value)?.let { key to it }
            }.toMap(),
            listening = buckets,
            library = library,
            offlinePlaylists = OfflinePlaylists.exportPrefs().mapNotNull { (key, value) ->
                PrefValue.of(value)?.let { key to it }
            }.toMap(),
            listenTogether = ListenTogetherData(nickname = ListenTogether.nickname()),
        )
        (if (pretty) json else compactJson).encodeToStream(BackupFile.serializer(), file, out)
        out.flush()
        buckets.size
    }

    /**
     * Reads [source] and replaces this device's settings and listening with it.
     *
     * Validated before anything is written: a file that isn't one of ours, or is
     * from a schema this build can't read, is refused whole. A half-applied
     * import is worse than a refused one — it leaves settings from two devices
     * mixed together with nothing to say which came from where.
     */
    suspend fun importFrom(context: Context, source: Uri): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(source)
                ?.use { readFrom(context, it) }
                ?: error("Couldn't open that file")
        }
    }

    /**
     * Reads a backup from [input] and applies it, under the same all-or-nothing
     * rule as [importFrom]. [input] is left open: the caller owns it.
     */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun readFrom(context: Context, input: InputStream): Summary = withContext(Dispatchers.IO) {
        val file = runCatching { json.decodeFromStream(BackupFile.serializer(), input) }
            .getOrElse { error("That doesn't look like an Auden backup") }
        require(file.app == APP_TAG || file.app == LEGACY_APP_TAG) { "That backup is from another app" }
        require(file.version <= SCHEMA_VERSION) {
            "That backup was written by a newer version of Auden"
        }

        // With no sync looking at the library while it is half one and half the other; see [LibrarySync.replacing].
        val summary = LibrarySyncs.get(context).replacing {
            // The library goes first and as one transaction: if it is refused nothing else has changed.
            file.library?.let { lib ->
                // Before the rows that name them, so no edit is shown without its picture.
                SongEditStore.importCovers(context, lib.editCovers)
                AudenDb.get(context).backup().replaceAll(
                    lib.tracks, lib.playlists, lib.entries, lib.lyricsVariants, lib.lyricsPrefs, lib.spotifyMatches,
                    lib.playlistOrigins, lib.followedArtists, lib.trackEdits,
                )
                LocalPlaylists.reload()
            }
            // A file the computer wrote holds the listening of every device it knows: what the linked ones send
            // as their own is taken out. The others are taken out as they arrive; see [LinkedListening.restored].
            val exportDay = LinkedListening.exportDay(file.exportedAt)
            val listening = if (file.origin != "web" || exportDay == null) {
                file.listening
            } else {
                LinkedListening.withoutHeld(file.listening, exportDay)
            }
            ListeningStats.importAll(listening)
            runCatching { LinkedListening.restored(file.exportedAt, listening.map { it.month }) }
            // Read before the settings are replaced: a file that carries no profile (an older one, or one the
            // web made) must leave this device's in place rather than reset who it is.
            val profileBefore = ProfileStore.current()
            // What this library lacks now, the listener did not take out: nothing of it is to be taken out of the account.
            dev.auden.ytmusic.YtMusicSync.libraryReplaced()
            AppSettings.importPrefs(file.settings.mapValues { it.value.decoded() })
            // Shares AppSettings' preference file, so it has already been
            // overwritten by the line above — it just doesn't know yet.
            SearchHistory.reload()
            // Null in a file from before they were carried: those are then left as they are.
            file.offlinePlaylists?.let { prefs -> OfflinePlaylists.importPrefs(prefs.mapValues { it.value.decoded() }) }
            file.listenTogether?.let { ListenTogether.restoreNickname(it.nickname) }
            // Also in AppSettings' file. The profile the backup carried is adopted as it is, with its party id
            // and Connect room: that is how a second device becomes the same listener.
            ProfileStore.reloadAfterRestore(
                restored = file.settings[ProfileStore.KEY]?.decoded() as? String,
                previous = profileBefore,
            )
            Summary(
                months = file.listening.size,
                settings = file.settings.size,
                from = file.versionName,
                at = file.exportedAt,
                playlists = file.library?.playlists?.size ?: 0,
                songs = file.library?.tracks?.size ?: 0,
            )
        }
        LibrarySyncs.notifyRestored()
        summary
    }

    /** What an import turned out to contain, for the line shown afterwards. */
    data class Summary(
        val months: Int,
        val settings: Int,
        val from: String,
        val at: String,
        val playlists: Int = 0,
        val songs: Int = 0,
    )

    private const val APP_TAG = "auden"

    /** What BitChord wrote in the same field; its files still import. */
    private const val LEGACY_APP_TAG = "bitchord"

    /**
     * Bump when the shape below stops being readable by an older build. A file
     * from a *newer* schema is refused rather than partially read; one from an
     * older schema is read as-is, since every field has a default.
     */
    private const val SCHEMA_VERSION = 2

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    data class BackupFile(
        val app: String = APP_TAG,
        val version: Int = SCHEMA_VERSION,
        /** Which build wrote it — for the reader, not for any logic here. */
        val versionName: String = "",
        val exportedAt: String = "",
        val settings: Map<String, PrefValue> = emptyMap(),
        val listening: List<StoredBucket> = emptyList(),
        /** Null in a file from before the local library existed; the import then leaves the library alone. */
        val library: LibraryData? = null,
        /**
         * The on-device likes and playlists (`bitchord_offline_playlists`: Liked and its songs, the other
         * playlists, the hidden account likes), as typed preferences. Null in an older file, or one the web
         * wrote: the import then leaves them alone. Older builds ignore it.
         */
        val offlinePlaylists: Map<String, PrefValue>? = null,
        /** The Listen Together nickname, which lives outside the settings file. Null: left alone. */
        val listenTogether: ListenTogetherData? = null,
        /** "web" in a file the computer wrote. Read only: never in a file written here. */
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val origin: String? = null,
    )

    @Serializable
    data class ListenTogetherData(
        /** Blank when none was chosen; restored as it is, since a no-account Connect room is its hash. */
        val nickname: String = "",
    )

    /** Auden's own database, row for row. Track ids are kept so playlist entries still point at their songs. */
    @Serializable
    data class LibraryData(
        val tracks: List<TrackEntity> = emptyList(),
        val playlists: List<PlaylistEntity> = emptyList(),
        val entries: List<PlaylistEntryEntity> = emptyList(),
        val lyricsVariants: List<LyricsVariantEntity> = emptyList(),
        val lyricsPrefs: List<SongLyricsPrefEntity> = emptyList(),
        val spotifyMatches: List<SpotifyMatchEntity> = emptyList(),
        /**
         * Where imported playlists came from (the source's last listing, when it was read). Null in a file from
         * before they were carried: the restore then keeps the device's own, for the playlists that came back.
         */
        val playlistOrigins: List<PlaylistOriginEntity>? = null,
        /** The artists followed in Auden. Null in an older file: the device's own are kept. */
        val followedArtists: List<FollowedArtistEntity>? = null,
        /** What the listener changed about songs' details. Null in an older file: the device's own are kept. */
        val trackEdits: List<TrackEditEntity>? = null,
        /** The covers those changes use, by file name, as Base64. */
        val editCovers: Map<String, String> = emptyMap(),
    )

    /** One preference, with the type it has to be restored as. */
    @Serializable
    data class PrefValue(
        val type: String,
        val value: String? = null,
        val values: List<String> = emptyList(),
    ) {
        fun decoded(): Any? = when (type) {
            BOOLEAN -> value?.toBooleanStrictOrNull()
            INT -> value?.toIntOrNull()
            LONG -> value?.toLongOrNull()
            FLOAT -> value?.toFloatOrNull()
            STRING -> value
            STRING_SET -> values.toSet()
            else -> null
        }

        companion object {
            /**
             * Numbers go out as strings on purpose. JSON has one number type and
             * every parser picks its own Kotlin type back off it, which is
             * exactly the ambiguity this whole class exists to remove.
             */
            fun of(value: Any?): PrefValue? = when (value) {
                is Boolean -> PrefValue(BOOLEAN, value.toString())
                is Int -> PrefValue(INT, value.toString())
                is Long -> PrefValue(LONG, value.toString())
                is Float -> PrefValue(FLOAT, value.toString())
                is String -> PrefValue(STRING, value)
                is Set<*> -> PrefValue(STRING_SET, values = value.filterIsInstance<String>())
                else -> null
            }

            private const val BOOLEAN = "bool"
            private const val INT = "int"
            private const val LONG = "long"
            private const val FLOAT = "float"
            private const val STRING = "string"
            private const val STRING_SET = "stringSet"
        }
    }
}
