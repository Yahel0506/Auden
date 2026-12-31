package com.music.bitchord.data.local

import java.util.Locale

/** What the media scanner says of one audio file, which is all the filter reads: no file is opened for it. */
data class LocalRow(
    val uri: String,
    val path: String?,
    val displayName: String,
    /** 0 or less when the scanner could not read one. */
    val durationMs: Long,
    val sizeBytes: Long? = null,
    val isMusic: Boolean = true,
    val isAlarm: Boolean = false,
    val isNotification: Boolean = false,
    val isRingtone: Boolean = false,
    val isPodcast: Boolean = false,
    /** A download Auden has on record. */
    val isDownload: Boolean = false,
) {
    /** What an exception is remembered by; the path outlives the scanner's row ids. */
    val key: String get() = path ?: uri

    /** Lower-cased extension of the file, "" for none. */
    val format: String
        get() = (path?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: displayName)
            .substringAfterLast('.', "").lowercase(Locale.ROOT)
}

/** Whether a file is shown, and if not, why. */
enum class Verdict {
    SHOWN,
    EXCLUDED_FOLDER,
    OUTSIDE_FOLDERS,
    RINGTONE,
    NOTIFICATION,
    ALARM,
    PODCAST,
    AUDIOBOOK,
    RECORDING,
    MESSAGING,
    NOT_MUSIC,
    FORMAT,
    TOO_SHORT,
    TOO_SMALL,
}

/** A scan's files as the rules leave them. */
class SortedFiles<T>(
    /** What the Local music lists offer. */
    val shown: List<T>,
    /** Downloads the folder rules keep out of those lists, and out of nothing else: they are still downloaded. */
    val hiddenDownloads: List<T>,
    /** The uris of the files to offer nowhere. Never a download's. */
    val leftOut: Set<String>,
    /** One per file, in the order given. */
    val verdicts: List<Verdict>,
)

/** [rules] applied to one file at a time. Built once per scan, so the folder lists are prepared only once. */
class LocalMusicFilter(private val rules: LocalMusicRules) {
    private val included = rules.folders.included.map { normalized(it.path) }
    private val excluded = rules.folders.excluded.map { normalized(it.path) }
    private val broughtBack = rules.folders.broughtBack.mapTo(HashSet(), ::normalized)

    /**
     * [folders] off leaves the folder rules out, for counting what a folder holds. [messaging] off stops messaging
     * apps' folders counting as non-music, for finding what the old filter showed.
     */
    fun verdict(row: LocalRow, folders: Boolean = true, messaging: Boolean = true): Verdict {
        val path = row.path?.let(::normalized)
        if (normalized(row.key) in broughtBack) return Verdict.SHOWN
        val download = isDownload(row)
        if (folders && !(download && rules.folders.alwaysShowDownloads)) {
            if (path != null && excluded.any { isWithin(path, it) }) return Verdict.EXCLUDED_FOLDER
            if (included.isNotEmpty() && (path == null || included.none { isWithin(path, it) })) return Verdict.OUTSIDE_FOLDERS
        }
        // Auden's own downloads are asked for one by one; no rule about what a file is applies to them.
        if (download) return Verdict.SHOWN
        val reading = rules.reading
        if (reading.leaveOutNonMusic) nonMusic(row, path, messaging)?.let { return it }
        // Android's own "not music", which no setting overrides: only bringing the file back does.
        if (!row.isMusic) return Verdict.NOT_MUSIC
        if (!showsFormat(reading, row.format)) return Verdict.FORMAT
        if (reading.minSeconds > 0 && row.durationMs in 1 until reading.minSeconds * 1000L) return Verdict.TOO_SHORT
        val size = row.sizeBytes
        if (size != null && size in 1 until reading.minSizeKb * 1024L) return Verdict.TOO_SMALL
        return Verdict.SHOWN
    }

    /** A download Auden has on record, or one in its download folder, whose record can be lost. */
    fun isDownload(row: LocalRow): Boolean = row.isDownload || isDownloadFolder(row.path?.let(::normalized))

    /** [found] (each file with what is made of it) sorted by the rules. */
    fun <T> sort(found: List<Pair<LocalRow, T>>): SortedFiles<T> {
        val shown = ArrayList<T>(found.size)
        val hiddenDownloads = ArrayList<T>()
        val leftOut = HashSet<String>()
        val verdicts = found.map { (row, item) ->
            val verdict = verdict(row)
            when {
                verdict == Verdict.SHOWN -> shown += item
                isDownload(row) -> hiddenDownloads += item
                else -> leftOut += row.uri
            }
            verdict
        }
        return SortedFiles(shown, hiddenDownloads, leftOut, verdicts)
    }

    private fun nonMusic(row: LocalRow, path: String?, messaging: Boolean): Verdict? {
        if (row.isRingtone) return Verdict.RINGTONE
        if (row.isNotification) return Verdict.NOTIFICATION
        if (row.isAlarm) return Verdict.ALARM
        if (row.isPodcast) return Verdict.PODCAST
        if (path == null) return null
        for ((segment, verdict) in SYSTEM_FOLDERS) if (segment in path) return verdict
        if (messaging && MESSAGING_FOLDERS.any { it in path }) return Verdict.MESSAGING
        return null
    }

