package dev.auden.library.folder

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsFile
import com.music.bitchord.data.lyrics.withBackgroundVocals
import dev.auden.library.SongIdentity
import dev.auden.library.io.PlaylistMatcher.Companion.normalize

/** Which of the lyrics files beside a song are its own. */
internal object FolderLyrics {
    fun isLyrics(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in LyricsFile.EXTENSIONS && !name.startsWith(".")

    /** Words a lyrics file's name may carry besides the song's. */
    private val FILLER = setOf(
        "lyrics", "lyric", "letra", "letras", "synced", "sync", "sincronizada", "karaoke", "enhanced", "word", "by",
        "es", "en", "spa", "eng", "track", "pista", "cd", "disc", "disco",
    )

    /**
     * The file among [names] that is the lyrics of the song in the file [audio], called [title] by [artist]: the one named as
     * the audio file; else named as it but for the track number, the case or the punctuation; else one that says the song's
     * title and nothing that could be another song's. Null when none is.
     */
    fun pick(names: List<String>, audio: String, title: String, artist: String): String? {
        val audioStem = audio.substringBeforeLast('.')
        val audioKey = plain(audioStem)
        val songKeys = setOf(plain(withoutNumber(audioStem)), plain(title), SongIdentity.titleKey(title)).filter { it.isNotEmpty() }.toSet()
        val credits = (plain(artist).split(' ') + plain(audioStem).split(' ')).toSet()
        return names.filter(::isLyrics).mapNotNull { name ->
            val stem = name.substringBeforeLast('.')
            val key = plain(stem)
            val bare = plain(withoutNumber(stem))
            val rank = when {
                stem.equals(audioStem, ignoreCase = true) || stem.equals(audio, ignoreCase = true) -> 0
                key.isEmpty() -> return@mapNotNull null
                key == audioKey -> 1
                bare in songKeys -> 2
                songKeys.any { saysOnly(bare, it, credits) } -> 3
                else -> return@mapNotNull null
            }
            Triple(name, rank, LyricsFile.EXTENSIONS.indexOf(name.substringAfterLast('.').lowercase()))
        }.minWithOrNull(compareBy({ it.second }, { it.third }, { it.first.length }))?.first
    }

    /** Whether [key] is [song] with nothing around it but its credits or a word lyrics files carry. */
    private fun saysOnly(key: String, song: String, credits: Set<String>): Boolean {
        val at = " $key ".indexOf(" $song ")
        if (at < 0) return false
        val rest = " $key ".removeRange(at, at + song.length + 1).trim()
        return rest.split(' ').all { it.isEmpty() || it in credits || it in FILLER }
    }

    /** "03 - Song", "1-07. Song" and "03 Song" as "Song". A name that is only a number stays. */
    private fun withoutNumber(stem: String): String = stem.replace(TRACK, "").ifBlank { stem }

    private fun plain(text: String) = normalize(text.replace(BRACKETS, " "))

    private val TRACK = Regex("""^\s*(?:\d{1,2}[-.])?\d{1,3}(?:\s*[-._)]\s*|\s+)(?=\S)""")
    private val BRACKETS = Regex("""[()\[\]]""")

    /** [bytes] as lines to show, or null when they are no lyrics. */
    fun lines(bytes: ByteArray?): List<LyricLine>? = bytes?.let { LyricsFile.parse(it) }?.lines?.withBackgroundVocals()
}
