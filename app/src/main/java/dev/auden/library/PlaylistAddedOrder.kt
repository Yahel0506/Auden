package dev.auden.library

import com.music.bitchord.data.model.Song

/**
 * A playlist's songs in the order they went in, oldest first: what its "Date added" sort shows (and, reversed, its
 * newest first).
 *
 * The recorded date decides wherever two songs have different ones. Songs that share one — all those added together,
 * and all those from before dates were recorded, which read 0 — are told apart by their place, since a playlist is
 * appended to. That is backwards for songs that came in from a list running newest first, as Downloads does: 1,349
 * songs added from it at once put the newest download on top of "oldest first" (issue #34). So a group whose own
 * file dates run newest first down the list, clearly more than chance would have it, is ordered by those dates.
 */
internal object PlaylistAddedOrder {

    /**
     * [addedAt]: when the song at a place went in, 0 when unknown. [ownDate]: when its file was downloaded or put on
     * the device, null when it has none; only compared with other own dates.
     */
    fun oldestFirst(songs: List<Song>, addedAt: (Int, Song) -> Long, ownDate: (Song) -> Long?): List<Song> =
        songs.withIndex()
            .groupBy { (position, song) -> addedAt(position, song) }
            .toSortedMap()
            .values
            .flatMap { group -> orderTogether(group.map { it.value }, ownDate) }

    /** [songs], in playlist order, that nothing but their place and their own dates tells apart. */
    private fun orderTogether(songs: List<Song>, ownDate: (Song) -> Long?): List<Song> {
        if (songs.size < 2) return songs
        val dates = songs.map(ownDate)
        if (!runsNewestFirst(dates.filterNotNull())) return songs
        // A song with no date of its own stays beside the one above it (at the head, the first that has one).
        var last = dates.first { it != null }!!
        val filled = dates.map { date -> (date ?: last).also { last = it } }
        // Same date: still a newest-first list, so the lower one is the older.
        return songs.indices
            .sortedWith(compareBy<Int> { filled[it] }.thenByDescending { it })
            .map { songs[it] }
    }

    /**
     * Whether [dates] fall down the list beyond what chance gives: the falls outnumber the rises by at least two
     * standard deviations of a random order, so at the least four falls and no rise.
     */
    internal fun runsNewestFirst(dates: List<Long>): Boolean {
        val steps = dates.zipWithNext { a, b -> b.compareTo(a) }
        val falls = steps.count { it < 0 }.toLong()
        val rises = steps.count { it > 0 }.toLong()
        val lead = falls - rises
        return lead > 0 && lead * lead >= 4 * (falls + rises)
    }
}