    companion object {
        /**
         * The formats shown without being asked. `mp4` only reaches the audio table as audio-only MP4 (AC-4, E-AC-3,
         * ALAC), and `dsf`/`dff` are DSD.
         */
        val USUAL_FORMATS = setOf("mp3", "m4a", "mp4", "flac", "ogg", "opus", "aac", "webm", "dsf", "dff")

        private val SYSTEM_FOLDERS = listOf(
            "/alarms/" to Verdict.ALARM,
            "/notifications/" to Verdict.NOTIFICATION,
            "/ringtones/" to Verdict.RINGTONE,
            "/podcasts/" to Verdict.PODCAST,
            "/audiobooks/" to Verdict.AUDIOBOOK,
            "/recordings/" to Verdict.RECORDING,
            "/voice recorder/" to Verdict.RECORDING,
            "/sound_recorder/" to Verdict.RECORDING,
            "/call_rec/" to Verdict.RECORDING,
            "/whatsapp voice notes/" to Verdict.MESSAGING,
        )

        // Named by the app's own folders, so that a band called Telegram keeps its folder under Music.
        private val MESSAGING_FOLDERS = listOf(
            "/whatsapp audio/",
            "/whatsapp business audio/",
            "/whatsapp business voice notes/",
            "/com.whatsapp/",
            "/com.whatsapp.w4b/",
            "/org.telegram.messenger/",
            "/telegram audio/",
            "/emulated/0/telegram/",
            "/download/telegram/",
        )

        fun showsFormat(reading: LocalReadingRules, format: String): Boolean = when (format) {
            in reading.formatsOn -> true
            in reading.formatsOff -> false
            else -> reading.unusualFormats || format in USUAL_FORMATS
        }

        /**
         * [rules] with the messaging-app audio among [rows] that the old filter showed brought back. The old filter
         * only knew WhatsApp's voice notes; the rest of what these apps save was music to it.
         */
        fun keepingShownMessaging(rules: LocalMusicRules, rows: List<LocalRow>): LocalMusicRules {
            val filter = LocalMusicFilter(rules)
            val kept = rows.filter { row ->
                filter.verdict(row) == Verdict.MESSAGING && filter.verdict(row, messaging = false) == Verdict.SHOWN &&
                    row.path?.let { "/whatsapp voice notes/" !in normalized(it) } == true
            }.map { it.key }
            return rules.copy(folders = rules.folders.copy(broughtBack = rules.folders.broughtBack + kept, keepShownMessaging = false))
        }

        fun normalized(path: String): String = path.replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)

        /** Whether [path] is [folder] or lies under it; both already [normalized]. */
        fun isWithin(path: String, folder: String): Boolean =
            path.startsWith(folder) && (path.length == folder.length || path[folder.length] == '/')

        /** Where downloads are written, under the folder's name now and before the rename: a record can be lost. */
        private fun isDownloadFolder(path: String?): Boolean =
            path != null && ("/music/auden/" in path || "/music/bitchord/" in path)
    }
}

/** A folder holding music, as the folder list shows it. */
data class FoundFolder(
    val path: String,
    /** How many songs it gives the other rules, whether or not the folder is read. */
    val songs: Int,
    val excluded: Boolean,
    /** Excluded by a folder above it, so its own switch cannot bring it back. */
    val byParent: Boolean,
)

/** The folders with music in them among [rows], within the included ones when there are any. */
fun foundFolders(rules: LocalMusicRules, rows: List<LocalRow>): List<FoundFolder> {
    val filter = LocalMusicFilter(rules)
    val included = rules.folders.included.map { LocalMusicFilter.normalized(it.path) }
    val excluded = rules.folders.excluded.map { LocalMusicFilter.normalized(it.path) }
    return rows.filter { it.path != null }
        .groupBy { LocalMusicFilter.normalized(it.path!!.substringBeforeLast('/')) }
        .mapNotNull { (folder, inside) ->
            if (included.isNotEmpty() && included.none { LocalMusicFilter.isWithin(folder, it) }) return@mapNotNull null
            val songs = inside.count { filter.verdict(it, folders = false) == Verdict.SHOWN }
            val out = excluded.any { LocalMusicFilter.isWithin(folder, it) }
            if (songs == 0 && !out) return@mapNotNull null
            FoundFolder(
                path = inside.first().path!!.substringBeforeLast('/'),
                songs = songs,
                excluded = out,
                byParent = out && excluded.any { it != folder && LocalMusicFilter.isWithin(folder, it) },
            )
        }
        .sortedBy { LocalMusicFilter.normalized(it.path) }
}

/**
 * Where on disk the folder the system picker returned is, from the provider's [authority] and the folder's [treeId];
 * null for one that is not a folder of the device's storage (a cloud drive, say), which nothing could be matched with.
 */
fun pickedFolderPath(authority: String?, treeId: String): String? = when {
    treeId.startsWith("raw:") -> treeId.removePrefix("raw:").trimEnd('/')
    treeId == "downloads" -> "/storage/emulated/0/Download"
    authority != "com.android.externalstorage.documents" || ':' !in treeId -> null
    else -> {
        val volume = treeId.substringBefore(':')
        val root = when {
            volume.equals("primary", ignoreCase = true) -> "/storage/emulated/0"
            volume.equals("home", ignoreCase = true) -> "/storage/emulated/0/Documents"
            else -> "/storage/$volume"
        }
        listOf(root, treeId.substringAfter(':').trim('/')).filter { it.isNotEmpty() }.joinToString("/")
    }
}
