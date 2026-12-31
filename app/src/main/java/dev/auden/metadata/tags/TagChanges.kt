package dev.auden.metadata.tags

import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * What to change in a file's tags. Null leaves a field as the file has it; an empty text or a zero number
 * removes it.
 */
class TagChanges(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val cover: Cover? = null,
) {
    class Cover(val bytes: ByteArray, val mime: String = "image/jpeg")

    val isEmpty: Boolean
        get() = title == null && artist == null && album == null && albumArtist == null && genre == null &&
            year == null && track == null && disc == null && cover == null
}

/** What a file's own tags say, for checking that a rewrite says what it was meant to. */
data class ReadTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val cover: ByteArray? = null,
)

/** This file cannot be rewritten without risking it, so it is left alone. */
class UnsupportedFile(message: String) : Exception(message)

/** Replace the bytes of the source from [start] up to [end] with [bytes]. */
class Splice(val start: Long, val end: Long, val bytes: ByteArray)

/**
 * A rewrite as the changes to the original: everything outside [splices] is copied as it is, so the audio and
 * whatever the editor does not understand cannot be altered by it.
 *
 * @property audioInPlace every byte of audio stays at its offset, so a player reading the file can go on.
 */
class EditPlan(val splices: List<Splice>, val audioInPlace: Boolean) {

    /** Writes [source] with the splices applied to [out]. */
    fun apply(source: File, out: OutputStream) {
        RandomAccessFile(source, "r").use { input ->
            val buffer = ByteArray(64 * 1024)
            var at = 0L
            fun copyUpTo(end: Long) {
                input.seek(at)
                while (at < end) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), end - at).toInt())
                    if (read < 0) throw UnsupportedFile("the file ended early")
                    out.write(buffer, 0, read)
                    at += read
                }
            }
            for (splice in splices.sortedBy { it.start }) {
                require(splice.start >= at && splice.end >= splice.start) { "overlapping splices" }
                copyUpTo(splice.start)
                out.write(splice.bytes)
                at = splice.end
            }
            copyUpTo(input.length())
        }
        out.flush()
    }
}

/** Random access to a file or to a piece of it held in memory. */
internal interface Bytes {
    val length: Long
    fun read(at: Long, count: Int): ByteArray
}

internal class FileBytes(private val file: RandomAccessFile) : Bytes {
    override val length: Long = file.length()
    override fun read(at: Long, count: Int): ByteArray {
        if (at < 0 || count < 0 || at + count > length) throw UnsupportedFile("a length points past the file")
        val out = ByteArray(count)
        file.seek(at)
        file.readFully(out)
        return out
    }
}

internal class ChannelBytes(private val channel: FileChannel) : Bytes {
    override val length: Long = channel.size()
    override fun read(at: Long, count: Int): ByteArray {
        if (at < 0 || count < 0 || at + count > length) throw UnsupportedFile("a length points past the file")
        val out = ByteBuffer.allocate(count)
        while (out.hasRemaining()) {
            if (channel.read(out, at + out.position()) < 0) throw UnsupportedFile("the file ended early")
        }
        return out.array()
    }
}

internal class ArrayBytes(private val array: ByteArray) : Bytes {
    override val length: Long get() = array.size.toLong()
    override fun read(at: Long, count: Int): ByteArray {
        if (at < 0 || count < 0 || at + count > array.size) throw UnsupportedFile("a length points past its parent")
        return array.copyOfRange(at.toInt(), at.toInt() + count)
    }
}

internal fun ByteArray.u(at: Int): Int = this[at].toInt() and 0xFF

internal fun be32(value: Long): ByteArray = ByteArray(4) { (value ushr (8 * (3 - it))).toByte() }

internal fun be64(value: Long): ByteArray = ByteArray(8) { (value ushr (8 * (7 - it))).toByte() }

internal fun ByteArray.beLong(at: Int, width: Int): Long {
    var value = 0L
    for (i in 0 until width) value = (value shl 8) or u(at + i).toLong()
    return value
}

internal fun concat(parts: List<ByteArray>): ByteArray {
    val out = ByteArray(parts.sumOf { it.size })
    var at = 0
    for (part in parts) {
        part.copyInto(out, at)
        at += part.size
    }
    return out
}

/** The leading number of "3", "3/12" or "2004-05-01", or null. */
internal fun leadingNumber(text: String?): Int? =
    text?.trim()?.takeWhile { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 }
