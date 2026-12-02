package dev.auden.library.links

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * The (streamed song, file) pairs the listener has said are *not* the same recording.
 *
 * The link between a file and a streamed song is derived (by id, by tag and by search), so undoing a wrong one
 * means remembering that the pair is vetoed: every producer of links — the metadata matcher, the identifier and
 * the indexer — asks [contains] before it relates the two again. Persisted as one line per pair in [file].
 */
class UnlinkedPairs(private val file: File?) {
    private val pairs: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().also { set ->
        runCatching { file?.takeIf { it.exists() }?.readLines().orEmpty() }.getOrDefault(emptyList())
            .filter { it.isNotBlank() }.forEach(set::add)
    }

    fun contains(videoId: String?, uri: String?): Boolean =
        !videoId.isNullOrBlank() && !uri.isNullOrBlank() && key(videoId, uri) in pairs

    /** True when the pair was not vetoed already. */
    fun add(videoId: String, uri: String): Boolean = pairs.add(key(videoId, uri)).also { if (it) save() }

    fun remove(videoId: String, uri: String): Boolean = pairs.remove(key(videoId, uri)).also { if (it) save() }

    val size: Int get() = pairs.size

    /** Every vetoed pair as (videoId, uri). */
    fun all(): List<Pair<String, String>> = pairs.map { line ->
        val (id, uri) = line.split('\t', limit = 2)
        URLDecoder.decode(id, "UTF-8") to URLDecoder.decode(uri, "UTF-8")
    }

    @Synchronized private fun save() {
        val target = file ?: return
        runCatching {
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(pairs.sorted().joinToString("\n"))
            if (!tmp.renameTo(target)) { target.writeText(tmp.readText()); tmp.delete() }
        }
    }

    private fun key(videoId: String, uri: String) =
        URLEncoder.encode(videoId, "UTF-8") + "\t" + URLEncoder.encode(uri, "UTF-8")
}
