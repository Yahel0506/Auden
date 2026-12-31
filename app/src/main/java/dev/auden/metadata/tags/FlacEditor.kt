package dev.auden.metadata.tags

import java.io.ByteArrayOutputStream

/**
 * Edits a FLAC's Vorbis comment and front cover in place of replacing them as the download tagger does: every
 * other comment (ReplayGain, composer, lyrics…), other picture and block stays as it was.
 *
 * The padding block is what keeps the audio where it is: a change that fits in the old metadata region is padded
 * back to its size.
 */
internal object FlacEditor {

    private const val PADDING = 1
    private const val COMMENT = 4
    private const val PICTURE = 6
    private const val MAX_BLOCK = (1 shl 24) - 1
    private const val MAX_REGION = 64L * 1024 * 1024
    private const val FRONT_COVER = 3
    private const val OTHER_PICTURE = 0

    /** Room left for the next edit when this one had to move the audio anyway. */
    private const val FRESH_PADDING = 8 * 1024

    private class Block(val type: Int, val payload: ByteArray)

    private class Metadata(val blocks: List<Block>, val audioStart: Long)

    private fun parse(bytes: Bytes): Metadata {
        if (bytes.length < 4 || String(bytes.read(0, 4), Charsets.US_ASCII) != "fLaC") throw UnsupportedFile("not a FLAC")
        val blocks = ArrayList<Block>()
        var at = 4L
        while (true) {
            val header = bytes.read(at, 4)
            val length = header.beLong(1, 3).toInt()
            blocks += Block(header.u(0) and 0x7F, bytes.read(at + 4, length))
            at += 4 + length
            if (at > MAX_REGION) throw UnsupportedFile("metadata too large")
            if (header.u(0) and 0x80 != 0) break
        }
        if (blocks.first().type != 0) throw UnsupportedFile("no STREAMINFO first")
        if (blocks.count { it.type == COMMENT } > 1) throw UnsupportedFile("two comment blocks")
        return Metadata(blocks, at)
    }

    private class Comments(val vendor: ByteArray, val fields: List<ByteArray>)

    private fun comments(payload: ByteArray): Comments {
        var at = 0
        fun length(): Int {
            if (at + 4 > payload.size) throw UnsupportedFile("broken comment block")
            val value = payload.u(at) or (payload.u(at + 1) shl 8) or (payload.u(at + 2) shl 16) or (payload.u(at + 3) shl 24)
            at += 4
            return value
        }
        fun take(count: Int): ByteArray {
            if (count < 0 || count > payload.size - at) throw UnsupportedFile("broken comment block")
            return payload.copyOfRange(at, at + count).also { at += count }
        }
        val vendor = take(length())
        val count = length()
        if (count < 0 || count > payload.size) throw UnsupportedFile("broken comment block")
        return Comments(vendor, List(count) { take(length()) })
    }

    private fun name(field: ByteArray): String =
        String(field, Charsets.UTF_8).substringBefore('=').uppercase()

    private fun value(field: ByteArray): String = String(field, Charsets.UTF_8).substringAfter('=', "")

