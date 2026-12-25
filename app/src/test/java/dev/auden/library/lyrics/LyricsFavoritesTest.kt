package dev.auden.library.lyrics

import com.music.bitchord.data.lyrics.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsFavoritesTest {

    @Test
    fun `favourites survive a round trip`() {
        val favorites = mapOf("abc123" to LyricsSource.LRCLIB, "def456" to LyricsSource.GENIUS)

        assertEquals(favorites, LyricsFavorites.decode(LyricsFavorites.encode(favorites)))
        assertEquals(emptyMap<String, LyricsSource>(), LyricsFavorites.decode(LyricsFavorites.encode(emptyMap())))
    }

    @Test
    fun `nothing or unreadable text is no favourites`() {
        for (text in listOf(null, "", "not json", "[1,2]", "{\"abc\":")) {
            assertEquals(emptyMap<String, LyricsSource>(), LyricsFavorites.decode(text))
        }
    }

    @Test
    fun `an unknown provider is skipped and the rest are kept`() {
        val decoded = LyricsFavorites.decode("""{"abc":"NO_SUCH_PROVIDER","def":"LRCLIB"}""")

        assertEquals(mapOf("def" to LyricsSource.LRCLIB), decoded)
    }

    @Test
    fun `a file's uri is a key like any other`() {
        val favorites = mapOf(
            "content://media/external/audio/media/42?name=\"a, b\"&x=%20\\y" to LyricsSource.KUGOU,
        )

        assertEquals(favorites, LyricsFavorites.decode(LyricsFavorites.encode(favorites)))
    }
}
