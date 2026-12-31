package com.music.bitchord.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.music.bitchord.data.DebugLog as Log
import androidx.core.content.ContextCompat
import com.music.bitchord.data.local.LocalFileNames
import com.music.bitchord.data.local.LocalLeftOut
import com.music.bitchord.data.local.LocalMusicFilter
import com.music.bitchord.data.local.LocalMusicRules
import com.music.bitchord.data.local.LocalMusicSettings
import com.music.bitchord.data.local.LocalReadingRules
import com.music.bitchord.data.local.LocalRow
import com.music.bitchord.data.local.Verdict
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object LocalMediaRepository {

    private const val TAG = "BitChord"
    /** Check if storage/audio permission is granted to query device local music. */
    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Retrieves all songs in the `Music/BitChord` directory, combining app downloads
     * with any local audio files present in that folder.
     *
     * The download record is the better source for a title and a credit — it
     * holds what the catalogue row said, not what a scanner guessed off a
     * filename — but it only started carrying the album at all recently, and
     * an album page's rows never name their own release. So whatever the media
     * scanner read off each file is collected alongside and used to fill the
     * gaps, which is what keeps the Albums tab from being empty for everything
     * downloaded before that field existed.
     */
    suspend fun getDownloadedSongs(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val appDownloads = Downloads.getDownloadedSongs(context)
        val knownUris = appDownloads.mapNotNull { it.localUri }.toSet()
        val extraSongs = mutableListOf<Song>()

        /** uri to what the media scanner read off that file. */
        val scanned = mutableMapOf<String, ScannedTags>()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )
                // Both names: what the folder is called now, and what it was before the rename.
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val selectionArgs = arrayOf("%${DownloadStore.FOLDER}%", "%BitChord%")

                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val tags = ScannedTags(
                            albumName = cursor.getString(albumCol).cleanTag(),
                            artworkUrl = trackArtworkUrl(contentUri),
                            dateAddedSeconds = cursor.getLong(dateAddedCol),
                            dateModifiedSeconds = cursor.getLong(dateModifiedCol),
                        )
                        scanned[contentUri] = tags
                        if (contentUri !in knownUris && isAudioFileName(name)) {
                            extraSongs.add(buildSongFromUri(context, contentUri, name, tags))
                        }
                    }
                }
            } else {
                val folder = File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_MUSIC,
                    ),
                    DownloadStore.FOLDER,
                )
                if (folder.exists() && folder.isDirectory) {
                    // Folders now: Artist/Album/Song, however deep the template goes.
                    folder.walkTopDown().forEach { file ->
                        if (file.isFile && isAudioFileName(file.name)) {
                            val uriStr = Uri.fromFile(file).toString()
                            if (uriStr !in knownUris) {
                                val modified = file.lastModified().takeIf { it > 0 }?.div(1_000)
                                extraSongs.add(
                                    buildSongFromUri(
                                        context,
                                        uriStr,
                                        file.name,
                                        ScannedTags(null, null, modified, modified),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Failed scanning Music/BitChord directory: ${it.message}") }

        val filled = appDownloads.map { song ->
            val uri = song.localUri ?: return@map song
            val tags = scanned[uri] ?: return@map song
            song.copy(
                albumName = song.albumName ?: tags.albumName,
                localDateAddedSeconds = tags.dateAddedSeconds,
                localDateModifiedSeconds = tags.dateModifiedSeconds,
            )
        }

        (filled + extraSongs).distinctBy { it.localUri ?: it.videoId }
    }

    /**
     * The parts of a scanner row worth reading back — everything else about a
     * download is better known from the record that made it.
     */
    private class ScannedTags(
        val albumName: String?,
        val artworkUrl: String?,
        val dateAddedSeconds: Long?,
        val dateModifiedSeconds: Long?,
    )

    /** What MediaStore writes into a column it has nothing for. */
    private fun String?.cleanTag(): String? =
        takeUnless { it.isNullOrBlank() || it == "<unknown>" }

    /**
     * A way for a build to look beyond MediaStore — the Android TV app reads USB
     * drives MediaStore does not index. Handed what MediaStore found (nothing,
     * without the storage permission) and returns the list to use. Null on the
     * phone, where MediaStore is the whole story.
     */
    @Volatile
    var extraLocalMusic: (suspend (Context, List<Song>) -> List<Song>)? = null

    /** One audio file the device holds, and what the listener's rules make of it. */
    data class ScannedFile(val row: LocalRow, val verdict: Verdict)

    /** What one scan found: [songs] to list, and every file in [files], listed or not. */
    class LocalScan(
        val songs: List<Song>,
        val files: List<ScannedFile>,
        val failed: Boolean = false,
        /** Downloads the folder rules keep out of Local music. They are still downloaded. */
        val hiddenDownloads: List<Song> = emptyList(),
    ) {
        /** Every song the app has from the device, for whatever is not a list of Local music. */
        val deviceMusic: List<Song> get() = if (hiddenDownloads.isEmpty()) songs else songs + hiddenDownloads

        /** The files that are there but not listed. Nothing that keeps them may take them for deleted. */
        val leftOutUris: Set<String> by lazy { files.filter { it.verdict != Verdict.SHOWN }.mapTo(HashSet()) { it.row.uri } }
    }

    /** The Local music lists: the music on the device, as the listener's rules leave it. */
    suspend fun getLocalMusic(context: Context): List<Song> = scan(context).songs

    /** [getLocalMusic] and the downloads kept out of it, for playing and finding what is on the device. */
    suspend fun getDeviceMusic(context: Context): List<Song> = scan(context).deviceMusic

    suspend fun scan(context: Context): LocalScan = withContext(Dispatchers.IO) {
        // A scan reads every audio row on the device, and several surfaces ask for it in the same breath (a page, the
        // library index, a search). One scan answers them all until MediaStore or the rules change.
        // A build with its own source (the TV's USB drives) has no change signal for it, so it always scans.
        if (extraLocalMusic != null) return@withContext scanLocalMusic(context)
        val appContext = context.applicationContext
        watchMediaStore(appContext)
        val key = ScanKey(
            version = mediaStoreVersion.get(),
            rules = LocalMusicSettings.rules.value,
            saved = Downloads.saved.value,
            permitted = hasStoragePermission(appContext),
        )
        scanCache?.let { if (it.key == key && System.nanoTime() - it.at < SCAN_TTL_NANOS) return@withContext it.scan }
        val scan = scanLocalMusic(context)
        // An empty answer may be a scan that failed; never keep one of those.
        if (!scan.failed && scan.files.isNotEmpty()) scanCache = CachedScan(key, scan, System.nanoTime())
        scan
    }

    /** Forgets the last scan, for a listener asking to read the device again. */
    fun forgetScan() {
        scanCache = null
    }

    private class ScanKey(
        val version: Long,
        val rules: LocalMusicRules,
        val saved: Map<String, String>,
        val permitted: Boolean,
    ) {
        override fun equals(other: Any?) = other is ScanKey && version == other.version &&
            rules == other.rules && saved === other.saved && permitted == other.permitted
        override fun hashCode() = version.hashCode()
    }

    private class CachedScan(val key: ScanKey, val scan: LocalScan, val at: Long)

    @Volatile private var scanCache: CachedScan? = null
    private val mediaStoreVersion = java.util.concurrent.atomic.AtomicLong()
    private val SCAN_TTL_NANOS = 60_000_000_000L
    private val watching = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Bumps [mediaStoreVersion] whenever MediaStore audio changes, which is what makes the cached scan stale. */
    private fun watchMediaStore(appContext: Context) {
        if (!watching.compareAndSet(false, true)) return
        appContext.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { mediaStoreVersion.incrementAndGet() }
                override fun onChange(selfChange: Boolean, uri: android.net.Uri?) { mediaStoreVersion.incrementAndGet() }
            },
        )
    }

    private suspend fun scanLocalMusic(context: Context): LocalScan {
        if (!hasStoragePermission(context)) return withExtras(context, emptyList(), emptyList(), failed = true)

        // This scan runs over every audio file on the device, which includes
        // whatever this app has downloaded into Music/BitChord alongside
        // everything else — but by content URI, the only thing MediaStore
        // offers here, that download is indistinguishable from a file the
        // user copied on by hand. Reversing [Downloads.saved] hands a
        // downloaded track its real YouTube id back, which is what lets
        // the old tracker recognise it as a video worth registering a play
        // for — a content URI fails its id check on purpose, since most rows
        // here really are just local files with nothing to sync.
        val videoIdByUri = Downloads.saved.value.entries.associate { (id, uri) -> uri to id }
        var rules = LocalMusicSettings.rules.value
        val found = mutableListOf<Pair<LocalRow, Song>>()

        android.os.Trace.beginSection("LocalMediaRepository.getLocalMusic")
        val read = runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                AUDIO_PROJECTION,
                // Every row: what is left out has to be known too, to say why and to keep it apart from what is gone.
                null,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { cursor ->
                val columns = AudioColumns(cursor)
                while (cursor.moveToNext()) {
                    val song = columns.song(cursor, videoIdByUri, rules.reading)
                    found += columns.row(cursor, song.localUri!!, song.localUri in videoIdByUri) to song
                }
            } ?: error("no cursor")
        }.onFailure { Log.w(TAG, "Failed scanning device local music: ${it.message}") }
        android.os.Trace.endSection()

        if (rules.folders.keepShownMessaging && read.isSuccess && found.isNotEmpty()) {
            val rows = found.map { it.first }
            LocalMusicSettings.update { LocalMusicFilter.keepingShownMessaging(it, rows) }
            rules = LocalMusicSettings.rules.value
        }

        val sorted = LocalMusicFilter(rules).sort(found)
        val files = found.mapIndexed { index, (row, _) -> ScannedFile(row, sorted.verdicts[index]) }
        // Only what is offered nowhere: a download kept out of Local music keeps its file everywhere else.
        if (read.isSuccess) LocalLeftOut.publish(context, sorted.leftOut)
        return withExtras(context, sorted.shown, files, read.isFailure, sorted.hiddenDownloads)
    }

    /** What [extraLocalMusic] adds to MediaStore's [songs], under the same rules. */
    private suspend fun withExtras(
        context: Context,
        songs: List<Song>,
        files: List<ScannedFile>,
        failed: Boolean,
        hiddenDownloads: List<Song> = emptyList(),
    ): LocalScan {
        val extra = extraLocalMusic ?: return LocalScan(songs, files, failed, hiddenDownloads)
        val filter = LocalMusicFilter(LocalMusicSettings.rules.value)
        val known = songs.mapNotNullTo(HashSet()) { it.localUri }
        // A file MediaStore knows and the rules left out must not come back by way of the drive listing.
        val left = files.filter { it.verdict != Verdict.SHOWN }.mapNotNullTo(HashSet()) { it.row.path }
        val added = extra(context, songs).filterNot { it.localUri in known || it.localPath in left }.map { song ->
            val row = LocalRow(
                uri = song.localUri ?: song.videoId,
                path = song.localPath,
                displayName = song.localPath?.substringAfterLast('/') ?: song.title,
                durationMs = (dev.auden.library.SongIdentity.seconds(song.durationText) ?: 0) * 1000L,
            )
            song to ScannedFile(row, filter.verdict(row))
        }
        return LocalScan(
            songs + added.filter { it.second.verdict == Verdict.SHOWN }.map { it.first },
            files + added.map { it.second },
            failed,
            hiddenDownloads + added.filter { it.second.verdict != Verdict.SHOWN && filter.isDownload(it.second.row) }.map { it.first },
        )
    }

    private val AUDIO_PROJECTION = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATA,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.DATE_MODIFIED,
        MediaStore.Audio.Media.TRACK,
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.IS_MUSIC,
        MediaStore.Audio.Media.IS_ALARM,
        MediaStore.Audio.Media.IS_NOTIFICATION,
        MediaStore.Audio.Media.IS_RINGTONE,
    ) + (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) arrayOf(MediaStore.Audio.Media.IS_PODCAST) else emptyArray()) +
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            arrayOf(MediaStore.Audio.Media.GENRE, MediaStore.Audio.Media.ALBUM_ARTIST)
        } else {
            emptyArray()
        }

    /**
     * Where [AUDIO_PROJECTION]'s columns landed in one cursor, looked up once
     * rather than per row — and the one reading of a row into a [Song], so a
     * file opened from a file manager comes out exactly as the same file does
     * in Local Music. That sameness is what lets a like or a playlist entry
     * made from either be found from the other.
     */
    private class AudioColumns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val displayName = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
        val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val data = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        val dateAdded = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val dateModified = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
        val track = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
        val genre = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
        val albumArtist = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST) else -1
        val size = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
        val isMusic = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
        val isAlarm = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
        val isNotification = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
        val isRingtone = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
        val isPodcast = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.Audio.Media.IS_PODCAST) else -1

        /** What the filter judges this row by. */
        fun row(cursor: Cursor, contentUri: String, isDownload: Boolean): LocalRow {
            fun flag(column: Int) = column >= 0 && cursor.getInt(column) != 0
            return LocalRow(
                uri = contentUri,
                path = cursor.getString(data),
                displayName = cursor.getString(displayName).orEmpty(),
                durationMs = cursor.getLong(duration),
                sizeBytes = if (size >= 0) cursor.getLong(size).takeIf { it > 0 } else null,
                isMusic = isMusic < 0 || flag(isMusic),
                isAlarm = flag(isAlarm),
                isNotification = flag(isNotification),
                isRingtone = flag(isRingtone),
                isPodcast = flag(isPodcast),
                isDownload = isDownload,
            )
        }

        fun song(cursor: Cursor, videoIdByUri: Map<String, String>, reading: LocalReadingRules): Song {
            val rowId = cursor.getLong(id)
            val name = cursor.getString(displayName).orEmpty()
            val durationMs = cursor.getLong(duration)
            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, rowId).toString()
            val taggedTitle = cursor.getString(title).cleanTag()?.removeAudioExtension()
            val taggedArtist = cursor.getString(artist).cleanTag()
            val base = name.substringBeforeLast('.')
            // With no tags MediaStore gives the file's name as the title, and no artist.
            val named = if (reading.fileNameTags && taggedArtist == null && base.isNotBlank() &&
                (taggedTitle == null || taggedTitle == base)
            ) {
                LocalFileNames.parse(base)
            } else {
                null
            }
            val songTitle = named?.title
                ?: taggedTitle
                ?: base.takeIf { it.isNotBlank() }
                ?: "Track $rowId"
            val trackNumber = (
                if (track >= 0 && !cursor.isNull(track)) trackNumberFromMediaStore(cursor.getInt(track)) else null
                ) ?: named?.track
            val disc = if (track >= 0 && !cursor.isNull(track)) discNumberFromMediaStore(cursor.getInt(track)) else null
            return Song(
                videoId = videoIdByUri[contentUri] ?: contentUri,
                title = songTitle,
                artist = taggedArtist ?: named?.artist ?: "Unknown Artist",
                thumbnailUrl = trackArtworkUrl(contentUri),
                durationText = durationMs.takeIf { it > 0 }?.let { formatDuration(it) },
                albumName = cursor.getString(album).cleanTag(),
                localUri = contentUri,
                localPath = cursor.getString(data),
                localDateAddedSeconds = cursor.getLong(dateAdded),
                localDateModifiedSeconds = cursor.getLong(dateModified),
                trackNumber = trackNumber,
                discNumber = disc,
                localGenre = if (genre >= 0) cursor.getString(genre).cleanTag() else null,
                localAlbumArtist = if (reading.albumArtist && albumArtist >= 0) cursor.getString(albumArtist).cleanTag() else null,
            )
        }
    }

    /**
     * The cover for one track, not its album. MediaStore files every untagged
     * song under an album named after its folder ("Music", "Download"), so
     * `audio/albumart/<albumId>` handed every one of them the first file's
     * picture. `audio/media/<id>/albumart` reads the art embedded in that very
     * file, falling back to a cover image in its folder as the album URI did.
     * Plain string work, so the unit tests' stub Uri never gets in the way.
     */
    internal fun trackArtworkUrl(contentUri: String): String = "$contentUri/albumart"

    /**
     * Which of [songs] still have a file behind them, in their order — for an
     * offline playlist, whose record outlives a file deleted from under it.
     *
     * One MediaStore query for every row it indexes, by id, rather than a
     * listing of the whole device; a `file://` row is asked of the disk. Rows
     * this can't check — another provider's, or every row while the storage
     * permission is missing — are kept: hiding a track because it couldn't be
     * looked at would empty a playlist over a permission prompt.
     */
    suspend fun present(context: Context, songs: List<Song>): List<Song> = withContext(Dispatchers.IO) {
        val mediaIds = songs.mapNotNull { it.localUri?.mediaStoreAudioId() }
        val existing = HashSet<Long>()
        val canAsk = mediaIds.isNotEmpty() && runCatching {
            mediaIds.distinct().chunked(500).forEach { chunk ->
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})",
                    null,
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) existing += cursor.getLong(0)
                }
            }
        }.isSuccess
        // MediaStore only answers for files this app may see. Without the
        // permission its silence is not an answer, except for this app's own
        // downloads, which it always sees.
        val trustMissing = canAsk && hasStoragePermission(context)
        songs.filter { song ->
            val uri = song.localUri ?: return@filter false
            val id = uri.mediaStoreAudioId()
            when {
                id != null -> id in existing || !trustMissing
                uri.startsWith("file://") -> Uri.parse(uri).path?.let { File(it).exists() } != false
                else -> true
            }
        }
    }

    /** The row id of a `content://media/…/audio/media/<id>` uri, else null. */
    private fun String.mediaStoreAudioId(): Long? {
        if (!startsWith("content://media/")) return null
        val uri = Uri.parse(this)
        val segments = uri.pathSegments
        if (segments.size < 2 || segments[segments.size - 2] != "media" || "audio" !in segments) return null
        return segments.last().toLongOrNull()
    }

    /**
     * A file another app handed over to be played — "Open with" from a file
     * manager, a tap on an attachment.
     *
     * Read as Local Music would read it whenever MediaStore indexes it, so a
     * heart or a playlist entry made from here is the same entry the Local
     * Music folder shows; otherwise off the file's own tags, under the name
     * the sending app gave it.
     */
    suspend fun songFromUri(context: Context, uri: Uri): Song = withContext(Dispatchers.IO) {
        mediaStoreRow(context, uri)?.let { return@withContext it }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audio"
        buildSongFromUri(context, uri.toString(), name)
    }

    /** The MediaStore row behind [uri], when there is one this app may read. */
    private fun mediaStoreRow(context: Context, uri: Uri): Song? = runCatching {
        val resolver = context.contentResolver
        val (target, selection, args) = when {
            uri.scheme == "file" -> {
                val path = uri.path ?: return@runCatching null
                Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "${MediaStore.Audio.Media.DATA} = ?", arrayOf(path))
            }
            uri.authority == MediaStore.AUTHORITY -> Triple(uri, null, null)
            // A documents-provider uri (most file managers) names the same
            // file MediaStore does under another id; API 29 can translate.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && DocumentsContract.isDocumentUri(context, uri) ->
                Triple(MediaStore.getMediaUri(context, uri) ?: return@runCatching null, null, null)
            else -> return@runCatching null
        }
        resolver.query(target, AUDIO_PROJECTION, selection, args, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val videoIdByUri = Downloads.saved.value.entries.associate { (id, saved) -> saved to id }
            AudioColumns(cursor).song(cursor, videoIdByUri, LocalMusicSettings.rules.value.reading)
        }
    }.getOrNull()

    /** Where the picked folder with the document id [treeId] is on disk, as it is written there; null for one of a kind unknown here. */
    internal fun pathOfTree(treeId: String): String? {
        if (treeId.startsWith("raw:")) return treeId.removePrefix("raw:").trimEnd('/')
        if (':' !in treeId) return null
        val volume = treeId.substringBefore(':')
        val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
        return listOf(root, treeId.substringAfter(':').trim('/')).filter { it.isNotEmpty() }.joinToString("/")
    }

    private fun String.removeAudioExtension(): String {
        val extension = substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (extension in LocalMusicFilter.USUAL_FORMATS || extension == "wav") {
            substringBeforeLast('.').ifBlank { this }
        } else {
            this
        }
    }

    private fun isAudioFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".flac") || lower.endsWith(".wav") ||
            lower.endsWith(".ogg") || lower.endsWith(".opus") ||
            lower.endsWith(".aac") || lower.endsWith(".webm") ||
            lower.endsWith(".3gp")
    }

    /**
     * A song built from a file in the downloads folder the app has no record of
     * — one copied in by hand, or left behind by an install whose record is
     * gone. The file's own tags are the only thing there is to go on; [scanned]
     * fills in what the retriever couldn't read, since the media scanner and
     * `MediaMetadataRetriever` do not agree on every container.
     */
    private fun buildSongFromUri(
        context: Context,
        uriStr: String,
        fileName: String,
        scanned: ScannedTags? = null,
    ): Song {
        var title = fileName.substringBeforeLast(".")
        var artist = "Unknown Artist"
        var albumName: String? = null
        var durationText: String? = null
        var trackNumber: Int? = null
        var embeddedArt: String? = null

        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriStr))
                val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                val metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val metaTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)

                if (!metaTitle.isNullOrBlank()) title = metaTitle
                if (!metaArtist.isNullOrBlank()) artist = metaArtist
                albumName = metaAlbum.cleanTag()
                if (metaDur != null && metaDur > 0) durationText = formatDuration(metaDur)
                trackNumber = trackNumberFromTag(metaTrack)
                // The cover is in the file; nothing else will say so for a file
                // MediaStore doesn't index. Media3 reads it for the notification,
                // and only this makes the player show it too (#1352).
                if (scanned?.artworkUrl == null) {
                    embeddedArt = cachedEmbeddedArt(File(context.filesDir, EMBEDDED_ART_DIR), uriStr, retriever.embeddedPicture)
                }
            } finally {
                retriever.release()
            }
        }

        return Song(
            videoId = uriStr,
            title = title,
            artist = artist,
            thumbnailUrl = scanned?.artworkUrl ?: embeddedArt,
            durationText = durationText,
            albumName = albumName ?: scanned?.albumName,
            localUri = uriStr,
            localDateAddedSeconds = scanned?.dateAddedSeconds,
            localDateModifiedSeconds = scanned?.dateModifiedSeconds,
            trackNumber = trackNumber,
        )
    }

    /**
     * MediaStore packs the disc into the same int (`disc * 1000 + track`), so
     * 1003 is disc 1 track 3 rather than track 1003. Unpacks it; null when the
     * scanner wrote nothing usable.
     */
    /** The disc half of the same packed int: 2003 is disc 2; null for a plain track number, which says nothing of discs. */
    internal fun discNumberFromMediaStore(raw: Int?): Int? =
        if (raw == null || raw < 1000) null else (raw / 1000).takeIf { it in 1..99 }

    internal fun trackNumberFromMediaStore(raw: Int?): Int? {
        if (raw == null || raw <= 0) return null
        val track = if (raw >= 1000) raw % 1000 else raw
        return track.takeIf { it in 1..999 }
    }

    /**
     * [picture] kept as a file under [dir], one per source [key], for Coil to
     * load like any other cover. Null when there is no picture, or it can't be
     * written. Written once: the same file opened again reuses it.
     *
     * ponytail: lives in the cache, so Android may clear it; a like or playlist
     * entry saved from here then shows no cover until the file is opened again.
     */
    internal fun cachedEmbeddedArt(dir: File, key: String, picture: ByteArray?): String? {
        if (picture == null || picture.isEmpty()) return null
        return runCatching {
            dir.mkdirs()
            val file = File(dir, "${key.hashCode().toUInt()}-${picture.size}.img")
            if (!file.exists()) file.writeBytes(picture)
            "file://${file.absolutePath}"
        }.getOrNull()
    }

    private const val EMBEDDED_ART_DIR = "embedded_art"

    /**
     * `CD_TRACK_NUMBER` arrives as `"3"` or `"3/12"`. Takes the head; null when
     * it isn't a number.
     */
    internal fun trackNumberFromTag(raw: String?): Int? {
        val head = raw?.substringBefore('/')?.trim() ?: return null
        return head.toIntOrNull()?.takeIf { it in 1..999 }
    }

    private fun formatDuration(ms: Long): String {
        val totalSecs = ms / 1000
        val minutes = totalSecs / 60
        val secs = totalSecs % 60
        return String.format(Locale.ROOT, "%d:%02d", minutes, secs)
    }
}