    fun plan(bytes: Bytes, changes: TagChanges): EditPlan {
        val metadata = parse(bytes)
        if (changes.isEmpty) return EditPlan(emptyList(), audioInPlace = true)

        val old = metadata.blocks.firstOrNull { it.type == COMMENT }?.let { comments(it.payload) }
        val replaced = HashSet<String>()
        val added = ArrayList<String>()
        fun text(value: String?, field: String, vararg alsoNamed: String) {
            if (value == null) return
            replaced += field
            replaced += alsoNamed
            if (value.isNotEmpty()) added += "$field=$value"
        }
        fun number(value: Int?, field: String, vararg alsoNamed: String) =
            text(value?.let { if (it > 0) it.toString() else "" }, field, *alsoNamed)
        text(changes.title, "TITLE")
        text(changes.artist, "ARTIST")
        text(changes.album, "ALBUM")
        text(changes.albumArtist, "ALBUMARTIST", "ALBUM ARTIST", "ALBUM_ARTIST")
        text(changes.genre, "GENRE")
        number(changes.year, "DATE", "YEAR")
        number(changes.track, "TRACKNUMBER")
        number(changes.disc, "DISCNUMBER")
        // The other way a cover is carried, inside the comments themselves.
        if (changes.cover != null) replaced += listOf("METADATA_BLOCK_PICTURE", "COVERART", "COVERARTMIME")

        val kept = old?.fields.orEmpty().filter { name(it) !in replaced }
        val fields = kept + added.map { it.toByteArray(Charsets.UTF_8) }
        val comment = Block(COMMENT, commentBlock(old?.vendor ?: "Auden".toByteArray(), fields))

        val blocks = ArrayList<Block>()
        var commentWritten = false
        var pictureWritten = false
        val picture = changes.cover?.let { Block(PICTURE, picture(it)) }
        for (block in metadata.blocks) {
            when {
                block.type == PADDING -> Unit
                block.type == COMMENT -> {
                    blocks += comment
                    commentWritten = true
                }
                block.type == PICTURE && picture != null && pictureType(block.payload).let { it == FRONT_COVER || it == OTHER_PICTURE } -> {
                    if (!pictureWritten) blocks += picture
                    pictureWritten = true
                }
                else -> blocks += block
            }
        }
        if (!commentWritten) blocks += comment
        if (picture != null && !pictureWritten) blocks += picture
        if (blocks.any { it.payload.size > MAX_BLOCK }) throw UnsupportedFile("a block is too large")

        val region = metadata.audioStart - 4
        val size = blocks.sumOf { 4L + it.payload.size }
        val spare = region - size - 4
        val inPlace = size == region || spare in 0..MAX_BLOCK.toLong()
        val padding = when {
            size == region -> null
            inPlace -> ByteArray(spare.toInt())
            else -> ByteArray(FRESH_PADDING)
        }
        if (padding != null) blocks += Block(PADDING, padding)

        val out = ByteArrayOutputStream()
        blocks.forEachIndexed { index, block ->
            out.write(if (index == blocks.lastIndex) block.type or 0x80 else block.type)
            out.write(be32(block.payload.size.toLong()), 1, 3)
            out.write(block.payload)
        }
        return EditPlan(listOf(Splice(4, metadata.audioStart, out.toByteArray())), inPlace)
    }

    private fun commentBlock(vendor: ByteArray, fields: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        fun le(value: Int) = repeat(4) { out.write(value ushr (8 * it)) }
        le(vendor.size)
        out.write(vendor)
        le(fields.size)
        for (field in fields) {
            le(field.size)
            out.write(field)
        }
        return out.toByteArray()
    }

    private fun picture(cover: TagChanges.Cover): ByteArray {
        val mime = cover.mime.toByteArray(Charsets.US_ASCII)
        return concat(
            listOf(
                be32(FRONT_COVER.toLong()), be32(mime.size.toLong()), mime,
                // No description, and dimensions and colours left unstated, which the format allows.
                be32(0), be32(0), be32(0), be32(0), be32(0),
                be32(cover.bytes.size.toLong()), cover.bytes,
            ),
        )
    }

    private fun pictureType(payload: ByteArray): Int =
        if (payload.size < 4) -1 else payload.beLong(0, 4).toInt()

    private fun pictureData(payload: ByteArray): ByteArray? = runCatching {
        var at = 4
        repeat(2) { at += 4 + payload.beLong(at, 4).toInt() }
        at += 16
        val length = payload.beLong(at, 4).toInt()
        payload.copyOfRange(at + 4, at + 4 + length)
    }.getOrNull()

    fun read(bytes: Bytes): ReadTags {
        val metadata = parse(bytes)
        val fields = metadata.blocks.firstOrNull { it.type == COMMENT }?.let { comments(it.payload).fields }.orEmpty()
        fun first(vararg names: String) = fields.firstOrNull { name(it) in names }?.let(::value)
        val pictures = metadata.blocks.filter { it.type == PICTURE }
        val front = pictures.firstOrNull { pictureType(it.payload) == FRONT_COVER } ?: pictures.firstOrNull()
        return ReadTags(
            title = first("TITLE"),
            artist = first("ARTIST"),
            album = first("ALBUM"),
            albumArtist = first("ALBUMARTIST", "ALBUM ARTIST", "ALBUM_ARTIST"),
            genre = first("GENRE"),
            year = leadingNumber(first("DATE", "YEAR")),
            track = leadingNumber(first("TRACKNUMBER")),
            disc = leadingNumber(first("DISCNUMBER")),
            cover = front?.let { pictureData(it.payload) },
        )
    }
}
