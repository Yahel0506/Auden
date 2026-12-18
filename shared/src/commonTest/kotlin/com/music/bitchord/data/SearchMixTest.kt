package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.search.SearchMix
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SearchMixTest {
    private fun track(title: String) = SearchResult.Track(Song(videoId = "v-$title", title = title, artist = "A", thumbnailUrl = null))
    private fun browse(title: String, type: BrowseType) =
        SearchResult.Browse(BrowseItem(browseId = "b-$title", title = title, subtitle = "", thumbnailUrl = null, type = type))

    private fun titleOf(row: SearchResult) = when (row) {
        is SearchResult.Track -> row.song.title
        is SearchResult.TopTrack -> row.song.title
        is SearchResult.Browse -> row.item.title
    }

    @Test
    fun kindsAreSpreadOverTheListNotKeptInBlocks() {
        val rows = listOf(browse("top", BrowseType.ARTIST)) +
            (1..6).map { track("song $it") } +
            (1..3).map { browse("album $it", BrowseType.ALBUM) } +
            (1..2).map { browse("artist $it", BrowseType.ARTIST) }
        val mixed = SearchMix.mixPage("zzz", rows)
        assertEquals(rows.size, mixed.size)
        assertEquals("top", titleOf(mixed.first()))
        // An album and an artist come before the third song: nothing like all the songs first.
        val kinds = mixed.drop(1).map { it::class.simpleName + (it as? SearchResult.Browse)?.item?.type }
        assertTrue(kinds.take(5).distinct().size >= 3, kinds.toString())
    }

    private fun trackBy(title: String, artist: String) =
        SearchResult.Track(Song(videoId = "v-$title-$artist", title = title, artist = artist, thumbnailUrl = null))

    private fun browseBy(title: String, subtitle: String, type: BrowseType) =
        SearchResult.Browse(BrowseItem(browseId = "b-$title-$subtitle", title = title, subtitle = subtitle, thumbnailUrl = null, type = type))

    @Test
    fun whatIsCreditedToTheNameComesBeforeWhatHasNothingToDoWithIt() {
        val rows = listOf(
            browseBy("nsqk", "Artist", BrowseType.ARTIST),
            browseBy("some user", "Profile", BrowseType.OTHER),
            trackBy("unrelated song", "someone else"),
            browseBy("a playlist", "Playlist • somebody • 40 songs", BrowseType.PLAYLIST),
            trackBy("first", "nsqk"),
            trackBy("second", "nsqk, friend"),
            browseBy("his album", "Album • nsqk • 2024", BrowseType.ALBUM),
        )
        val mixed = SearchMix.mixPage("nsqk", rows)
        assertEquals("nsqk", titleOf(mixed.first()))
        // His songs and his album are next, mixed; the song, the playlist and the profile that are not his are last.
        assertEquals(setOf("first", "second", "his album"), mixed.subList(1, 4).map(::titleOf).toSet())
        assertEquals(listOf("unrelated song", "a playlist", "some user"), mixed.drop(4).map(::titleOf))
    }

    @Test
    fun theRowCalledWhatWasTypedGoesFirstAmongTheRest() {
        val rows = listOf(track("promoted"), track("other"), browse("Dua Lipa", BrowseType.ARTIST), browse("x", BrowseType.ARTIST))
        assertEquals("Dua Lipa", titleOf(SearchMix.mixPage("dua lipa", rows)[1]))
    }

    @Test
    fun aShortListIsLeftAlone() {
        val rows = listOf(track("a"), browse("b", BrowseType.ALBUM))
        assertEquals(rows, SearchMix.mixPage("q", rows))
        assertNotEquals(emptyList(), SearchMix.mixPage("q", rows))
    }
}
