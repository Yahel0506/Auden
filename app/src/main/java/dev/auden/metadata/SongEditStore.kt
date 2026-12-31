package dev.auden.metadata

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import dev.auden.library.db.AudenDb
import dev.auden.library.db.TrackEditEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/**
 * The listener's edits on disk: the rows in [AudenDb] and the pictures chosen as covers, which are copied into
 * the app so they outlive the photo or the address they came from. [SongEdits] is the copy in memory.
 */
object SongEditStore {

    private const val TAG = "SongEdits"
    private const val COVER_PREFIX = "cover:"
    private const val COVER_DIR = "edit-covers"

    /** What a cover file of this app's is called: the hash of its bytes. Anything else in a backup is refused. */
    private val COVER_NAME = Regex("[0-9a-f]{64}\\.jpg")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Keeps [SongEdits] in step with the database from now on. */
    fun init(context: Context) {
        val app = context.applicationContext
        // A write the app died in the middle of is undone as soon as it is back.
        scope.launch { runCatching { SongFiles.recoverPending(app) } }
        scope.launch {
            runCatching {
                AudenDb.get(app).edits().observeAll().collect { rows -> publish(app, rows) }
            }.onFailure { Log.w(TAG, "could not read the song edits: ${it.message}") }
        }
    }

    /** What [row] says, with its cover as an address that can be drawn. */
    fun editOf(context: Context, row: TrackEditEntity): SongEdit = keyed(row) { name -> fileUriOf(context, name) }.edit

    private fun publish(context: Context, rows: List<TrackEditEntity>) {
        SongEdits.publish(rows.map { keyed(it) { name -> fileUriOf(context, name) } })
    }

    /** A row as [SongEdits] takes it; [coverUri] says where a kept picture is, or null when it is gone. */
    internal fun keyed(row: TrackEditEntity, coverUri: (String) -> String?): KeyedSongEdit = KeyedSongEdit(
        key = row.songKey,
        localUri = row.localUri,
        edit = SongEdit(
            title = row.title,
            artist = row.artist,
            album = row.album,
            albumArtist = row.albumArtist,
            genre = row.genre,
            year = row.year,
            trackNumber = row.trackNumber,
            discNumber = row.discNumber,
            cover = row.cover?.let { if (it.startsWith(COVER_PREFIX)) coverUri(it.removePrefix(COVER_PREFIX)) else it },
        ),
    )

    private fun coverDir(context: Context) = File(context.filesDir, COVER_DIR)

    private fun fileUriOf(context: Context, name: String): String? =
        File(coverDir(context), name).takeIf { it.isFile }?.let { Uri.fromFile(it).toString() }

    /** The picture file a stored cover stands for, if it is one of this app's. */
    fun coverFile(context: Context, stored: String?): File? =
        stored?.takeIf { it.startsWith(COVER_PREFIX) }
            ?.let { File(coverDir(context), it.removePrefix(COVER_PREFIX)) }
            ?.takeIf { it.isFile }

    /** Keeps [jpeg] and returns what a row refers to it by. */
    suspend fun keepCover(context: Context, jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        val name = sha256(jpeg) + ".jpg"
        val folder = coverDir(context).apply { mkdirs() }
        val target = File(folder, name)
        if (!target.isFile) {
            val part = File(folder, "$name.part")
            part.writeBytes(jpeg)
            check(part.renameTo(target) || target.isFile) { "could not keep the cover" }
        }
        COVER_PREFIX + name
    }

    /** The row for [song], if it has one. */
    suspend fun rowFor(context: Context, song: Song): TrackEditEntity? =
        AudenDb.get(context).edits().of(song.editKey(), song.localUri).lastOrNull()

    /**
     * Stores [row] as the edit of [song], or removes its edit when [row] is null. The memory copy is updated
     * before this returns, so what comes next already shows it.
     */
    suspend fun store(context: Context, song: Song, row: TrackEditEntity?) = withContext(Dispatchers.IO) {
        val dao = AudenDb.get(context).edits()
        dao.replace(song.editKey(), song.localUri, row)
        val rows = dao.all()
        publish(context, rows)
        forgetUnusedCovers(context, rows)
    }

    private fun forgetUnusedCovers(context: Context, rows: List<TrackEditEntity>) {
        val used = rows.mapNotNullTo(HashSet()) { it.cover?.removePrefix(COVER_PREFIX) }
        // A picture just kept has no row yet, so only those that have sat there a while go.
        val old = System.currentTimeMillis() - UNUSED_COVER_AGE_MS
        coverDir(context).listFiles()?.filter { it.name !in used && it.lastModified() < old }?.forEach { it.delete() }
    }

    private const val UNUSED_COVER_AGE_MS = 60 * 60 * 1000L

    // ── Backup ──────────────────────────────────────────────────────────────

    /** The pictures [rows] refer to, by file name, as Base64. */
    fun exportCovers(context: Context, rows: List<TrackEditEntity>): Map<String, String> =
        rows.mapNotNull { coverFile(context, it.cover) }.distinctBy { it.name }
            .associate { it.name to Base64.getEncoder().encodeToString(it.readBytes()) }

    /** Writes back the pictures a backup carried. */
    fun importCovers(context: Context, covers: Map<String, String>) =
        writeCovers(coverDir(context), covers)

    internal fun writeCovers(folder: File, covers: Map<String, String>) {
        if (covers.isEmpty()) return
        folder.mkdirs()
        for ((name, data) in covers) {
            if (!COVER_NAME.matches(name)) continue
            val bytes = runCatching { Base64.getDecoder().decode(data) }.getOrNull() ?: continue
            if (sha256(bytes) + ".jpg" != name) continue
            File(folder, name).writeBytes(bytes)
        }
    }

    internal fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
