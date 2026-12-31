package dev.auden.metadata

import com.music.bitchord.data.model.Song

/** What [field] would be filled with from [match], or null when the match does not say. */
fun Song.suggestionFor(field: SongField): String? = when (field) {
    SongField.TITLE -> title
    SongField.ARTIST, SongField.ALBUM_ARTIST -> artist
    SongField.ALBUM -> albumName
    SongField.GENRE -> localGenre
    SongField.YEAR -> null
    SongField.TRACK -> trackNumber?.takeIf { it > 0 }?.toString()
    SongField.DISC -> discNumber?.takeIf { it > 0 }?.toString()
}?.trim()?.takeIf { it.isNotEmpty() }

/**
 * The values to offer under a focused field: each distinct one the matches give, those that start with what is
 * typed first, then those that contain it, then the rest, leaving out what the field already says.
 */
fun fieldSuggestions(matches: List<Song>, field: SongField, typed: String, limit: Int = 5): List<String> {
    val wanted = typed.trim()
    return matches.mapNotNull { it.suggestionFor(field) }
        .distinctBy { it.lowercase() }
        .filter { it != wanted }
        .sortedBy {
            when {
                it.startsWith(wanted, ignoreCase = true) -> 0
                it.contains(wanted, ignoreCase = true) -> 1
                else -> 2
            }
        }
        .take(limit)
}

/** The form filled from everything [match] says; what it does not say stays. */
fun SongForm.filledFrom(match: Song): SongForm =
    SongField.entries.filter { it != SongField.ALBUM_ARTIST }.fold(this) { form, field ->
        match.suggestionFor(field)?.let { form.with(field, it) } ?: form
    }

/** What to ask the sources for, from what is in the fields. */
fun suggestionQuery(form: SongForm): String =
    listOf(form.title, form.artist).map { it.trim() }.filter { it.isNotEmpty() && it != "Unknown Artist" }.joinToString(" ")

/** The match to take whole: the first that is called what the title says, else the first of all. */
fun bestMatch(matches: List<Song>, title: String): Song? =
    matches.firstOrNull { it.title.trim().equals(title.trim(), ignoreCase = true) } ?: matches.firstOrNull()
