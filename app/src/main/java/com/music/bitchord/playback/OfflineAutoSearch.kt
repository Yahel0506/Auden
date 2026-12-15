package com.music.bitchord.playback

import java.text.Normalizer
import java.util.Locale

private val offlineMatchSeparators = Regex("[^\\p{L}\\p{N}]+")
private val offlineCombiningMarks = Regex("\\p{M}+")

internal fun offlineQueryMatches(query: String, title: String, artist: String): Boolean {
    val words = query.foldOfflineSearch().split(offlineMatchSeparators).filter(String::isNotEmpty)
    val needles = words.filter { it.length > 2 }.ifEmpty { words }
    if (needles.isEmpty()) return false

    val haystack = "${title.foldOfflineSearch()} ${artist.foldOfflineSearch()}"
    val haystackWords = haystack.split(offlineMatchSeparators).filter(String::isNotEmpty)
    return needles.all { needle ->
        if (needle.containsNoSpaceScript()) needle in haystack else haystackWords.any { it.startsWith(needle) }
    }
}

internal fun offlineMatchScore(query: String, title: String, artist: String): Int {
    val words = query.foldOfflineSearch().split(offlineMatchSeparators).filter(String::isNotEmpty)
    val needles = words.filter { it.length > 2 }.ifEmpty { words }
    val titleFolded = title.foldOfflineSearch()
    val artistFolded = artist.foldOfflineSearch()
    val titleWords = titleFolded.split(offlineMatchSeparators).filter(String::isNotEmpty)
    val artistWords = artistFolded.split(offlineMatchSeparators).filter(String::isNotEmpty)
    val hits = needles.sumOf { needle ->
        when {
            needle.containsNoSpaceScript() && needle in titleFolded -> 4
            titleWords.any { it == needle } -> 4
            titleWords.any { it.startsWith(needle) } -> 3
            needle in artistFolded -> 2
            artistWords.any { it.startsWith(needle) } -> 1
            else -> 0
        }
    }
    return hits + if (titleFolded == query.foldOfflineSearch()) 8 else 0
}

private fun String.foldOfflineSearch(): String = Normalizer.normalize(this, Normalizer.Form.NFD)
    .replace(offlineCombiningMarks, "")
    .lowercase(Locale.ROOT)

private fun String.containsNoSpaceScript(): Boolean = any { character ->
    when (character.code) {
        in 0x0E00..0x0E7F, // Thai
        in 0x0E80..0x0EFF, // Lao
        in 0x1780..0x17FF, // Khmer
        in 0x1000..0x109F, // Myanmar
        in 0x3040..0x30FF, // Hiragana and Katakana
        in 0x3400..0x9FFF, // Han
        -> true
        else -> false
    }
}
