package com.music.bitchord.data.search

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult

/**
 * Puts the rows of a search in one list ordered by relevance, instead of one block per kind of result.
 *
 * What a row is about decides where it goes, not the shelf it came on: the thing called what was typed, then everything
 * credited to that name (their songs, albums, playlists), then rows whose title starts with it or holds its words, and
 * last what has nothing to do with it (YouTube Music pads a page with other people's playlists and profiles). Inside a
 * tier the kinds are spread rather than kept in blocks: each row goes by how far down its own kind it is, so a kind with
 * few rows still shows up early. The kinds are only brought together again by choosing one of the filters.
 */
object SearchMix {

    /** A page of the mixed search: its first row (the promoted result) stays first, the rest are ordered as above. */
    fun mixPage(query: String, rows: List<SearchResult>): List<SearchResult> {
        if (rows.size <= 2) return rows
        val groups = LinkedHashMap<String, MutableList<SearchResult>>()
        rows.drop(1).forEach { groups.getOrPut(kindOf(it)) { mutableListOf() } += it }
        return interleave(query, pinned = rows.take(1), groups = groups.values.toList())
    }

    /**
     * [pinned] first, then every row of [groups] (each already in its own order of relevance), by tier and then by its
     * place in its group.
     */
    fun interleave(query: String, pinned: List<SearchResult>, groups: List<List<SearchResult>>): List<SearchResult> {
        val phrase = words(query)
        val tokens = phrase.split(' ').filter { it.isNotEmpty() }
        class Placed(val row: SearchResult, val score: Double, val group: Int, val at: Int)
        val placed = ArrayList<Placed>()
        groups.forEachIndexed { g, rows ->
            rows.forEachIndexed { k, row ->
                val base = (k + 0.5) / rows.size
                placed += Placed(row, tierOf(phrase, tokens, row) * 10.0 + base, g, k)
            }
        }
        return pinned + placed.sortedWith(compareBy<Placed>({ it.score }, { it.group }, { it.at })).map { it.row }
    }

    /**
     * 0 is the row that is what was typed; 1 is what is credited to it; 2 starts with it; 3 holds its words; 4 is unrelated
     * (and, there, a playlist goes after a song and someone's profile after both).
     */
    private fun tierOf(phrase: String, tokens: List<String>, row: SearchResult): Int {
        if (phrase.isEmpty()) return 4
        val title = words(
            when (row) {
                is SearchResult.TopTrack -> row.song.title
                is SearchResult.Track -> row.song.title
                is SearchResult.Browse -> row.item.title
            },
        )
        val credit = words(
            when (row) {
                is SearchResult.TopTrack -> row.song.artist
                is SearchResult.Track -> row.song.artist
                is SearchResult.Browse -> row.item.subtitle
            },
        )
        val album = when (row) {
            is SearchResult.TopTrack -> words(row.song.albumName.orEmpty())
            is SearchResult.Track -> words(row.song.albumName.orEmpty())
            is SearchResult.Browse -> ""
        }
        return when {
            title == phrase -> 0
            // The name as a whole word run in the credit: "nsqk", or "nsqk, Other", or "Album • nsqk • 2024".
            " $phrase " in " $credit " -> 1
            title.startsWith(phrase) -> 2
            tokens.isNotEmpty() && tokens.all { " $it " in " $title $credit $album " } -> 3
            tokens.isNotEmpty() && tokens.all { it in title || it in credit } -> 3
            else -> 4 + unrelatedPenalty(row)
        }
    }

    /** Among rows with nothing to do with the query: songs, albums and artists first, then playlists, then anything else. */
    private fun unrelatedPenalty(row: SearchResult): Int = when (row) {
        is SearchResult.TopTrack, is SearchResult.Track -> 0
        is SearchResult.Browse -> when (row.item.type) {
            BrowseType.ARTIST, BrowseType.ALBUM -> 0
            BrowseType.PLAYLIST -> 1
            else -> 2
        }
    }

    private fun kindOf(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack, is SearchResult.Track -> "song"
        is SearchResult.Browse -> when (row.item.type) {
            BrowseType.ARTIST -> "artist"
            BrowseType.ALBUM -> "album"
            BrowseType.PLAYLIST -> "playlist"
            else -> "other"
        }
    }

    /** Lower case, every run of anything but letters and digits made one space. */
    private fun words(text: String): String {
        val out = StringBuilder(text.length)
        var gap = true
        for (c in text.lowercase()) {
            if (c.isLetterOrDigit()) { out.append(c); gap = false } else if (!gap) { out.append(' '); gap = true }
        }
        return out.toString().trim()
    }
}
