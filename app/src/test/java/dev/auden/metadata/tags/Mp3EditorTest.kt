package dev.auden.metadata.tags

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Mp3EditorTest {

    @get:Rule val folder = TemporaryFolder()

    /** An MPEG frame header and then bytes that look like sync and escapes, which must not be touched. */
    private val audio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64) +
        ByteArray(4_000) { if (it % 97 == 0) 0xFF.toByte() else (it * 31 + 7).toByte() }
    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)

    private val everything = TagChanges(
        title = "New title", artist = "Beyoncé", album = "Новый", albumArtist = "Band",
        genre = "Jazz", year = 1999, track = 3, disc = 2, cover = TagChanges.Cover(cover),
    )

    private fun str(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private fun syncsafe(value: Int) = ByteArray(4) { ((value ushr (7 * (3 - it))) and 0x7F).toByte() }

    private fun frame(id: String, body: ByteArray, version: Int = 3, flags: Int = 0) =
        str(id) + (if (version == 4) syncsafe(body.size) else be32(body.size.toLong())) +
            byteArrayOf((flags shr 8).toByte(), flags.toByte()) + body

    private fun text(value: String) = byteArrayOf(0) + str(value)

    private fun picture(type: Int, data: ByteArray) = byteArrayOf(0) + str("image/png") + byteArrayOf(0, type.toByte(), 0) + data

    private fun tag(version: Int, body: ByteArray, padding: Int = 0, flags: Int = 0) =
        str("ID3") + byteArrayOf(version.toByte(), 0, flags.toByte()) + syncsafe(body.size + padding) + body + ByteArray(padding)

    /** Frames the editor was not asked about, or does not understand. */
    private fun foreign(version: Int) = listOf(
        frame("APIC", picture(4, str("BACK")), version),
        frame("APIC", picture(6, ByteArray(300) { 5 }), version),
        frame("TXXX", text("replaygain_track_gain\u0000-6.5 dB"), version),
        frame("USLT", text("engla la la"), version),
        frame("POPM", str("someone@example.com") + byteArrayOf(0, 196.toByte()), version),
        frame("XYZQ", ByteArray(200) { 0xFF.toByte() }, version),
        frame("TCOM", text("Someone"), version),
    )

    private fun old(version: Int = 3, padding: Int = 2_000) = tag(
        version,
        (
            listOf(frame("TIT2", text("Old"), version), frame("TRCK", text("1/12"), version)) + foreign(version) +
                frame(if (version == 4) "TDRC" else "TYER", text("1970"), version)
            ).reduce(ByteArray::plus),
        padding,
    ) + audio

    private fun edit(original: ByteArray, changes: TagChanges): Pair<ByteArray, EditPlan> {
        val file = folder.newFile()
        file.writeBytes(original)
        val plan = TagEditing.plan(file, "mp3", changes)
        val out = ByteArrayOutputStream()
        plan.apply(file, out)
        return out.toByteArray() to plan
    }

    private fun read(bytes: ByteArray): ReadTags = TagEditing.read(folder.newFile().apply { writeBytes(bytes) }, "mp3")

    private fun ByteArray.find(needle: ByteArray): Int {
        outer@ for (i in 0..size - needle.size) {
            for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private fun assertSays(bytes: ByteArray, changes: TagChanges = everything) =
        assertTrue(read(bytes).toString(), TagEditing.says(read(bytes), changes))

    private fun assertAudioAtEnd(bytes: ByteArray) =
        assertArrayEquals(audio, bytes.copyOfRange(bytes.size - audio.size, bytes.size))

    @Test
    fun `a 2_3 tag keeps every other frame and the audio stays where it was`() {
        val original = old()

        val (edited, plan) = edit(original, everything)

        assertEquals(3, edited[3].toInt())
        assertSays(edited)
        foreign(3).forEach { assertTrue(edited.find(it) >= 0) }
        assertTrue(plan.audioInPlace)
        assertEquals(original.size, edited.size)
        assertAudioAtEnd(edited)
        // The total stays with the new number, and there is one year, in this version's own frame.
        assertTrue(edited.find(frame("TRCK", text("3/12"))) >= 0)
        assertEquals(-1, edited.find(str("TDRC")))
        // Latin-1 where it can say it, UTF-16 with a mark where it cannot.
        assertTrue(edited.find(frame("TPE1", text("Beyoncé"))) >= 0)
        assertTrue(edited.find(frame("TALB", byteArrayOf(1, -1, -2) + "Новый".toByteArray(Charsets.UTF_16LE))) >= 0)
    }

    @Test
    fun `a 2_4 tag stays 2_4`() {
        val (edited, plan) = edit(old(version = 4), everything)

        assertEquals(4, edited[3].toInt())
        assertSays(edited)
        foreign(4).forEach { assertTrue(edited.find(it) >= 0) }
        assertTrue(edited.find(frame("TDRC", byteArrayOf(3) + str("1999"), version = 4)) >= 0)
        assertEquals(-1, edited.find(str("TYER")))
        assertTrue(plan.audioInPlace)
    }

    @Test
    fun `a tag that outgrows its room moves the audio whole`() {
        val (edited, plan) = edit(old(padding = 0), everything)

        assertFalse(plan.audioInPlace)
        assertSays(edited)
        assertAudioAtEnd(edited)
    }

    @Test
    fun `a 2_4 tag with plain frame sizes is read and written back properly`() {
        // As the known mistake writes them: 2.3 sizes under a 2.4 header.
        val frames = listOf(frame("TIT2", text("Old")), frame("TXXX", ByteArray(500) { 65 }), frame("TCOM", text("Someone")))
        val original = tag(4, frames.reduce(ByteArray::plus), padding = 100) + audio

        val (edited, _) = edit(original, TagChanges(title = "New"))

        assertEquals("New", read(edited).title)
        assertTrue(edited.find(frame("TXXX", ByteArray(500) { 65 }, version = 4)) >= 0)
        assertTrue(edited.find(frame("TCOM", text("Someone"), version = 4)) >= 0)
    }

    @Test
    fun `an unsynchronised 2_3 tag is written plain with the same frames`() {
        val binary = frame("PRIV", byteArrayOf(-1, -32, -1, 0, -1))
        // Every FF followed by a zero, as the whole tag is escaped.
        val escaped = (frame("TIT2", text("Old")) + binary).fold(ByteArrayOutputStream()) { out, byte ->
            out.apply { write(byte.toInt()); if (byte == (-1).toByte()) write(0) }
        }.toByteArray()

        val (edited, _) = edit(tag(3, escaped, flags = 0x80) + audio, TagChanges(artist = "A"))

        assertEquals(0, edited[5].toInt())
        assertTrue(edited.find(binary) >= 0)
        assertEquals("Old", read(edited).title)
        assertAudioAtEnd(edited)
    }

    @Test
    fun `an extended header and a footer are dropped`() {
        val extended = syncsafe(6) + byteArrayOf(1, 0)
        val body = extended + frame("TIT2", text("Old"), 4)
        val footer = str("3DI") + byteArrayOf(4, 0, 0x50) + syncsafe(body.size)

        val (edited, plan) = edit(tag(4, body, flags = 0x50) + footer + audio, TagChanges(title = "New"))

        assertEquals(0, edited[5].toInt())
        assertEquals("New", read(edited).title)
        assertEquals(-1, edited.find(str("3DI")))
        assertTrue(plan.audioInPlace)
        assertAudioAtEnd(edited)
    }

    private fun oldFrame(id: String, body: ByteArray) = str(id) + be32(body.size.toLong()).copyOfRange(1, 4) + body

    @Test
    fun `a 2_2 tag becomes 2_3 with its frames`() {
        val old = oldFrame("TT2", text("Old")) + oldFrame("TCM", text("Someone")) +
            oldFrame("PIC", byteArrayOf(0) + str("PNG") + byteArrayOf(4, 0) + str("BACK"))

        val (edited, _) = edit(tag(2, old) + audio, TagChanges(artist = "A"))

        assertEquals(3, edited[3].toInt())
        assertEquals("Old", read(edited).title)
        assertTrue(edited.find(frame("TCOM", text("Someone"))) >= 0)
        assertTrue(edited.find(frame("APIC", picture(4, str("BACK")))) >= 0)
        assertAudioAtEnd(edited)
    }

    @Test
    fun `a 2_2 frame with no newer form leaves the file alone`() {
        val old = oldFrame("CRM", str("secret"))

        assertThrows(UnsupportedFile::class.java) { edit(tag(2, old) + audio, TagChanges(title = "New")) }
    }

    @Test
    fun `a file with no tag gets a 2_3 one`() {
        val (edited, plan) = edit(audio, everything)

        assertEquals(3, edited[3].toInt())
        assertSays(edited)
        assertFalse(plan.audioInPlace)
        assertAudioAtEnd(edited)
        // None at the end is added.
        assertEquals(-1, edited.find(str("TAG" + "New title")))
    }

    private fun v1(title: String = "Old", artist: String = "Old artist"): ByteArray {
        val out = ByteArray(128)
        str("TAG").copyInto(out)
        str(title).copyInto(out, 3)
        str(artist).copyInto(out, 33)
        str("Old album").copyInto(out, 63)
        str("1970").copyInto(out, 93)
        str("A comment").copyInto(out, 97)
        out[126] = 7
        out[127] = 17
        return out
    }

    @Test
    fun `an id3v1 tag is brought up to date and an ape tag is left as it is`() {
        val ape = str("APETAGEX") + ByteArray(24) + str("Title\u0000Old")

        val (edited, _) = edit(old() .plus(ape).plus(v1()), TagChanges(title = "New", genre = "Jazz", track = 3))

        val end = edited.copyOfRange(edited.size - 128, edited.size)
        assertEquals("New", String(end, 3, 3))
        assertEquals("Old artist", String(end, 33, 10))
        assertEquals(3, end[126].toInt())
        assertEquals(8, end[127].toInt())
        assertArrayEquals(ape, edited.copyOfRange(edited.size - 128 - ape.size, edited.size - 128))
    }

    @Test
    fun `a first newer tag takes over what the id3v1 said`() {
        val (edited, _) = edit(audio + v1(), TagChanges(title = "New"))

        val tags = read(edited)
        assertEquals("New", tags.title)
        assertEquals("Old artist", tags.artist)
        assertEquals("Old album", tags.album)
        assertEquals("Rock", tags.genre)
        assertEquals(1970, tags.year)
        assertEquals(7, tags.track)
        assertTrue(edited.find(str("A comment")) >= 0)
    }

    @Test
    fun `numbered genres are read by name`() {
        fun genre(value: String) = read(tag(3, frame("TCON", text(value))) + audio).genre

        assertEquals("Rock", genre("(17)"))
        assertEquals("Rock", genre("17"))
        assertEquals("Indie", genre("(17)Indie"))
        assertEquals("(Live)", genre("((Live)"))
    }

    @Test
    fun `zero and empty remove their frames`() {
        val (edited, _) = edit(old(), TagChanges(title = "", track = 0, year = 0))

        val tags = read(edited)
        assertNull(tags.title)
        assertNull(tags.track)
        assertNull(tags.year)
    }

    @Test
    fun `what is not surely an mp3 is left alone`() {
        val change = TagChanges(title = "New")

        assertThrows(UnsupportedFile::class.java) { edit(str("fLaC") + ByteArray(100), change) }
        // Frames that do not add up, and bytes after the last one that are not padding.
        assertThrows(UnsupportedFile::class.java) { edit(tag(3, str("TIT2") + be32(900) + ByteArray(2)) + audio, change) }
        assertThrows(UnsupportedFile::class.java) { edit(tag(3, frame("TIT2", text("a")) + byteArrayOf(0, 9)) + audio, change) }
        // Two tags in a row, where the second would still say the old names.
        assertThrows(UnsupportedFile::class.java) { edit(tag(3, frame("TIT2", text("a"))) + old(), change) }
    }
}
