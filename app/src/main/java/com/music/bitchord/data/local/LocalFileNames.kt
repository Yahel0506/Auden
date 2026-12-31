package com.music.bitchord.data.local

/** What a file name such as "03 - Artist - Title" says of a song whose file has no tags. */
data class NamedSong(val title: String, val artist: String?, val track: Int?)

object LocalFileNames {
    // A number is a track number only when something marks it as one: a separator that is not followed by another
    // digit ("3.14" is a title), or a leading zero. "99 Luftballons" and "2Pac" stay whole.
    private val NUMBER = Regex("""^(?:\d-(?=\d\d))?(?:(\d{1,3})\s*[-._)]\s*(?=\D)|(0\d)\s+)""")
    private val SPLIT = Regex("""\s+[-–—]\s+""")

    /** [base] is the file name without its extension. */
    fun parse(base: String): NamedSong {
        // Names saved with underscores for spaces.
        val name = (if (' ' in base) base else base.replace('_', ' ')).trim()
        val number = NUMBER.find(name)?.takeIf { it.range.last < name.lastIndex }
        val track = number?.groupValues?.let { g -> g[1].ifEmpty { g[2] } }?.toIntOrNull()?.takeIf { it > 0 }
        val rest = if (number == null) name else name.substring(number.range.last + 1).trim()
        val parts = rest.split(SPLIT, limit = 2)
        return if (parts.size == 2 && parts.all { it.isNotBlank() }) {
            NamedSong(parts[1].trim(), parts[0].trim(), track)
        } else {
            NamedSong(rest.ifBlank { base }, null, track)
        }
    }
}
