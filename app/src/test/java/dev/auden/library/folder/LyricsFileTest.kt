package dev.auden.library.folder

import com.music.bitchord.data.lyrics.LyricsArtifactFormat
import com.music.bitchord.data.lyrics.LyricsFile
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFileTest {
    private fun words(text: String) = LyricsFile.parse(text)!!.lines.filter { it.text.isNotBlank() }

    @Test
    fun lrcByLineAndByWord() {
        val byLine = words("[ar:X]\n[00:01.50]One\n[00:03.00]Two")
        assertEquals(listOf(1_500L to "One", 3_000L to "Two"), byLine.map { it.timeMs to it.text })
        val art = LyricsFile.parse("[00:01.00]<00:01.00>One <00:01.40>two\n[00:03.00]<00:03.00>Three")!!
        assertEquals(LyricsArtifactFormat.ENHANCED_LRC, art.format)
        assertTrue(art.isWordSynced)
        assertEquals("the last word lasts until the next line", 3_000L, art.lines.first().words.last().endMs)
    }

    @Test
    fun theOffsetInTheFileIsHeeded() {
        assertEquals(listOf(1_500L, 4_500L), words("[offset:+500]\n[00:02.00]One\n[00:05.00]Two").map { it.timeMs })
        assertEquals(listOf(2_250L), words("[offset:-250]\n[00:02.00]One").map { it.timeMs })
    }

    @Test
    fun ttml() {
        val art = LyricsFile.parse(
            """<?xml version="1.0"?><tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1.0" end="2.0"><span begin="1.0" end="1.4">sing </span><span begin="1.4" end="2.0">along</span></p></div></body></tt>""",
        )!!
        assertEquals(LyricsArtifactFormat.TTML, art.format)
        assertTrue(art.isWordSynced)
    }

    @Test
    fun subtitles() {
        val srt = words("1\r\n00:00:01,000 --> 00:00:02,500\r\n<i>One</i>\r\nmore\r\n\r\n2\r\n00:01:03,250 --> 00:01:05,000\r\nTwo\r\n")
        assertEquals(listOf(1_000L to "One more", 63_250L to "Two"), srt.map { it.timeMs to it.text })
        val vtt = words("WEBVTT\n\n00:01.000 --> 00:02.000 align:start\nOne\n\n00:03.000 --> 00:04.000\nTwo")
        assertEquals(listOf(1_000L, 3_000L), vtt.map { it.timeMs })
        val ass = words("[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.20,0:00:02.00,Default,,0,0,0,,{\\k20}One, two\\Nthree")
        assertEquals(listOf(1_200L to "One, two three"), ass.map { it.timeMs to it.text })
    }

    @Test
    fun plainTextIsKeptAsPlainLines() {
        val art = LyricsFile.parse("[Title]\nOne\n\n  Two  \n")!!
        assertTrue(art.lines.none { it.timeMs > 0 })
        assertEquals(listOf("[Title]", "One", "Two"), art.lines.map { it.text })
    }

    @Test
    fun whatIsKeptReadsBackTheSame() {
        for (text in listOf("[00:01.50]One\n[00:03.00]Two", "One\nTwo", "1\n00:00:01,000 --> 00:00:02,000\nOne")) {
            val art = LyricsFile.parse(text)!!
            val again = LyricsRepository.offline(art.content, art.format, LyricsSource.OWN_FILE)!!
            assertEquals(LyricsSource.OWN_FILE, again.source)
            assertEquals(art.lines.map { it.timeMs to it.text }, again.artifact!!.lines.map { it.timeMs to it.text })
        }
    }

    @Test
    fun encodings() {
        assertEquals("canción", LyricsFile.decode("canción".toByteArray(Charsets.UTF_8)))
        assertEquals("canción", LyricsFile.decode("canción".toByteArray(charset("windows-1252"))))
        assertEquals("canción", LyricsFile.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "canción".toByteArray(Charsets.UTF_16LE)))
        assertEquals("canción", LyricsFile.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "canción".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun whatHoldsNoLyricsIsRefused() {
        assertNull(LyricsFile.parse(byteArrayOf(0x50, 0x4B, 3, 4, 0, 0, 0, 8)))
        assertNull(LyricsFile.parse(ByteArray(0)))
        assertNull(LyricsFile.parse("<html><body>One</body></html>"))
        assertNull(LyricsFile.parse("{\"a\": 1}"))
        assertNull(LyricsFile.parse("  \n [ar:X] \n"))
        assertNotNull(LyricsFile.parse("One".toByteArray()))
    }
}
