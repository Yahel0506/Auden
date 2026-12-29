package com.music.bitchord.data

import android.content.Context
import android.util.Log
import coil3.request.ImageResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.MetadataRepair
import com.music.bitchord.playback.AudioCache
import dev.auden.offline.OfflineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The covers of the music that plays with no connection, taken from where that music keeps them.
 *
 * Two ways of getting a cover, kept apart:
 *
 *  1. **Of the song itself.** A song downloaded by the app, or kept whole in its cache, is on the phone, and its cover is
 *     in its own file: it is read from there (see [MetadataRepair.coverOf]) and kept as a picture of its own under
 *     `local_covers`. A song with none gets one from the web once there is a connection — a download has it written into
 *     its tags — and is never looked up again. Files from the device are never looked up: they have what their tags say.
 *  2. **Of anything else** — the lists, the search, the home feed — goes through the image cache and, failing that, the
 *     web, as every cover always did.
 *
 * Whatever the first way finds is what the whole app shows for that song, whatever address its cover was asked for by:
 * the registry maps the song's id and every address its cover is known by to the picture, and [Swap] swaps the
 * address for it before Coil looks anywhere else. So a list, a mosaic, the player and a widget all draw the same file,
 * and none of them waits on a connection that is not there.
 */
object LocalCovers {
    private const val TAG = "LocalCovers"

    private enum class Kind { DOWNLOADED, CACHED }

    private class Entry(val file: String, val kind: Kind)

    private lateinit var dir: File
    private lateinit var app: Context

    private val byId = ConcurrentHashMap<String, Entry>()
    private val byKey = ConcurrentHashMap<String, String>()

    /** A song with nothing to find, and when that was looked for: asked again only with a connection that was not there. */
    private val noCover = ConcurrentHashMap<String, Boolean>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val work = Mutex()

    private val _version = MutableStateFlow(0)

    /** Bumped each time the registry changes, so a row that asked for a cover asks again. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun install(context: Context) {
        app = context.applicationContext
        dir = File(app.filesDir, "local_covers").also { it.mkdirs() }
        load()
        // On the first pass after launch and every time the connection comes back: what was waiting for one is looked for.
        scope.launch {
            delay(8_000)
            runCatching { OfflineMode.disconnected.collect { gone -> if (!gone) backfill() } }
        }
        scope.launch {
            delay(12_000)
            backfill()
        }
    }

    // ---- Lookup ----------------------------------------------------------------------------------------------------

    /** The picture that is this song's cover, if it is music that plays without a connection and its cover has been found. */
    fun forSong(song: Song?): String? {
        if (song == null || !::dir.isInitialized) return null
        return byId[song.videoId]?.file?.takeIf(::exists)
            ?: song.thumbnailUrl?.let(::keyOf)?.let { byKey[it] }?.takeIf(::exists)
            ?: dev.auden.library.folder.SongFolder.knownCover(song.thumbnailUrl)
    }

    /** Tells the rows showing covers to ask again: the library has kept some more. */
    fun bump() {
        _version.value++
    }

    /** The picture standing for a cover address, if that address is one of a song kept on the phone. */
    fun forUrl(url: String): String? {
        if (!::dir.isInitialized || byKey.isEmpty()) return null
        return keyOf(url)?.let { byKey[it] }?.takeIf(::exists)
    }

    private fun exists(uri: String): Boolean = runCatching { File(java.net.URI(uri)).isFile }.getOrDefault(false)

    // ---- Finding ---------------------------------------------------------------------------------------------------

    /** Looks for the cover of every song that is ready for no connection and has none registered yet. */
    private suspend fun backfill() = work.withLock {
        if (!::dir.isInitialized) return@withLock
        val online = !OfflineMode.disconnected.value
        val ready = HashSet<String>()

        // Downloaded by the app: the cover is in the file.
        val saved = Downloads.savedMetadata.value
        for ((id, meta) in saved) {
            ready += id
            if (byId[id]?.takeIf { exists(it.file) } != null) continue
            if (!online && noCover[id] == true) continue
            val song = Song(videoId = id, title = meta.title, artist = meta.artist, thumbnailUrl = meta.thumbnailUrl, albumName = meta.albumName)
            val bytes = runCatching { MetadataRepair.coverOf(app, song, allowWeb = online) }.getOrNull()
            if (bytes != null) {
                keep(song, bytes, Kind.DOWNLOADED, extraUrls = listOfNotNull(meta.thumbnailUrl))
                noCover.remove(id)
            } else {
                noCover[id] = true
            }
            delay(40)
        }

        // Kept whole in the cache: no file to read it from, so it is fetched once and kept.
        if (online) {
            val cached = runCatching { AudioCache.cachedSongs() }.getOrDefault(emptyList()).filter { it.complete }
            for (c in cached) {
                val song = c.song
                ready += song.videoId
                if (byId[song.videoId]?.takeIf { exists(it.file) } != null) continue
                val url = song.thumbnailUrl?.takeIf { it.startsWith("http") } ?: continue
                val bytes = runCatching { com.music.bitchord.download.MediaTagger.coverFromUrl(url, song.videoId)?.bytes }.getOrNull()
                if (bytes != null) keep(song, bytes, Kind.CACHED, extraUrls = listOf(url))
                delay(40)
            }
        }

        // What is no longer on the phone is no longer music that plays without a connection.
        var changed = false
        for ((id, entry) in byId) {
            val stillThere = id in ready || (entry.kind == Kind.CACHED && !online)
            if (!stillThere) {
                byId.remove(id)
                byKey.values.removeAll { it == entry.file }
                runCatching { File(java.net.URI(entry.file)).delete() }
                changed = true
            }
        }
        if (changed) save()
    }

