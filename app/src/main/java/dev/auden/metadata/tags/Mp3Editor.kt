package dev.auden.metadata.tags

import java.io.ByteArrayOutputStream

/**
 * Edits an MP3's ID3 tags. Only the frames that carry a changed field are written anew; every other frame (other
 * pictures, lyrics, ratings, private and unknown ones) keeps its bytes, and a tag keeps its own version. The audio,
 * the Xing/LAME header in its first frame included, is never touched, and stays where it was while the new tag fits
 * in the old one's room.
 *
 * - ID3v2.3 and 2.4 are edited as what they are. 2.2 is rewritten as 2.3, but only when every frame of it has a 2.3
 *   form; otherwise the file is left alone. A file with no ID3v2 gets a 2.3 tag, which takes over what an ID3v1
 *   tag said, since players stop reading that one once there is a 2.x tag.
 * - An extended header (its checksum would be wrong) and a footer are dropped, and a 2.3 tag that was
 *   unsynchronised is written plain: the frames are the same, only their wrapping.
 * - A 2.4 tag whose frame sizes were written as plain numbers, a known mistake of some writers, is read that way
 *   and written back with correct sizes.
 * - An ID3v1 tag at the end is brought up to date, never added. APEv2 and Lyrics3 tags are left as they are, even
 *   where they still say the old names: Android and most players read the ID3v2 tag.
 */
internal object Mp3Editor {

    private const val HEADER = 10
    private const val V1 = 128
    private const val MAX_TAG = 64 * 1024 * 1024
    private const val FRONT_COVER = 3
    private const val OTHER_PICTURE = 0
    private const val UNSYNC = 0x80
    private const val EXTENDED = 0x40
    private const val FOOTER = 0x10

    /** Flags of a 2.4 frame. */
    private const val V4_UNSYNC = 0x02
    private const val V4_DATA_LENGTH = 0x01
    private const val V4_PACKED = 0x0C

    /** Room left for the next edit when this one had to move the audio anyway. */
    private const val FRESH_PADDING = 4 * 1024

    /**
     * @property flags both flag bytes.
     * @property body the frame's bytes after its header, as stored.
     */
    private class Frame(val id: String, val flags: Int, val body: ByteArray)

    /**
     * @property version 2, 3 or 4; 0 when the file has no ID3v2 tag.
     * @property frames as 2.3 ones when [version] is 2.
     * @property region the bytes the tag takes at the start of the file.
     */
    private class Tag(val version: Int, val unsync: Boolean, val frames: List<Frame>, val region: Long)

    private fun syncsafe(data: ByteArray, at: Int): Int? {
        var value = 0
        for (i in 0 until 4) {
            val byte = data.u(at + i)
            if (byte >= 0x80) return null
            value = (value shl 7) or byte
        }
        return value
    }

    private fun toSyncsafe(value: Int): ByteArray = ByteArray(4) { ((value ushr (7 * (3 - it))) and 0x7F).toByte() }

