package dev.auden.metadata.tags

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A listener's own file: the audio and every tag the editor was not asked about must come through. */
class TagEditingTest {

    @get:Rule val folder = TemporaryFolder()

    private val audio = ByteArray(4_000) { (it * 31 + 7).toByte() }
    private val cover = byteArrayOf(9, 8, 7, 6, 5, 4)

    private fun edit(original: ByteArray, extension: String, changes: TagChanges): Pair<ByteArray, EditPlan> {
        val file = folder.newFile()
        file.writeBytes(original)
        val plan = TagEditing.plan(file, extension, changes)
        val out = ByteArrayOutputStream()
        plan.apply(file, out)
        return out.toByteArray() to plan
    }

    private fun read(bytes: ByteArray, extension: String): ReadTags =
        TagEditing.read(folder.newFile().apply { writeBytes(bytes) }, extension)

    private fun ByteArray.find(needle: ByteArray): Int {
        outer@ for (i in 0..size - needle.size) {
            for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private fun ByteArray.has(text: String) = find(text.toByteArray()) >= 0

    private fun str(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private val everything = TagChanges(
        title = "New title", artist = "New artist", album = "New album", albumArtist = "Band",
        genre = "Jazz", year = 1999, track = 3, disc = 2, cover = TagChanges.Cover(cover),
    )

    private fun assertSays(bytes: ByteArray, extension: String, changes: TagChanges) =
        assertTrue(read(bytes, extension).toString(), TagEditing.says(read(bytes, extension), changes))

    // ── FLAC ────────────────────────────────────────────────────────────────

    private fun flacBlock(type: Int, payload: ByteArray, last: Boolean = false) =
        byteArrayOf((type or if (last) 0x80 else 0).toByte()) + be32(payload.size.toLong()).copyOfRange(1, 4) + payload

    private fun le32(value: Int) = be32(value.toLong()).reversedArray()

    private fun comment(vararg fields: String): ByteArray =
        fields.fold(le32(6) + str("vendor") + le32(fields.size)) { out, field -> out + le32(field.length) + str(field) }

    private val backCover = be32(4) + be32(9) + str("image/png") + ByteArray(20) + be32(3) + str("BCK")

    private fun flac(padding: Int): ByteArray = str("fLaC") +
        flacBlock(0, ByteArray(34) { it.toByte() }) +
        flacBlock(3, ByteArray(18) { 2 }) +
        flacBlock(4, comment("TITLE=Old", "REPLAYGAIN_TRACK_GAIN=-6.5 dB", "COMPOSER=Someone", "album=Old album")) +
        flacBlock(6, backCover) +
        flacBlock(1, ByteArray(padding), last = true) +
        audio

    @Test
    fun `flac keeps foreign comments, other pictures and the audio`() {
        val (out, plan) = edit(flac(padding = 2_000), "flac", everything)

        assertSays(out, "flac", everything)
        assertTrue(out.has("REPLAYGAIN_TRACK_GAIN=-6.5 dB"))
        assertTrue(out.has("COMPOSER=Someone"))
        assertTrue(out.has("BCK"))
        assertFalse(out.has("Old album"))
        assertArrayEquals(audio, out.copyOfRange(out.size - audio.size, out.size))
        // The padding took up the growth, so the audio did not move.
        assertTrue(plan.audioInPlace)
        assertEquals(flac(padding = 2_000).size, out.size)
    }

    @Test
    fun `flac without room moves the audio and says so`() {
        val (out, plan) = edit(flac(padding = 0), "flac", everything)

        assertFalse(plan.audioInPlace)
        assertSays(out, "flac", everything)
        assertArrayEquals(audio, out.copyOfRange(out.size - audio.size, out.size))
    }

    @Test
    fun `flac changes only what was asked and can remove a field`() {
        val (out, _) = edit(flac(padding = 100), "flac", TagChanges(album = ""))

        assertEquals("Old", read(out, "flac").title)
        assertNull(read(out, "flac").album)
    }

    @Test
    fun `flac that is cut short is refused`() {
        assertThrows(UnsupportedFile::class.java) { edit(flac(padding = 0).copyOf(60), "flac", everything) }
    }

    // ── MP4 ─────────────────────────────────────────────────────────────────

    private fun box(type: String, payload: ByteArray) = be32(8L + payload.size) + str(type) + payload

    private fun mp4Item(type: String, value: String) = box(type, box("data", be32(1) + ByteArray(4) + str(value)))

    private val hdlr = box("hdlr", ByteArray(8) + str("mdirappl") + ByteArray(9))

    /** `ftyp moov[trak, udta/meta/ilst] (free) mdat`, the one chunk offset pointing at the audio. */
    private fun mp4(free: Int? = null, ilst: Boolean = true): ByteArray {
        fun build(offset: Long): ByteArray {
            val stco = box("stco", ByteArray(4) + be32(1) + be32(offset))
            val trak = box("trak", box("mdia", box("minf", box("stbl", stco))))
            val items = mp4Item("\u00a9nam", "Old") + mp4Item("\u00a9too", "Encoder 1.0") + mp4Item("\u00a9alb", "Old album")
            val udta = if (ilst) box("udta", box("meta", ByteArray(4) + hdlr + box("ilst", items))) else ByteArray(0)
            val pad = free?.let { box("free", ByteArray(it)) } ?: ByteArray(0)
            return box("ftyp", ByteArray(8)) + box("moov", trak + udta) + pad + box("mdat", audio)
        }
        return build((build(0).size - audio.size).toLong())
    }

    private fun assertChunkPointsAtAudio(bytes: ByteArray) {
        val stco = bytes.find(str("stco"))
        val offset = bytes.beLong(stco + 12, 4).toInt()
        assertArrayEquals(audio, bytes.copyOfRange(offset, offset + audio.size))
    }

    @Test
    fun `mp4 keeps other items and moves the chunk offsets with the audio`() {
        val (out, plan) = edit(mp4(), "m4a", everything)

        assertSays(out, "m4a", everything)
        assertTrue(out.has("Encoder 1.0"))
        assertFalse(out.has("Old album"))
        assertFalse(plan.audioInPlace)
        assertChunkPointsAtAudio(out)
        // One metadata box, not a second one behind the first.
        assertEquals(out.size, out.size.also { assertEquals(out.find(str("udta")), lastIndexOf(out, str("udta"))) })
    }

    private fun lastIndexOf(bytes: ByteArray, needle: ByteArray): Int =
        (bytes.size - needle.size downTo 0).first { at -> needle.indices.all { bytes[at + it] == needle[it] } }

    @Test
    fun `mp4 takes the growth out of a free box`() {
        val original = mp4(free = 2_000)
        val (out, plan) = edit(original, "m4a", everything)

        assertTrue(plan.audioInPlace)
        assertEquals(original.size, out.size)
        assertChunkPointsAtAudio(out)
        assertSays(out, "m4a", everything)
    }

    @Test
    fun `mp4 that shrinks leaves the audio where it was`() {
        val original = mp4()
        val (out, plan) = edit(original, "m4a", TagChanges(album = ""))

        assertTrue(plan.audioInPlace)
        assertChunkPointsAtAudio(out)
        assertNull(read(out, "m4a").album)
        assertEquals("Old", read(out, "m4a").title)
    }

    @Test
    fun `mp4 without metadata gets one`() {
        val (out, _) = edit(mp4(ilst = false), "m4a", everything)

        assertSays(out, "m4a", everything)
        assertChunkPointsAtAudio(out)
    }

    @Test
    fun `mp4 with broken boxes is refused`() {
        assertThrows(UnsupportedFile::class.java) { edit(mp4().copyOf(100), "m4a", everything) }
        assertThrows(UnsupportedFile::class.java) { edit(box("ftyp", ByteArray(8)) + box("mdat", audio), "m4a", everything) }
    }

    // ── WebM ────────────────────────────────────────────────────────────────

    private fun el(id: Long, payload: ByteArray): ByteArray {
        var width = 1
        while (id ushr (8 * width) != 0L) width++
        val idBytes = ByteArray(width) { (id ushr (8 * (width - 1 - it))).toByte() }
        val size = be64(payload.size.toLong()).also { it[0] = 1 }
        return idBytes + size + payload
    }

    private fun simple(name: String, value: String) = el(0x67C8, el(0x45A3, str(name)) + el(0x4487, str(value)))

    private fun target(level: Int?) = el(0x63C0, if (level == null) ByteArray(0) else el(0x68CA, byteArrayOf(level.toByte())))

    private val font = el(0x61A7, el(0x466E, str("font.ttf")) + el(0x4660, str("font/ttf")) + el(0x465C, str("FONTDATA")))
    private val oldCover = el(0x61A7, el(0x466E, str("cover.jpg")) + el(0x4660, str("image/jpeg")) + el(0x465C, str("OLDCOVER")))

    private val cluster = el(0x1F43B675, audio)
    private val info = el(0x1549A966, el(0x7BA9, str("Old segment title")) + el(0x4D80, str("muxer")))

    /** The segment with its tags and cover before the audio, where they cannot be cut off. */
    private fun webm(tagsFirst: Boolean): ByteArray {
        val tags = el(
            0x1254C367,
            el(0x7373, target(null) + simple("TITLE", "Old") + simple("ENCODER", "libx 1.0")) +
                el(0x7373, target(50) + simple("TITLE", "Old album") + simple("ARTIST", "Old band") + simple("LABEL", "A label")),
        )
        val attachments = el(0x1941A469, font + oldCover)
        val body = if (tagsFirst) info + tags + attachments + cluster else info + cluster + attachments + tags
        return el(0x1A45DFA3, str("webm")) + el(0x18538067, body)
    }

    @Test
    fun `webm keeps foreign tags, other attachments and the clusters where they were`() {
        val original = webm(tagsFirst = true)
        val (out, plan) = edit(original, "webm", everything)

        assertSays(out, "webm", everything)
        assertTrue(plan.audioInPlace)
        assertEquals(original.find(cluster), out.find(cluster))
        assertTrue(out.has("ENCODER"))
        assertTrue(out.has("A label"))
        assertTrue(out.has("FONTDATA"))
        assertTrue(out.has("muxer"))
        assertFalse(out.has("Old album"))
        assertFalse(out.has("OLDCOVER"))
        assertFalse(out.has("Old segment title"))
    }

    @Test
    fun `webm replaces tags at the end without piling them up`() {
        val original = webm(tagsFirst = false)
        val (once, _) = edit(original, "webm", everything)
        val (twice, _) = edit(once, "webm", TagChanges(title = "Again"))

        assertEquals("Again", read(twice, "webm").title)
        assertEquals("New artist", read(twice, "webm").artist)
        assertEquals("New album", read(twice, "webm").album)
        assertEquals(original.find(cluster), twice.find(cluster))
        assertFalse(twice.has("New title"))
    }

    /** The elements the segment's `SeekHead` leads to, by their first four bytes. */
    private fun indexed(bytes: ByteArray): List<Long> {
        val content = bytes.find(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67)) + 12
        // Only the header is searched: the fake audio can hold any bytes.
        val header = bytes.copyOf(bytes.find(cluster))
        val position = byteArrayOf(0x53, 0xAC.toByte())
        val found = ArrayList<Long>()
        var from = 0
        while (true) {
            val at = header.copyOfRange(from, header.size).find(position)
            if (at < 0) break
            // The id, its eight-byte size and then the eight bytes of the position.
            found += bytes.beLong(content + header.beLong(from + at + 3, 8).toInt(), 4)
            from += at + 2
        }
        return found
    }

    @Test
    fun `webm lists where the new tags and cover are, wherever they landed`() {
        for (room in listOf(64, 4_000)) {
            val seekHead = el(0x114D9B74, ByteArray(0))
            val body = seekHead + el(0xEC, ByteArray(room)) + info + cluster
            val original = el(0x1A45DFA3, str("webm")) + el(0x18538067, body)

            val (out, _) = edit(original, "webm", everything)

            assertEquals("room $room", listOf(0x1254C367L, 0x1941A469L), indexed(out))
            assertEquals(original.find(cluster), out.find(cluster))
            assertSays(out, "webm", everything)
        }
    }

    @Test
    fun `webm with data past its segment is refused`() {
        assertThrows(UnsupportedFile::class.java) { edit(webm(true) + audio, "webm", everything) }
    }

    @Test
    fun `no change leaves every byte`() {
        for ((bytes, extension) in listOf(flac(10) to "flac", mp4() to "m4a", webm(true) to "webm")) {
            assertArrayEquals(bytes, edit(bytes, extension, TagChanges()).first)
        }
    }

    @Test
    fun `a format with no editor is refused`() {
        val file: File = folder.newFile()
        assertThrows(UnsupportedFile::class.java) { TagEditing.plan(file, "ogg", everything) }
        assertTrue(TagEditing.handles("MP3"))
        assertFalse(TagEditing.handles("ogg"))
    }
}
