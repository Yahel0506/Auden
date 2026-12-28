package com.music.bitchord.data.canvas

import kotlin.math.min

/**
 * What saving a clip needs to know of an HLS playlist: which rendition to take out of a master, which files a rendition is
 * made of, and the same playlist naming the local copies. Text in, text out.
 */
internal object HlsClip {

    /** One rendition a master offers. */
    data class Variant(val uri: String, val shortSide: Int, val bandwidth: Long, val codecs: String)

    fun isPlaylist(text: String): Boolean = text.trimStart().startsWith("#EXTM3U")

    fun isEncrypted(text: String): Boolean =
        text.lineSequence().any { it.startsWith("#EXT-X-KEY:") && !it.contains("METHOD=NONE") }

    /** The renditions of a master playlist; empty for one that is already a single rendition. */
    fun variants(master: String): List<Variant> {
        val lines = master.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        return lines.mapIndexedNotNull { i, line ->
            if (!line.startsWith("#EXT-X-STREAM-INF:")) return@mapIndexedNotNull null
            val uri = lines.drop(i + 1).firstOrNull { !it.startsWith("#") } ?: return@mapIndexedNotNull null
            val sides = SIZE.find(line)?.let { min(it.groupValues[1].toInt(), it.groupValues[2].toInt()) } ?: 0
            Variant(
                uri = uri,
                shortSide = sides,
                bandwidth = BANDWIDTH.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L,
                codecs = CODECS.find(line)?.groupValues?.get(1).orEmpty(),
            )
        }
    }

    /**
     * The rendition worth keeping: the sharpest a phone's screen shows the difference of, without the bitrates meant for a
     * television. H.264 first, which every phone decodes; the lightest of all when nothing is within bounds.
     */
    fun choose(variants: List<Variant>): Variant? {
        val within = variants.filter { it.shortSide in 1..MAX_SHORT_SIDE && it.bandwidth <= MAX_BANDWIDTH }
        val plain = within.filter { it.codecs.isEmpty() || it.codecs.contains("avc1") }
        return (plain.ifEmpty { within }).maxWithOrNull(compareBy({ it.shortSide }, { it.bandwidth }))
            ?: variants.minByOrNull { it.bandwidth }
    }

    /** The files a rendition is made of, once each: a playlist of byte ranges names the same one for every piece. */
    fun files(playlist: String): List<String> = playlist.lineSequence().map(String::trim).flatMap { line ->
        when {
            line.isEmpty() -> emptyList()
            line.startsWith("#EXT-X-MAP:") -> listOfNotNull(URI.find(line)?.groupValues?.get(1))
            line.startsWith("#") -> emptyList()
            else -> listOf(line)
        }
    }.distinct().toList()

    /** [playlist] with each of its files named by its local copy in [names]. */
    fun localized(playlist: String, names: Map<String, String>): String = playlist.lineSequence().joinToString("\n") { raw ->
        val line = raw.trim()
        if (line.startsWith("#EXT-X-MAP:")) {
            URI.replace(line) { match -> "URI=\"" + (names[match.groupValues[1]] ?: match.groupValues[1]) + "\"" }
        } else {
            names[line] ?: line
        }
    }

    private const val MAX_SHORT_SIDE = 1080
    private const val MAX_BANDWIDTH = 6_000_000L
    private val SIZE = Regex("RESOLUTION=(\\d+)x(\\d+)")
    private val BANDWIDTH = Regex("(?:^|[:,])BANDWIDTH=(\\d+)")
    private val CODECS = Regex("CODECS=\"([^\"]*)\"")
    private val URI = Regex("URI=\"([^\"]+)\"")
}