    private fun resync(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            out.write(data[i].toInt())
            if (data.u(i) == 0xFF && i + 1 < data.size && data.u(i + 1) == 0) i++
            i++
        }
        return out.toByteArray()
    }

    private fun unsynchronise(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size + 16)
        for (i in data.indices) {
            out.write(data[i].toInt())
            if (data.u(i) == 0xFF && (i + 1 == data.size || data.u(i + 1) >= 0xE0 || data.u(i + 1) == 0)) out.write(0)
        }
        return out.toByteArray()
    }

    private fun parse(bytes: Bytes): Tag {
        if (bytes.length < HEADER || String(bytes.read(0, 3), Charsets.ISO_8859_1) != "ID3") {
            requireAudio(bytes, 0)
            return Tag(0, unsync = false, emptyList(), 0)
        }
        val header = bytes.read(0, HEADER)
        val version = header.u(3)
        val flags = header.u(5)
        if (version !in 2..4) throw UnsupportedFile("ID3v2.$version")
        if (flags and (if (version == 4) 0x0F else if (version == 3) 0x1F else 0x3F) != 0) throw UnsupportedFile("unknown tag flags")
        if (version == 2 && flags and EXTENDED != 0) throw UnsupportedFile("a compressed tag")
        val size = syncsafe(header, 6) ?: throw UnsupportedFile("broken tag size")
        if (size > MAX_TAG) throw UnsupportedFile("tag too large")
        val footer = if (version == 4 && flags and FOOTER != 0) HEADER else 0
        val region = HEADER.toLong() + size + footer
        var data = bytes.read(HEADER.toLong(), size)
        val unsync = flags and UNSYNC != 0
        // Up to 2.3 the whole tag is unsynchronised and sizes count the bytes before that; 2.4 does it frame by frame.
        if (unsync && version < 4) data = resync(data)
        var from = 0
        if (version > 2 && flags and EXTENDED != 0) {
            if (data.size < 6) throw UnsupportedFile("broken extended header")
            from = if (version == 4) {
                syncsafe(data, 0) ?: throw UnsupportedFile("broken extended header")
            } else {
                4 + data.beLong(0, 4).toInt()
            }
            if (from < 6 || from > data.size) throw UnsupportedFile("broken extended header")
        }
        val frames = when (version) {
            2 -> frames(data, from, idLength = 3) { it.beLong(0, 3) }?.map(::upgraded)
            3 -> frames(data, from, idLength = 4) { it.beLong(0, 4) }
            else -> frames(data, from, idLength = 4) { syncsafe(it, 0)?.toLong() }
                ?: frames(data, from, idLength = 4) { it.beLong(0, 4) }
        } ?: throw UnsupportedFile("broken frames")
        if (region + 3 <= bytes.length && String(bytes.read(region, 3), Charsets.ISO_8859_1) == "ID3") {
            throw UnsupportedFile("two tags")
        }
        requireAudio(bytes, region)
        return Tag(version, unsync && version == 4, frames, region)
    }

    /** The frames from [from] to the end or the padding, or null when [size] does not read them as frames. */
    private fun frames(data: ByteArray, from: Int, idLength: Int, size: (ByteArray) -> Long?): List<Frame>? {
        val headerLength = if (idLength == 3) 6 else 10
        val frames = ArrayList<Frame>()
        var at = from
        while (at < data.size && data[at].toInt() != 0) {
            if (data.size - at < headerLength) return null
            val id = String(data, at, idLength, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) return null
            val length = size(data.copyOfRange(at + idLength, at + idLength + if (idLength == 3) 3 else 4)) ?: return null
            if (length < 0 || length > data.size - at - headerLength) return null
            val flags = if (idLength == 3) 0 else data.beLong(at + 8, 2).toInt()
            frames += Frame(id, flags, data.copyOfRange(at + headerLength, at + headerLength + length.toInt()))
            at += headerLength + length.toInt()
        }
        // What follows the last frame is padding, and padding is zeros: anything else is something that would be lost.
        for (i in at until data.size) if (data[i].toInt() != 0) return null
        return frames
    }

    /** That MPEG audio starts at [at], so this is an MP3 and the tag's length was right. Zeros may come first. */
    private fun requireAudio(bytes: Bytes, at: Long) {
        val window = bytes.read(at, minOf(bytes.length - at, 8192).coerceAtLeast(0).toInt())
        var i = 0
        while (i < window.size && window[i].toInt() == 0) i++
        val header = i + 4 <= window.size && window.u(i) == 0xFF && window.u(i + 1) and 0xE0 == 0xE0 &&
            window.u(i + 1) and 0x18 != 0x08 && window.u(i + 1) and 0x06 != 0 &&
            window.u(i + 2) and 0xF0 != 0xF0 && window.u(i + 2) and 0x0C != 0x0C
        if (!header) throw UnsupportedFile("no MPEG audio where it should start")
    }

    private val V22 = mapOf(
        "TT1" to "TIT1", "TT2" to "TIT2", "TT3" to "TIT3", "TP1" to "TPE1", "TP2" to "TPE2", "TP3" to "TPE3",
        "TP4" to "TPE4", "TCM" to "TCOM", "TXT" to "TEXT", "TLA" to "TLAN", "TCO" to "TCON", "TAL" to "TALB",
        "TPA" to "TPOS", "TRK" to "TRCK", "TRC" to "TSRC", "TYE" to "TYER", "TDA" to "TDAT", "TIM" to "TIME",
        "TRD" to "TRDA", "TMT" to "TMED", "TFT" to "TFLT", "TBP" to "TBPM", "TCR" to "TCOP", "TPB" to "TPUB",
        "TEN" to "TENC", "TSS" to "TSSE", "TOF" to "TOFN", "TLE" to "TLEN", "TSI" to "TSIZ", "TDY" to "TDLY",
        "TKE" to "TKEY", "TOT" to "TOAL", "TOA" to "TOPE", "TOL" to "TOLY", "TOR" to "TORY", "TXX" to "TXXX",
        "TCP" to "TCMP", "TS2" to "TSO2", "TSA" to "TSOA", "TSP" to "TSOP", "TST" to "TSOT", "TSC" to "TSOC",
        "WAF" to "WOAF", "WAR" to "WOAR", "WAS" to "WOAS", "WCM" to "WCOM", "WCP" to "WCOP", "WPB" to "WPUB",
        "WXX" to "WXXX", "IPL" to "IPLS", "MCI" to "MCDI", "ETC" to "ETCO", "MLL" to "MLLT", "STC" to "SYTC",
        "ULT" to "USLT", "SLT" to "SYLT", "COM" to "COMM", "REV" to "RVRB", "PIC" to "APIC", "GEO" to "GEOB",
        "CNT" to "PCNT", "POP" to "POPM", "BUF" to "RBUF", "UFI" to "UFID",
    )

    private fun upgraded(frame: Frame): Frame {
        val id = V22[frame.id] ?: throw UnsupportedFile("a 2.2 frame ${frame.id} with no 2.3 form")
        if (frame.id != "PIC") return Frame(id, 0, frame.body)
        // Encoding, a three letter format, then as an APIC: type, description, picture.
        val body = frame.body
        if (body.size < 5) throw UnsupportedFile("broken picture")
        val mime = when (String(body, 1, 3, Charsets.ISO_8859_1).uppercase()) {
            "JPG" -> "image/jpeg"
            "PNG" -> "image/png"
            else -> throw UnsupportedFile("a picture of a kind with no 2.3 form")
        }
        return Frame(id, 0, concat(listOf(byteArrayOf(body[0]), mime.toByteArray(), byteArrayOf(0), body.copyOfRange(4, body.size))))
    }

    /** A frame's content with its wrapping undone, or null when it is compressed or encrypted. */
    private fun content(tag: Tag, frame: Frame): ByteArray? {
        if (tag.version != 4) return if (frame.flags and 0x00C0 != 0) null else frame.body.skip(if (frame.flags and 0x0020 != 0) 1 else 0)
        if (frame.flags and V4_PACKED != 0) return null
        var data = frame.body
        if (frame.flags and 0x0040 != 0) data = data.skip(1)
        if (frame.flags and V4_DATA_LENGTH != 0) data = data.skip(4)
        return if (tag.unsync || frame.flags and V4_UNSYNC != 0) resync(data) else data
    }

    private fun ByteArray.skip(count: Int): ByteArray = if (count == 0) this else copyOfRange(minOf(count, size), size)

    private fun decode(data: ByteArray, encoding: Int): String = when (encoding) {
        0 -> String(data, Charsets.ISO_8859_1)
        1 -> String(data, Charsets.UTF_16)
        2 -> String(data, Charsets.UTF_16BE)
        3 -> String(data, Charsets.UTF_8)
        else -> ""
    }

    /** A text frame's first value. */
    private fun text(tag: Tag, id: String): String? {
        val data = tag.frames.firstOrNull { it.id == id }?.let { content(tag, it) } ?: return null
        if (data.isEmpty()) return null
        return decode(data.skip(1), data.u(0)).substringBefore('\u0000').takeIf { it.isNotEmpty() }
    }

    private class Picture(val type: Int, val data: ByteArray)

    private fun picture(tag: Tag, frame: Frame): Picture? {
        val data = content(tag, frame) ?: return null
        if (data.isEmpty()) return null
        val encoding = data.u(0)
        var at = 1
        while (at < data.size && data[at].toInt() != 0) at++
        if (++at >= data.size) return null
        val type = data.u(at++)
        // The description ends in one zero, or in two on an even step for the two byte encodings.
        if (encoding == 1 || encoding == 2) {
            while (at + 1 < data.size && (data[at].toInt() != 0 || data[at + 1].toInt() != 0)) at += 2
            at += 2
        } else {
            while (at < data.size && data[at].toInt() != 0) at++
            at += 1
        }
        return if (at > data.size) null else Picture(type, data.copyOfRange(at, data.size))
    }

    private fun textFrame(version: Int, id: String, value: String): Frame {
        val (encoding, data) = when {
            version == 4 -> 3 to value.toByteArray(Charsets.UTF_8)
            value.all { it.code <= 0xFF } -> 0 to value.toByteArray(Charsets.ISO_8859_1)
            else -> 1 to (byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + value.toByteArray(Charsets.UTF_16LE))
        }
        return Frame(id, 0, byteArrayOf(encoding.toByte()) + data)
    }

    /** "3" over "2/12" keeps the total: "3/12". */
    private fun numbered(old: String?, value: Int): String {
        val total = old?.substringAfter('/', "")?.trim().orEmpty()
        return if (total.isEmpty()) "$value" else "$value/$total"
    }

    fun plan(bytes: Bytes, changes: TagChanges): EditPlan {
        val tag = parse(bytes)
        if (changes.isEmpty) return EditPlan(emptyList(), audioInPlace = true)
        val version = if (tag.version == 4) 4 else 3
        val v1 = v1(bytes, tag.region)

        val replaced = HashSet<String>()
        val added = ArrayList<Frame>()
        fun put(id: String, value: String, vararg alsoNamed: String) {
            replaced += id
            replaced += alsoNamed
            if (value.isNotEmpty()) added += textFrame(version, id, value)
        }
        changes.title?.let { put("TIT2", it) }
        changes.artist?.let { put("TPE1", it) }
        changes.album?.let { put("TALB", it) }
        changes.albumArtist?.let { put("TPE2", it) }
        // A leading bracket means a numbered genre unless it is doubled.
        changes.genre?.let { put("TCON", if (it.startsWith("(")) "($it" else it) }
        changes.year?.let { put(if (version == 4) "TDRC" else "TYER", if (it > 0) "$it" else "", "TYER", "TDRC") }
        changes.track?.let { put("TRCK", if (it > 0) numbered(text(tag, "TRCK"), it) else "") }
        changes.disc?.let { put("TPOS", if (it > 0) numbered(text(tag, "TPOS"), it) else "") }
        // A first 2.x tag takes over from the ID3v1 whatever this edit does not say.
        if (tag.version == 0 && v1 != null) carried(v1, replaced, added)

        val frames = ArrayList<Frame>()
        var pictureWritten = false
        val cover = changes.cover?.let {
            val head = concat(listOf(byteArrayOf(0), it.mime.toByteArray(Charsets.ISO_8859_1), byteArrayOf(0, FRONT_COVER.toByte(), 0)))
            Frame("APIC", 0, head + it.bytes)
        }
        for (frame in tag.frames) {
            when {
                frame.id in replaced -> Unit
                frame.id == "APIC" && cover != null && picture(tag, frame)?.type.let { it == FRONT_COVER || it == OTHER_PICTURE } -> {
                    if (!pictureWritten) frames += cover
                    pictureWritten = true
                }
                else -> frames += frame
            }
        }
        frames += added
        if (cover != null && !pictureWritten) frames += cover

        val body = ByteArrayOutputStream()
        for (frame in frames) {
            var flags = frame.flags
            var data = frame.body
            // A 2.4 tag flagged as unsynchronised says so of every frame, the new ones included.
            if (tag.unsync && version == 4 && (frame === cover || added.any { it === frame })) {
                flags = flags or V4_UNSYNC
                data = unsynchronise(data)
            }
            body.write(frame.id.toByteArray(Charsets.ISO_8859_1))
            body.write(if (version == 4) toSyncsafe(data.size) else be32(data.size.toLong()))
            body.write(flags ushr 8)
            body.write(flags)
            body.write(data)
        }
        val content = body.toByteArray()

        val room = tag.region - HEADER
        val inPlace = tag.version != 0 && content.size <= room
        val size = if (inPlace) room.toInt() else content.size + FRESH_PADDING
        if (size >= 1 shl 28) throw UnsupportedFile("tag too large")
        val out = ByteArrayOutputStream(size + HEADER)
        out.write("ID3".toByteArray())
        out.write(version)
        out.write(0)
        out.write(if (tag.unsync) UNSYNC else 0)
        out.write(toSyncsafe(size))
        out.write(content)
        out.write(ByteArray(size - content.size))

        val splices = ArrayList<Splice>()
        splices += Splice(0, tag.region, out.toByteArray())
        if (v1 != null) splices += Splice(bytes.length - V1, bytes.length, updated(v1, changes))
        return EditPlan(splices, inPlace)
    }

    /** The ID3v1 tag at the end of the file, or null. */
    private fun v1(bytes: Bytes, after: Long): ByteArray? {
        if (bytes.length - after < V1) return null
        val tag = bytes.read(bytes.length - V1, V1)
        return tag.takeIf { it[0] == 'T'.code.toByte() && it[1] == 'A'.code.toByte() && it[2] == 'G'.code.toByte() }
    }

    private fun v1Text(tag: ByteArray, at: Int, length: Int): String? =
        String(tag, at, length, Charsets.ISO_8859_1).substringBefore('\u0000').trimEnd().takeIf { it.isNotEmpty() }

    /** The track number of a 1.1 tag, which takes the last two bytes of the comment. */
    private fun v1Track(tag: ByteArray): Int? = tag.u(126).takeIf { tag[125].toInt() == 0 && it > 0 }

    private fun carried(v1: ByteArray, replaced: Set<String>, added: MutableList<Frame>) {
        fun carry(id: String, value: String?) {
            if (value != null && id !in replaced) added += textFrame(3, id, value)
        }
        carry("TIT2", v1Text(v1, 3, 30))
        carry("TPE1", v1Text(v1, 33, 30))
        carry("TALB", v1Text(v1, 63, 30))
        carry("TYER", v1Text(v1, 93, 4))
        carry("TRCK", v1Track(v1)?.toString())
        carry("TCON", GENRES.getOrNull(v1.u(127)))
        v1Text(v1, 97, if (v1[125].toInt() == 0) 28 else 30)?.let {
            added += Frame("COMM", 0, byteArrayOf(0) + "eng".toByteArray() + byteArrayOf(0) + it.toByteArray(Charsets.ISO_8859_1))
        }
    }

    private fun updated(old: ByteArray, changes: TagChanges): ByteArray {
        val tag = old.copyOf()
        fun put(value: String?, at: Int, length: Int) {
            if (value == null) return
            tag.fill(0, at, at + length)
            value.toByteArray(Charsets.ISO_8859_1).copyInto(tag, at, 0, minOf(length, value.length))
        }
        put(changes.title, 3, 30)
        put(changes.artist, 33, 30)
        put(changes.album, 63, 30)
        put(changes.year?.let { if (it > 0) "$it" else "" }, 93, 4)
        // Only where the tag already has the 1.1 layout or the two bytes are free: a long comment is not cut for it.
        val track = changes.track
        if (track != null && (tag[125].toInt() == 0)) tag[126] = (if (track in 1..255) track else 0).toByte()
        changes.genre?.let { genre ->
            val index = GENRES.indexOfFirst { it.equals(genre, ignoreCase = true) }
            tag[127] = (if (index >= 0) index else 0xFF).toByte()
        }
        return tag
    }

    /** "(17)", "17", "(17)Rock" and "((literal" as a name. */
    private fun genreName(value: String?): String? {
        if (value == null) return null
        if (value.startsWith("((")) return value.substring(1)
        val bracketed = Regex("""^\((\d{1,3})\)(.*)$""").find(value)
        if (bracketed != null) {
            val (number, rest) = bracketed.destructured
            return rest.ifEmpty { GENRES.getOrNull(number.toInt()) ?: value }
        }
        return value.toIntOrNull()?.let { GENRES.getOrNull(it) } ?: value
    }

    fun read(bytes: Bytes): ReadTags {
        val tag = parse(bytes)
        if (tag.version == 0) {
            val v1 = v1(bytes, 0) ?: return ReadTags()
            return ReadTags(
                title = v1Text(v1, 3, 30),
                artist = v1Text(v1, 33, 30),
                album = v1Text(v1, 63, 30),
                genre = GENRES.getOrNull(v1.u(127)),
                year = leadingNumber(v1Text(v1, 93, 4)),
                track = v1Track(v1),
            )
        }
        val pictures = tag.frames.filter { it.id == "APIC" }.mapNotNull { picture(tag, it) }
        return ReadTags(
            title = text(tag, "TIT2"),
            artist = text(tag, "TPE1"),
            album = text(tag, "TALB"),
            albumArtist = text(tag, "TPE2"),
            genre = genreName(text(tag, "TCON")),
            year = leadingNumber(text(tag, "TDRC") ?: text(tag, "TYER")),
            track = leadingNumber(text(tag, "TRCK")),
            disc = leadingNumber(text(tag, "TPOS")),
            cover = (pictures.firstOrNull { it.type == FRONT_COVER } ?: pictures.firstOrNull())?.data,
        )
    }

    /** ID3v1's numbered genres, with the Winamp additions. */
    private val GENRES = (
        "Blues|Classic Rock|Country|Dance|Disco|Funk|Grunge|Hip-Hop|Jazz|Metal|New Age|Oldies|Other|Pop|R&B|Rap|" +
            "Reggae|Rock|Techno|Industrial|Alternative|Ska|Death Metal|Pranks|Soundtrack|Euro-Techno|Ambient|" +
            "Trip-Hop|Vocal|Jazz+Funk|Fusion|Trance|Classical|Instrumental|Acid|House|Game|Sound Clip|Gospel|Noise|" +
            "AlternRock|Bass|Soul|Punk|Space|Meditative|Instrumental Pop|Instrumental Rock|Ethnic|Gothic|Darkwave|" +
            "Techno-Industrial|Electronic|Pop-Folk|Eurodance|Dream|Southern Rock|Comedy|Cult|Gangsta|Top 40|" +
            "Christian Rap|Pop/Funk|Jungle|Native American|Cabaret|New Wave|Psychadelic|Rave|Showtunes|Trailer|" +
            "Lo-Fi|Tribal|Acid Punk|Acid Jazz|Polka|Retro|Musical|Rock & Roll|Hard Rock|Folk|Folk-Rock|" +
            "National Folk|Swing|Fast Fusion|Bebob|Latin|Revival|Celtic|Bluegrass|Avantgarde|Gothic Rock|" +
            "Progressive Rock|Psychedelic Rock|Symphonic Rock|Slow Rock|Big Band|Chorus|Easy Listening|Acoustic|" +
            "Humour|Speech|Chanson|Opera|Chamber Music|Sonata|Symphony|Booty Bass|Primus|Porn Groove|Satire|" +
            "Slow Jam|Club|Tango|Samba|Folklore|Ballad|Power Ballad|Rhythmic Soul|Freestyle|Duet|Punk Rock|" +
            "Drum Solo|A capella|Euro-House|Dance Hall"
        ).split('|')
}
