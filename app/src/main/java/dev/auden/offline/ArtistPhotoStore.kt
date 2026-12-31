package dev.auden.offline

import android.content.Context
import android.util.Log
import com.music.bitchord.data.ArtistSplitter
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.stats.ArtistFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The photo of every artist of every song that can be played with no connection, kept on the phone so it can be seen with
 * none: downloaded songs, the music in the device's folders, and the songs whole in the cache.
 *
 * While there is a connection, [sync] finds each such artist's photo (the same lookup the Replay uses, see [ArtistFacts])
 * and saves the picture itself as a file in the app's own storage. Anywhere an artist is drawn from this device, their photo
 * is then [uriFor]: a file, which shows whether or not the network is there. An artist with no photo to be found is not
 * asked about again for a few days.
 */
object ArtistPhotoStore {
    private const val TAG = "ArtistPhotoStore"
    private const val DIR = "artist_photos"
    private const val INDEX = "artist_photos.json"
    private const val PHOTO_PX = 544
    private const val MIN_BYTES = 2_000
    private const val SPACING_MS = 600L
    private const val PER_RUN = 80
    private const val RETRY_MISS_MS = 3L * 24 * 3600 * 1000
    private const val MIN_INTERVAL_MS = 30L * 60 * 1000

    @Serializable
    private class Index(val photos: Map<String, String> = emptyMap(), val missed: Map<String, Long> = emptyMap())

    private val json = Json { ignoreUnknownKeys = true }
    private val photos = ConcurrentHashMap<String, String>()
    private val missed = ConcurrentHashMap<String, Long>()
    private val running = Mutex()
    private lateinit var dir: File

    @Volatile private var lastRunAt = 0L

    /** Reads what was kept before; call once at start. */
    fun init(context: Context) {
        if (this::dir.isInitialized) return
        dir = File(context.filesDir, DIR).also { it.mkdirs() }
        runCatching {
            val file = File(context.filesDir, INDEX)
            if (file.exists()) {
                val index = json.decodeFromString<Index>(file.readText())
                // Only what is still on disk.
                index.photos.forEach { (key, name) -> if (File(dir, name).exists()) photos[key] = name }
                missed.putAll(index.missed)
            }
        }
    }

    /** The kept photo of [artist] as a file URI to draw, or null when there is none. */
    fun uriFor(artist: String): String? {
        if (!this::dir.isInitialized) return null
        val name = photos[key(artist)] ?: return null
        val file = File(dir, name)
        return if (file.exists()) android.net.Uri.fromFile(file).toString() else null
    }

    /** Looks for the photos still missing, unless that was done less than half an hour ago. */
    suspend fun syncIfDue(context: Context) {
        if (System.currentTimeMillis() - lastRunAt < MIN_INTERVAL_MS) return
        sync(context)
    }

    /**
     * Keeps the photo of every artist of the songs available offline that has none yet. A bounded number a run, one at a
     * time and spaced out; the next run takes up where this left off. Nothing is asked with no connection.
     */
    suspend fun sync(context: Context) {
        if (!this::dir.isInitialized || !dev.auden.profile.Profiles.artworkOnline) return
        if (!running.tryLock()) return
        try {
            lastRunAt = System.currentTimeMillis()
            val now = System.currentTimeMillis()
            val wanted = LinkedHashMap<String, String>()
            for (song in OfflineSearch.songs(context)) {
                for (name in ArtistSplitter.split(song.artist).ifEmpty { listOf(song.artist) }) {
                    val key = key(name)
                    if (key.isBlank() || key.startsWith("<unknown") || key == "unknown artist") continue
                    if (photos.containsKey(key) || (missed[key] ?: 0L) + RETRY_MISS_MS > now) continue
                    wanted.putIfAbsent(key, name.trim())
                }
            }
            var done = 0
            for ((key, name) in wanted) {
                if (done >= PER_RUN || !dev.auden.profile.Profiles.artworkOnline) break
                done++
                val url = runCatching { ArtistFacts.lookupImage(name) }.getOrNull()
                if (url == null) {
                    // Looked for and not found: left alone for a few days, not asked again on every start.
                    missed[key] = System.currentTimeMillis()
                } else if (save(key, url)) {
                    missed.remove(key)
                }
                delay(SPACING_MS)
            }
            if (done > 0) persist(context)
        } finally {
            running.unlock()
        }
    }

    private suspend fun save(key: String, url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url.artworkAt(PHOTO_PX) ?: url).build()
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val type = response.header("Content-Type").orEmpty()
                if (!type.startsWith("image/")) return@use false
                val bytes = response.body?.bytes() ?: return@use false
                if (bytes.size < MIN_BYTES) return@use false
                val name = hash(key) + ".img"
                val temporary = File(dir, "$name.tmp")
                temporary.writeBytes(bytes)
                if (!temporary.renameTo(File(dir, name))) {
                    temporary.delete()
                    return@use false
                }
                photos[key] = name
                true
            }
        }.onFailure { Log.d(TAG, "not kept for $key: ${it.message}") }.getOrDefault(false)
    }

    private suspend fun persist(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            File(context.filesDir, INDEX).writeText(json.encodeToString(Index(HashMap(photos), HashMap(missed))))
        }
    }

    private fun key(artist: String): String = artist.trim().lowercase(Locale.ROOT)

    private fun hash(key: String): String =
        MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
}
