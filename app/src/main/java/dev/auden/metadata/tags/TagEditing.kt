package dev.auden.metadata.tags

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * Edits the tags of the listener's own files. Which formats can be edited is its own question: MP3 is here, though
 * what downloads carry (`MediaTagger`) never includes it.
 */
object TagEditing {

    private val EXTENSIONS = setOf("mp3", "flac", "m4a", "webm")

    fun handles(extension: String): Boolean = extension.lowercase() in EXTENSIONS

    /** How to rewrite [file] so that it says [changes]; throws [UnsupportedFile] when that is not safe. */
    fun plan(file: File, extension: String, changes: TagChanges): EditPlan = RandomAccessFile(file, "r").use { raf ->
        val bytes = FileBytes(raf)
        when (extension.lowercase()) {
            "mp3" -> Mp3Editor.plan(bytes, changes)
            "flac" -> FlacEditor.plan(bytes, changes)
            "m4a" -> Mp4Editor.plan(bytes, changes)
            "webm" -> WebmEditor.plan(bytes, changes)
            else -> throw UnsupportedFile("no tagger for .$extension")
        }
    }

    fun read(file: File, extension: String): ReadTags =
        RandomAccessFile(file, "r").use { read(FileBytes(it), extension) }

    /** As the other [read], for a file the app only has open. */
    fun read(channel: FileChannel, extension: String): ReadTags = read(ChannelBytes(channel), extension)

    private fun read(bytes: Bytes, extension: String): ReadTags =
        when (extension.lowercase()) {
            "mp3" -> Mp3Editor.read(bytes)
            "flac" -> FlacEditor.read(bytes)
            "m4a" -> Mp4Editor.read(bytes)
            "webm" -> WebmEditor.read(bytes)
            else -> throw UnsupportedFile("no tagger for .$extension")
        }

    /** Whether [written], read back from a rewritten file, says everything [changes] asked for. */
    fun says(written: ReadTags, changes: TagChanges): Boolean {
        fun text(asked: String?, found: String?) = asked == null || found.orEmpty() == asked
        fun number(asked: Int?, found: Int?) = asked == null || (found ?: 0) == asked
        return text(changes.title, written.title) && text(changes.artist, written.artist) &&
            text(changes.album, written.album) && text(changes.albumArtist, written.albumArtist) &&
            text(changes.genre, written.genre) && number(changes.year, written.year) &&
            number(changes.track, written.track) && number(changes.disc, written.disc) &&
            (changes.cover == null || written.cover?.contentEquals(changes.cover.bytes) == true)
    }
}
