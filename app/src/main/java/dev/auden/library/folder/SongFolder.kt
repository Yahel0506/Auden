package dev.auden.library.folder

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.local.LocalMusicSettings
import com.music.bitchord.data.lyrics.LyricsFile
import com.music.bitchord.download.LibraryFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * What lies beside a song in its folder: the album's cover and the lyrics files, which MediaStore does not tell an app that
 * reads only audio about.
 *
 * A folder is read through the grant the listener gave when they picked it (Settings, "Local music folder", or the
 * downloads' own folder), which covers everything under it. Outside of one, what Android lets the app list directly is
 * used, which on a recent Android is nothing: there the system's own cover of the file stands, and lyrics are only the
 * ones in its tags.
 */
object SongFolder {
    /** A file beside a song: its name and an address the app can open. */
    data class Beside(val name: String, val uri: String)

    /** The folder a song is in. [albums] are the albums its songs name, asked only when the cover hangs on it. */
    internal class Folder(val name: String, val files: List<Beside>, val readAt: Long) {
        @Volatile var cover: Cover? = null
    }

    /** [uri] null: looked for, and there is none. */
    internal class Cover(val uri: String?)

    private val folders = ConcurrentHashMap<String, Folder>()
    private val paths = ConcurrentHashMap<String, String>()

    /** Covers found already, by the address of the song's own: what a caller that cannot wait is answered from. */
    private val known = ConcurrentHashMap<String, String>()

    /** The folder's grants or files changed: ask again. */
    fun forget() {
        folders.clear()
        known.clear()
    }

    /**
     * The cover in the folder of the song whose own cover is at [artwork] (`content://media/…/albumart`), or null when it
     * has none, or the address is not a local song's.
     */
    suspend fun coverFor(context: Context, artwork: String): String? {
        val song = songOfArtwork(artwork) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val path = pathOf(context, song) ?: return@runCatching null
                val folder = folderOf(context, path) ?: return@runCatching null
                (folder.cover ?: Cover(findCover(context, path, folder)).also { folder.cover = it }).uri
            }.getOrNull().also { if (it != null) known[artwork] = it else known.remove(artwork) }
        }
    }

    /** [coverFor]'s answer when it has been asked before, without looking. */
    fun knownCover(artwork: String?): String? = artwork?.let(known::get)

    /** The lyrics file for the song at [uri] in its folder, by [FolderLyrics]' rules; null when there is none. */
    suspend fun lyricsFor(context: Context, uri: String, title: String, artist: String): Beside? = withContext(Dispatchers.IO) {
        runCatching {
            val path = pathOf(context, uri) ?: return@runCatching null
            val folder = folderOf(context, path) ?: return@runCatching null
            val pick = FolderLyrics.pick(folder.files.map { it.name }, path.substringAfterLast('/'), title, artist)
            folder.files.firstOrNull { it.name == pick }
        }.getOrNull()
    }

    /** What is in [file], never more than a lyrics file can be. */
    suspend fun read(context: Context, file: Beside): ByteArray? = withContext(Dispatchers.IO) { readBytes(context, Uri.parse(file.uri)) }

    /** The bytes at [uri], or null when it cannot be opened or is past [LyricsFile.MAX_BYTES]. */
    fun readBytes(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 14)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > LyricsFile.MAX_BYTES) return@use null
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun findCover(context: Context, path: String, folder: Folder): String? {
        val images = folder.files.filter { FolderCover.isImage(it.name) }
        if (images.isEmpty()) return null
        val pick = FolderCover.pick(images.map { it.name }, folder.name) { albumsIn(context, path.substringBeforeLast('/')) }
        return images.firstOrNull { it.name == pick }?.uri
    }

    // ---- The song's place on disk ------------------------------------------------------------------------------------

    internal fun songOfArtwork(artwork: String): String? =
        artwork.removeSuffix("/albumart").takeIf { it != artwork && it.startsWith("content://media/") }

    /** The absolute path of a file of the device, as MediaStore names it. */
    private fun pathOf(context: Context, uri: String): String? {
        paths[uri]?.let { return it }
        val path = when {
            uri.startsWith("file://") -> Uri.parse(uri).path
            uri.startsWith("content://media/") ->
                context.contentResolver.query(Uri.parse(uri), arrayOf(MediaStore.Audio.Media.DATA), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            else -> null
        } ?: return null
        paths[uri] = path
        return path
    }

    private fun albumsIn(context: Context, folder: String): Set<String> {
        val out = HashSet<String>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DATA),
            "${MediaStore.Audio.Media.DATA} LIKE ? ESCAPE '\\'", arrayOf(likePrefix(folder)), null,
        )?.use { c ->
            // Its own songs, not those of the folders in it.
            while (c.moveToNext()) if (c.getString(1)?.substringBeforeLast('/') == folder) out += c.getString(0).orEmpty()
        }
        return out
    }

    internal fun likePrefix(folder: String): String =
        folder.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "/%"

    // ---- Reading the folder ------------------------------------------------------------------------------------------

    private fun folderOf(context: Context, songPath: String): Folder? {
        val dir = songPath.substringBeforeLast('/', "").ifEmpty { return null }
        val now = System.currentTimeMillis()
        folders[dir]?.let { if (now - it.readAt < FRESH_MS) return it }
        val files = grants(context).firstNotNullOfOrNull { tree -> list(context, tree, dir) }
            ?: File(dir).listFiles()?.filter { it.isFile }?.map { Beside(it.name, Uri.fromFile(it).toString()) }.orEmpty()
        return Folder(dir.substringAfterLast('/'), files.sortedBy { it.name }, now).also { folders[dir] = it }
    }

    /** The folders the listener picked and the app may still read. */
    private fun grants(context: Context): List<Uri> {
        val held = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.mapTo(HashSet()) { it.uri }
        val chosen = LocalMusicSettings.rules.value.folders.included.mapNotNull { it.uri?.let(Uri::parse) }
        return (chosen + listOfNotNull(LibraryFolder.treeUri(context))).filter { it in held }
    }

    /** The files of [dir] through [tree]'s grant; null when the folder is not under it, or cannot be read. */
    private fun list(context: Context, tree: Uri, dir: String): List<Beside>? = runCatching {
        val id = documentIdIn(DocumentsContract.getTreeDocumentId(tree), dir) ?: return null
        context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ), null, null, null,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = c.getString(1) ?: continue
                    if (!FolderCover.isImage(name) && !FolderLyrics.isLyrics(name)) continue
                    add(Beside(name, DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)).toString()))
                }
            }
        }
    }.getOrNull()

    /**
     * The document id of the folder at [dir], under the picked folder [treeId] (`primary:Music`, `1A2B-3C4D:`, or `raw:` and a
     * path); null when it is not in it.
     */
    internal fun documentIdIn(treeId: String, dir: String): String? {
        val root = LocalMediaRepository.pathOfTree(treeId) ?: return null
        val inside = when {
            dir.equals(root, ignoreCase = true) -> ""
            dir.startsWith("$root/", ignoreCase = true) -> dir.substring(root.length + 1)
            else -> return null
        }
        if (inside.isEmpty()) return treeId
        return if (treeId.endsWith(":") || treeId.endsWith("/")) treeId + inside else "$treeId/$inside"
    }

    /** How long a folder's listing stands: a cover or a lyrics file added meanwhile is seen after it. */
    private const val FRESH_MS = 120_000L
}
