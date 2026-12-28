package dev.auden.ytmusic

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import org.junit.Assert.assertEquals
import org.junit.Test

class YtMusicTest {
    private fun item(id: String, title: String = id) = ShelfItem(title, "", null, null, id)

    private fun page(vararg shelves: Pair<String, List<ShelfItem>>) =
        UiState.Success(LibraryPage(emptyList(), emptyList(), shelves.map { HomeShelf(it.first, it.second) }))

    @Test
    fun `a list copied from the account is not shown twice`() {
        val state = page("Playlists" to listOf(item("VLPLone"), item("VLPLtwo")), "Albums" to listOf(item("MPREb_a"), item("MPREb_b")))
        val shown = YtMusicLibrary.of(state, held = listOf("PLone", "MPREb_b", "spotify:playlist:x", null))
        assertEquals(listOf("VLPLtwo"), shown.playlists.map { it.browseId })
        assertEquals(listOf("MPREb_a"), shown.albums.map { it.browseId })
    }

    @Test
    fun `likes, feeds and channels are not playlists`() {
        val state = page("Playlists" to listOf(item("VLLM"), item("FEmusic_x"), item("UCabc"), item("VLPLmine")))
        assertEquals(listOf("VLPLmine"), YtMusicLibrary.of(state, emptyList()).playlists.map { it.browseId })
    }

    @Test
    fun `an artist both saved and subscribed to is one`() {
        val state = page("Artists" to listOf(item("MPLA1", "Mon Laferte"), item("MPLA2", "Caifanes")), "Subscriptions" to listOf(item("UC1", "Mon Laferte")))
        assertEquals(listOf("UC1", "MPLA2"), YtMusicLibrary.of(state, emptyList()).artists.map { it.browseId })
    }

    @Test
    fun `nothing until the account has answered`() {
        assertEquals(YtMusicLibrary.NONE, YtMusicLibrary.of(UiState.Loading, emptyList()))
    }

    @Test
    fun `kept listens come back as they were`() {
        val listens = listOf(KeptListen("a_-45678901", 31), KeptListen("bbbbbbbbbbb", 240))
        assertEquals(listens, KeptListen.decode(KeptListen.encode(listens)))
        assertEquals(emptyList<KeptListen>(), KeptListen.decode(null))
        assertEquals(emptyList<KeptListen>(), KeptListen.decode(""))
    }
}
