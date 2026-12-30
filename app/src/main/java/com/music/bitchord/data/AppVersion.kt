package com.music.bitchord.data

/**
 * A version's name as it is shown. A beta carries its number as a suffix ("2.6.0-beta2", see `bitchordBetaSuffix`), and
 * reads "Beta 2" beside the number it leads up to, so betas of one version can be told apart.
 */
object AppVersion {
    /** The version without its suffix: "2.6.0". */
    fun number(name: String): String = name.substringBefore('-')

    /** "Beta 2" for a beta, "Beta" for one with no number, the suffix as it is for anything else, null on a release. */
    fun beta(name: String): String? {
        val suffix = name.substringAfter('-', "").ifBlank { return null }
        val beta = Regex("(?i)beta[.-]?(\\d*)").matchEntire(suffix) ?: return suffix
        return "Beta ${beta.groupValues[1]}".trim()
    }

    /** Both in a line: "2.6.0 Beta 2". */
    fun label(name: String): String = listOfNotNull(number(name), beta(name)).joinToString(" ")
}
