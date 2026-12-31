package dev.auden.library

import android.content.Context
import android.util.Log
import com.music.bitchord.data.LocalCovers
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.MediaTagger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * The covers of everything the library lists — playlists, saved albums, followed artists, and what the Recents row holds —
 * kept on the phone, in the app's own storage, for as long as the list they belong to is in the library.
 *
 * Until now these were only ever in the image cache, a pool that is cleaned out when it fills or when the listener clears
 * it, and that holds a cover only if it was fetched lately. So a list's cover showed with no connection only when the app had
 * been online a moment before. Here each cover is fetched once, with a connection, and kept as a picture of its own; the
 * image loader swaps the address of a cover it holds for that picture (see [LocalCovers.Swap]) before it looks anywhere
 * else, so no list waits on a network that is not there.
 *
 * A cover goes only when nothing in the library asks for it any more: the playlist deleted, the artist unfollowed, the
 * entry that only lived in Recents pushed out of it. Nothing is dropped before the library has been read.
 */
object LibraryCoverStore {
    private const val TAG = "LibraryCoverStore"
    private const val PARALLEL = 3

    private lateinit var dir: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The key of a cover address ([LocalCovers.keyOf]) → the name of the picture file that holds it. */
    private val files = ConcurrentHashMap<String, String>()

    /** The picture standing for the cover address [url], if the library has kept it and it is still there. */
    fun forUrl(url: String): String? {
        if (!::dir.isInitialized || files.isEmpty()) return null
        val key = LocalCovers.keyOf(url) ?: return null
        val file = files[key]?.let { File(dir, it) }?.takeIf { it.isFile } ?: return null
        return file.toURI().toString()
    }

    @OptIn(FlowPreview::class)
    fun install(context: Context) {
        val app = context.applicationContext
        dir = File(app.filesDir, "library_covers").also { it.mkdirs() }
        load()
        scope.launch {
            LocalPlaylists.awaitLoaded()
            val artists = FollowedArtists.items(app)
            combine(
                LocalPlaylists.playlists,
                artists,
                AppSettings.recentSources,
                dev.auden.profile.Profiles.flowOf { it.artworkOnline },
            ) { playlists, followed, recents, _ -> wanted(playlists, followed.mapNotNull { it.thumbnailUrl }, recents.mapNotNull { it.thumbnailUrl }) }
                .debounce(1_500)
                .collect { sync(app, it) }
        }
    }

    /** The cover addresses the library asks for: key → an address to fetch it from. */
    internal fun wanted(
        playlists: List<com.music.bitchord.data.spotify.LocalPlaylist>,
        artistCovers: List<String>,
        recentCovers: List<String>,
    ): Map<String, String> {
        val urls = buildList {
            playlists.forEach { p ->
                p.coverUrl?.let(::add)
                // What the playlist's mosaic is made of, and the first song's cover that stands in until it is built.
                addAll(PlaylistCovers.sourcesOf(p))
                p.songs.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }?.let(::add)
            }
            addAll(artistCovers)
            addAll(recentCovers)
        }
        val out = LinkedHashMap<String, String>()
        for (url in urls) {
            val key = LocalCovers.keyOf(url) ?: continue
            out.putIfAbsent(key, url)
        }
        return out
    }

    private suspend fun sync(context: Context, wanted: Map<String, String>) {
        // What nothing asks for any more goes; what is asked for and missing is fetched while there is a connection.
        val stale = files.keys.filterNot { it in wanted }
        if (stale.isNotEmpty()) {
            stale.forEach { key -> files.remove(key)?.let { name -> if (files.values.none { it == name }) File(dir, name).delete() } }
            save()
        }
        PlaylistCovers.prune(context, LocalPlaylists.playlists.value)
        if (!dev.auden.profile.Profiles.artworkOnline) return
        val missing = wanted.filter { (key, _) -> files[key]?.let { File(dir, it).isFile } != true }
        if (missing.isEmpty()) return
        val gate = Semaphore(PARALLEL)
        var kept = 0
        coroutineScope {
            missing.map { (key, url) ->
                async {
                    gate.withPermit {
                        val bytes = fetch(url)
                        if (bytes != null) {
                            val name = hash(key) + ".img"
                            val ok = runCatching { File(dir, name).writeBytes(bytes) }.isSuccess
                            if (ok) { files[key] = name; kept++ }
                        }
                    }
                }
            }.awaitAll()
        }
        if (kept > 0) {
            save()
            LocalCovers.bump()
            Log.i(TAG, "kept $kept library covers")
        }
    }

    private fun fetch(url: String): ByteArray? {
        val sized = url.artworkAt(HEADER_ART_PX)
        return (sized?.let { MediaTagger.coverFromUrl(it, "library") } ?: MediaTagger.coverFromUrl(url, "library"))?.bytes
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    private fun index() = File(dir, "index.tsv")

    @Synchronized
    private fun save() {
        runCatching {
            val tmp = File(dir, "index.tsv.tmp")
            tmp.writeText(files.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            tmp.renameTo(index())
        }
    }

    private fun load() {
        runCatching {
            index().takeIf { it.isFile }?.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 2) files[p[0]] = p[1]
            }
        }
    }
}
