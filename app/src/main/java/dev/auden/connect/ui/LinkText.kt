package dev.auden.connect.ui

import dev.auden.connect.link.LinkCode
import java.util.Locale

private const val LINK_PREFIX = "auden://link/"
private const val CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

/** How many characters a link code has. */
internal const val CODE_LENGTH = 8

/** Whether [text] is a link address at all, whatever is written after it. */
internal fun isLinkAddress(text: String): Boolean = text.startsWith(LINK_PREFIX, ignoreCase = true)

/**
 * The code of an `auden://link/<code>` address, or null. Stricter than [LinkCode.parse], which also takes a bare code:
 * a QR or a link from outside has to say it is Auden's before it is listened to.
 */
internal fun codeFromAddress(text: String): String? =
    if (isLinkAddress(text)) LinkCode.parse(LINK_PREFIX + text.substring(LINK_PREFIX.length)) else null

/** The address of [code], as a QR has it. */
internal fun linkAddress(code: String): String = LINK_PREFIX + code

/**
 * What the code field holds after the keyboard said [text]: the whole code when [LinkCode.parse] understands it (a
 * pasted address included), and otherwise what of it can be part of one, so that a half-typed code is kept.
 */
internal fun typedCode(text: String): String =
    LinkCode.parse(text) ?: text.uppercase(Locale.ROOT)
        .mapNotNull { c ->
            when (c) {
                'O' -> '0'
                'I', 'L' -> '1'
                else -> c.takeIf { it in CODE_ALPHABET }
            }
        }
        .joinToString("")
        .take(CODE_LENGTH)