    private fun keep(song: Song, bytes: ByteArray, kind: Kind, extraUrls: List<String>) {
        runCatching {
            val file = File(dir, "${song.videoId.hashCode().toUInt()}-${bytes.size}.img")
            if (!file.exists()) file.writeBytes(bytes)
            val uri = file.toURI().toString()
            byId[song.videoId] = Entry(uri, kind)
            (extraUrls + listOfNotNull(song.thumbnailUrl) + listOfNotNull(youtubeKeyOf(song.videoId))).forEach { u ->
                keyOf(u)?.let { byKey[it] = uri }
            }
            youtubeKeyOf(song.videoId)?.let { byKey[it] = uri }
            save()
            _version.value++
        }.onFailure { Log.w(TAG, "could not keep the cover of ${song.videoId}: ${it.message}") }
    }

    // ---- Keys ------------------------------------------------------------------------------------------------------

    private val YT_THUMB = Regex("""i\.ytimg\.com/vi(?:_webp)?/([A-Za-z0-9_-]{11})/""")
    private val YT_ID = Regex("^[A-Za-z0-9_-]{11}$")

    private fun youtubeKeyOf(videoId: String): String? = if (YT_ID.matches(videoId)) "yt:$videoId" else null

    /**
     * What names a cover whatever size or rendition it is asked for at: the video of a YouTube thumbnail, the address of a
     * Google-hosted picture before its size suffix, any other address without its query.
     */
    internal fun keyOf(url: String): String? {
        if (!url.startsWith("http", ignoreCase = true)) return null
        YT_THUMB.find(url)?.let { return "yt:${it.groupValues[1]}" }
        val withoutQuery = url.substringBefore('?')
        if (withoutQuery.contains("googleusercontent.com") || withoutQuery.contains("ggpht.com")) {
            return "g:" + withoutQuery.substringBefore('=')
        }
        return withoutQuery
    }

    // ---- Persistence -----------------------------------------------------------------------------------------------

    private fun index() = File(dir, "index.tsv")

    @Synchronized
    private fun save() {
        runCatching {
            val lines = buildList {
                byId.forEach { (id, e) -> add("I\t$id\t${e.kind.name}\t${e.file}") }
                byKey.forEach { (k, f) -> add("K\t$k\t$f") }
            }
            val tmp = File(dir, "index.tsv.tmp")
            tmp.writeText(lines.joinToString("\n"))
            tmp.renameTo(index())
        }
    }

    private fun load() {
        runCatching {
            index().takeIf { it.isFile }?.forEachLine { line ->
                val p = line.split('\t')
                when {
                    p.size == 4 && p[0] == "I" -> byId[p[1]] = Entry(p[3], runCatching { Kind.valueOf(p[2]) }.getOrDefault(Kind.DOWNLOADED))
                    p.size == 3 && p[0] == "K" -> byKey[p[1]] = p[2]
                }
            }
        }
        if (byId.isNotEmpty()) _version.value++
    }

    /** Called when a download is removed: its cover goes with it. */
    fun forget(videoId: String) {
        if (!::dir.isInitialized) return
        val entry = byId.remove(videoId) ?: return
        byKey.values.removeAll { it == entry.file }
        runCatching { File(java.net.URI(entry.file)).delete() }
        save()
        _version.value++
    }

    /** Called when a download has just been saved with the cover it was given: registered at once. */
    fun downloaded(song: Song, sidecar: String?) {
        if (!::dir.isInitialized || sidecar == null) return
        scope.launch {
            val bytes = runCatching { File(java.net.URI(sidecar)).takeIf { it.isFile }?.readBytes() }.getOrNull() ?: return@launch
            keep(song, bytes, Kind.DOWNLOADED, extraUrls = listOfNotNull(song.thumbnailUrl))
        }
    }

    // ---- Coil ------------------------------------------------------------------------------------------------------

    /** Put first in the image loader: a cover that is the picture of a song on the phone is read from that picture. */
    class Swap : coil3.intercept.Interceptor {
        override suspend fun intercept(chain: coil3.intercept.Interceptor.Chain): ImageResult {
            val url = chain.request.data as? String
            val web = url != null && url.startsWith("http", ignoreCase = true)
            // The cover of a song kept on the phone first, then the cover of a list of the library. A file of the device
            // shows the cover in its folder, where there is one, over the one in its tags.
            val local = when {
                url == null -> null
                web -> forUrl(url) ?: dev.auden.library.LibraryCoverStore.forUrl(url)
                else -> dev.auden.library.folder.SongFolder.coverFor(app, url)
            }
            return if (local == null) chain.proceed() else chain.withRequest(chain.request.newBuilder().data(local).build()).proceed()
        }
    }
}
