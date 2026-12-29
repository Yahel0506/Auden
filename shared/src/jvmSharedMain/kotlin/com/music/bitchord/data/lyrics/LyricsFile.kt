package com.music.bitchord.data.lyrics

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * A lyrics file from outside the app: the one the listener picked for a song, or one lying beside the song on disk.
 *
 * What a file is gets decided by what it holds, not by its name: an `.lrc` with word stamps, a `.txt` that is an LRC and an
 * `.xml` that is a TTML are all common. Read here are TTML, LRC and its word-timed form, SRT, WebVTT, SubStation (`.ass`)
 * and plain text; what has no timing is kept as plain lines, as every provider's plain lyrics are.
 */
object LyricsFile {
    /** Names worth opening, richest first: between two files for the same song, the earlier one here is read. */
    val EXTENSIONS: List<String> = listOf("ttml", "xml", "elrc", "lrc", "ass", "ssa", "vtt", "srt", "txt")

    /** Past this it is not a lyrics file, whatever it is called. */
    const val MAX_BYTES: Int = 2 * 1024 * 1024

    /** The lyrics in [bytes], filed under [source]; null when there are none this reads. */
    fun parse(bytes: ByteArray, source: LyricsSource = LyricsSource.OWN_FILE): LyricsArtifact? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        return parse(decode(bytes) ?: return null, source)
    }

    fun parse(text: String, source: LyricsSource = LyricsSource.OWN_FILE): LyricsArtifact? {
        val content = text.replace("\r\n", "\n").replace('\r', '\n').trim()
        val head = content.take(HEAD_CHARS)
        if (TTML_ROOT.containsMatchIn(head)) return read(content, LyricsArtifactFormat.TTML, source)
        // Another markup, or a player's own project file: none of it is words to sing.
        if (head.startsWith("<") || head.startsWith("{")) return null
        cues(content)?.let { return plainOrTimed(it, source) }
        val lrc = withOffset(content)
        val named = VOICES.containsMatchIn(lrc)
        // The two readers of LRC know different things: one where the last word of a line ends, the other who sings it.
        if (!named) read(lrc, LyricsArtifactFormat.ENHANCED_LRC, source)?.let { return it }
        LrcLib.parseLrc(lrc).takeIf { lines -> lines.any { it.text.isNotBlank() } }
            ?.let { return read(lrc, LyricsArtifactFormat.LRC, source) }
        return plainOrTimed(
            content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !ID_TAG.matches(it) }.map { LyricLine(0L, it) }.toList(),
            source,
        )
    }

    /** UTF-8 or UTF-16 by their marks, UTF-8 where the bytes are valid as such, else Windows' Latin; null for a binary file. */
    fun decode(bytes: ByteArray): String? {
        val text = when {
            bytes.startsWith(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> strictUtf8(bytes) ?: String(bytes, Charset.forName("windows-1252"))
        }
        return text.takeUnless { t -> t.any { it.code < 0x20 && it != '\n' && it != '\r' && it != '\t' && it != '\u000C' } }
    }

    private fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun read(content: String, format: LyricsArtifactFormat, source: LyricsSource): LyricsArtifact? =
        LyricsRepository.offline(content, format, source)?.artifact?.takeIf { a -> a.lines.any { it.text.isNotBlank() } }

    /** Lines read off a form the app keeps nothing in: kept as LRC. */
    private fun plainOrTimed(lines: List<LyricLine>, source: LyricsSource): LyricsArtifact? {
        if (lines.none { it.text.isNotBlank() }) return null
        return read(LyricsSerializer.toLrc(lines), LyricsArtifactFormat.LRC, source)
    }

    /** The lines of a subtitle file, or null when [content] is not one. */
    private fun cues(content: String): List<LyricLine>? {
        val found = if (content.contains("Dialogue:")) subStation(content) else subRip(content)
        if (found.isEmpty()) return null
        val sorted = found.sortedBy { it.start }
        return sorted.flatMapIndexed { i, cue ->
            val next = sorted.getOrNull(i + 1)?.start
            // Where nothing is on screen nothing is sung: the reader keeps it as a break when it is long enough.
            val rest = if (next == null || next > cue.end) listOf(LyricLine(cue.end, "")) else emptyList()
            listOf(LyricLine(cue.start, cue.text)) + rest
        }
    }

    private class Cue(val start: Long, val end: Long, val text: String)

    /** SRT and WebVTT: a line of two times, and the words under it until a blank one. */
    private fun subRip(content: String): List<Cue> {
        val lines = content.lines()
        val out = ArrayList<Cue>()
        var i = 0
        while (i < lines.size) {
            val times = CUE_TIMES.find(lines[i++]) ?: continue
            val words = ArrayList<String>()
            while (i < lines.size && lines[i].isNotBlank()) words += lines[i++].replace(MARKUP, "").trim()
            val text = EnhancedLrc.decodeEntities(words.filter { it.isNotEmpty() }.joinToString(" "))
            if (text.isNotEmpty()) out += Cue(ms(times.groupValues, 1), ms(times.groupValues, 5), text)
        }
        return out
    }

    private fun subStation(content: String): List<Cue> = content.lineSequence().mapNotNull { line ->
        // Layer, start, end, style, name, three margins, effect, and the words, commas and all.
        val fields = line.trim().takeIf { it.startsWith("Dialogue:") }?.substringAfter(':')?.split(',', limit = 10)
        if (fields == null || fields.size < 10) return@mapNotNull null
        val start = CLOCK.matchEntire(fields[1].trim())?.groupValues ?: return@mapNotNull null
        val end = CLOCK.matchEntire(fields[2].trim())?.groupValues ?: return@mapNotNull null
        val text = fields[9].replace(OVERRIDES, "").replace("\\N", " ").replace("\\n", " ").replace("\\h", " ").trim()
        if (text.isEmpty()) null else Cue(ms(start, 1), ms(end, 1), text)
    }.toList()

    /** Hours, minutes, seconds and fraction, from group [at] on. */
    private fun ms(groups: List<String>, at: Int): Long =
        (groups[at].toLongOrNull() ?: 0L) * 3_600_000 + groups[at + 1].toLong() * 60_000 + groups[at + 2].toLong() * 1_000 +
            groups[at + 3].padEnd(3, '0').take(3).toLong()

    /** `[offset:+500]` moves every line that many milliseconds earlier: written into the stamps, as nothing after this reads it. */
    private fun withOffset(lrc: String): String {
        val tag = OFFSET.find(lrc) ?: return lrc
        val offset = tag.groupValues[1].toLongOrNull()?.takeIf { it != 0L } ?: return lrc
        return lrc.replace(tag.value, "").replace(STAMP) { m ->
            val at = (m.groupValues[2].toLong() * 60_000 + m.groupValues[3].toLong() * 1_000 +
                m.groupValues[4].padEnd(3, '0').take(3).toLong() - offset).coerceAtLeast(0L)
            val inner = LyricsSerializer.stamp(at).drop(1).dropLast(1)
            m.groupValues[1] + inner + m.groupValues[5]
        }
    }

    private fun ByteArray.startsWith(vararg mark: Int): Boolean = size >= mark.size && mark.indices.all { this[it] == mark[it].toByte() }

    private const val HEAD_CHARS = 2_000
    private val TTML_ROOT = Regex("""<(?:\w+:)?tt[\s>]""")
    private val VOICES = Regex("""(?m)^\s*\[\d[^]]*]\s*v\d+\s*:""")
    private val ID_TAG = Regex("""\[[A-Za-z#]+:[^\]]*]""")
    private val OFFSET = Regex("""(?i)\[offset:\s*([+-]?\d{1,7})\s*]""")
    private val STAMP = Regex("""([\[<])(\d{1,3}):(\d{2})(?:[.:](\d{2,3}))?([]>])""")
    private const val TIME = """(?:(\d{1,3}):)?(\d{1,2}):(\d{2})[,.](\d{1,3})"""
    private val CUE_TIMES = Regex("""^\s*$TIME\s*-->\s*$TIME""")
    private val CLOCK = Regex(TIME)
    private val MARKUP = Regex("""<[^>]*>|\{\\[^}]*}""")
    private val OVERRIDES = Regex("""\{[^}]*}""")
}
