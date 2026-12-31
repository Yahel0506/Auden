package com.music.bitchord.data.local

/** The name a title, an album or an artist is sorted by. */
object LocalSortNames {
    /** Set from the reading rules. */
    @Volatile var ignoreArticles = false

    // Only articles that are hardly ever a word of their own: not "a", "an" or "die".
    private val ARTICLE = Regex("""^(?:the|el|la|los|las|le|les|il|lo|gli|os)\s+(?=\S)""", RegexOption.IGNORE_CASE)

    fun of(name: String): String = if (ignoreArticles) name.replaceFirst(ARTICLE, "") else name
}
