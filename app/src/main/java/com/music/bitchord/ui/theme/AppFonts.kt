package com.music.bitchord.ui.theme

import android.content.Context
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.R
import com.music.bitchord.data.settings.CustomFonts

/**
 * The faces the app can be set in. [id] is what is saved, so it never changes; [label] is the face's own name,
 * not translated. [SYSTEM] has none: it is named in the app's language.
 */
enum class BuiltInFont(val id: String, val label: String?) {
    SYSTEM("system", null),
    INTER("inter", "Inter"),
    GOOGLE_SANS("google_sans", "Google Sans"),
    GOOGLE_SANS_FLEX("google_sans_flex", "Sans Flex"),
    OUTFIT("outfit", "Outfit"),
    PLUS_JAKARTA("plus_jakarta_sans", "Plus Jakarta Sans"),
    PLAYFAIR("playfair_display", "Playfair Display"),
    POPPINS("poppins", "Poppins"),
    SPACE_MONO("space_mono", "Space Mono"),
}

/** The weights the app asks for, in its type scale and set in place. */
private val SCALE = listOf(FontWeight.W400, FontWeight.W500, FontWeight.W600, FontWeight.W700, FontWeight.W800)

/**
 * The cut each step of [SCALE] draws. Normally one lighter than asked: measured against Apple Music's own screens,
 * every weight came out a cut heavier than the same text there. Regular stays Regular. With [bold] each step draws
 * its own weight, the heavier type the app first shipped with. A FontWeight in this app therefore names the step it
 * sits at in the scale, not the cut it draws.
 */
internal fun cutFor(step: FontWeight, bold: Boolean): Int = when {
    bold -> step.weight
    else -> (step.weight - 100).coerceAtLeast(400)
}

/** The family saved as [id]; an imported font whose file has gone falls back to Inter. */
fun appFontFamily(context: Context, id: String, bold: Boolean): FontFamily {
    if (CustomFonts.isCustom(id)) {
        CustomFonts.family(context, id, bold)?.let { return it }
    }
    return when (BuiltInFont.entries.firstOrNull { it.id == id } ?: BuiltInFont.INTER) {
        BuiltInFont.SYSTEM -> FontFamily.Default
        BuiltInFont.INTER -> static(bold) { cut ->
            when {
                cut >= 800 -> R.font.inter_extrabold
                cut >= 700 -> R.font.inter_bold
                cut >= 600 -> R.font.inter_semibold
                cut >= 500 -> R.font.inter_medium
                else -> R.font.inter_regular
            }
        }
        BuiltInFont.GOOGLE_SANS -> variable(R.font.google_sans, bold)
        BuiltInFont.GOOGLE_SANS_FLEX -> variable(R.font.google_sans_flex, bold)
        BuiltInFont.OUTFIT -> variable(R.font.outfit, bold)
        BuiltInFont.PLUS_JAKARTA -> variable(R.font.plus_jakarta_sans, bold)
        BuiltInFont.PLAYFAIR -> variable(R.font.playfair_display, bold)
        BuiltInFont.POPPINS -> static(bold) { cut ->
            when {
                cut >= 700 -> R.font.poppins_bold
                cut >= 600 -> R.font.poppins_semibold
                cut >= 500 -> R.font.poppins_medium
                else -> R.font.poppins_regular
            }
        }
        BuiltInFont.SPACE_MONO -> static(bold) { cut -> if (cut >= 600) R.font.space_mono_bold else R.font.space_mono_regular }
    }
}

private fun static(bold: Boolean, file: (cut: Int) -> Int) =
    FontFamily(SCALE.map { Font(file(cutFor(it, bold)), it) })

@OptIn(ExperimentalTextApi::class)
private fun variable(file: Int, bold: Boolean) = FontFamily(
    SCALE.map { Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(cutFor(it, bold)))) },
)
