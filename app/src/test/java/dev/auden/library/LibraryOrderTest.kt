package dev.auden.library

import com.music.bitchord.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryOrderTest {
    private fun item(id: String, at: Long, thumb: String? = null) =
        ShelfItem(title = id, subtitle = "", thumbnailUrl = thumb, videoId = null, browseId = id, addedAt = at)

    @Test
    fun sectionsRunNewestToOldestWithUndatedLast() {
        val sorted = LibraryOrder.newestFirst(listOf(item("old", 10), item("download", 0), item("new", 30), item("mid", 20)))
        assertEquals(listOf("new", "mid", "old", "download"), sorted.map { it.browseId })
    }

    @Test
    fun systemListsStayOnTop() {
        val sorted = LibraryOrder.newestFirst(listOf(item("a", 99), item("favorites", LibraryOrder.ALWAYS_FIRST), item("b", 100)))
        assertEquals(listOf("favorites", "b", "a"), sorted.map { it.browseId })
    }

    @Test
    fun equalDatesAndUndatedKeepTheirOrder() {
        val sorted = LibraryOrder.newestFirst(listOf(item("x", 0), item("y", 0), item("z", 0)))
        assertEquals(listOf("x", "y", "z"), sorted.map { it.browseId })
    }

    @Test
    fun recentsMixPlayedAndSavedByTheLaterDate() {
        val played = listOf(item("playedNew", 50), item("playedOld", 10), item("legacy", 0))
        val saved = listOf(item("savedMid", 30), item("savedNewest", 60))
        val recents = LibraryOrder.recents(played, saved, limit = 10)
        assertEquals(listOf("savedNewest", "playedNew", "savedMid", "playedOld", "legacy"), recents.map { it.browseId })
    }

    @Test
    fun aListBothPlayedAndSavedShowsOnceUnderTheLaterDate() {
        val played = listOf(item("p", 70, thumb = "playedCover"))
        val saved = listOf(item("p", 20), item("q", 40))
        val recents = LibraryOrder.recents(played, saved, limit = 10)
        assertEquals(listOf("p", "q"), recents.map { it.browseId })
        assertEquals(70, recents.first().addedAt)
        assertEquals("playedCover", recents.first().thumbnailUrl)
    }

    @Test
    fun savedLaterThanPlayedWinsAndKeepsAnyCover() {
        val played = listOf(item("p", 10, thumb = "c"))
        val saved = listOf(item("p", 90))
        val only = LibraryOrder.recents(played, saved, limit = 10).single()
        assertEquals(90, only.addedAt)
        assertEquals("c", only.thumbnailUrl)
    }

    @Test
    fun recentsAreCappedAtTheLimit() {
        val saved = (1..20).map { item("s$it", it.toLong()) }
        assertEquals(12, LibraryOrder.recents(emptyList(), saved, limit = 12).size)
        assertEquals("s20", LibraryOrder.recents(emptyList(), saved, limit = 12).first().browseId)
    }

    @Test
    fun recentlyAddedIsOnlyWhatWasSavedNewestFirst() {
        val saved = listOf(item("old", 10), item("undated", 0), item("new", 30), item("favorites", LibraryOrder.ALWAYS_FIRST))
        assertEquals(listOf("new", "old"), LibraryOrder.recentlyAdded(saved, limit = 12).map { it.browseId })
        assertEquals(listOf("new"), LibraryOrder.recentlyAdded(saved, limit = 1).map { it.browseId })
    }

    @Test
    fun recentlyPlayedKeepsThePlayersOrder() {
        val played = listOf(item("b", 30), item("a", 0), item("b", 10))
        assertEquals(listOf("b", "a"), LibraryOrder.recentlyPlayed(played, limit = 12).map { it.browseId })
    }

    @Test
    fun myPlaylistsRunByLastPlayThenNewest() {
        val playlists = listOf(item("never-old", 1), item("played-long-ago", 50), item("never-new", 40), item("played-now", 2))
        val played = listOf(item("played-now", 1_000), item("album", 900), item("played-long-ago", 100))
        assertEquals(
            listOf("played-now", "played-long-ago", "never-new", "never-old"),
            LibraryOrder.playlistsByPlay(playlists, played).map { it.browseId },
        )
    }
}
