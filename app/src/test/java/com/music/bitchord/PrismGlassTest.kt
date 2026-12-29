package com.music.bitchord

import androidx.compose.ui.geometry.Rect
import com.music.bitchord.ui.components.GlassDrops
import com.music.bitchord.ui.components.GlassRole
import com.music.bitchord.ui.components.PrismRecipe
import com.music.bitchord.ui.components.opened
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The glass of 2.4.3, as that version had it at the slider's default. */
class PrismGlassTest {
    private val designed = 0.9f

    @Test
    fun aBarIsAsItWas() {
        val bar = PrismRecipe.of(GlassRole.BAR, dark = true, opacity = designed)
        assertEquals(1.975f, bar.saturation, 0.001f)
        assertEquals(1f, bar.blur, 0.001f)
        assertEquals(9.6f, bar.lensHeight, 0.001f)
        assertEquals(38.4f, bar.lensAmount, 0.001f)
        // 0.68 of film, scaled to 0.612, thickened by 0.27 of what is left, and 0.866 of that in the middle.
        assertEquals(0.717f, bar.film.alpha, 0.004f)
        assertEquals(0.621f, bar.filmMiddle.alpha, 0.004f)
        assertTrue(bar.edgeTint > 0f)
    }

    @Test
    fun aCardAndAMenuAreEvenAndDoNotBend() {
        for (role in listOf(GlassRole.CARD, GlassRole.MENU, GlassRole.CARD_OVER_PLAYER)) {
            val recipe = PrismRecipe.of(role, dark = true, opacity = designed)
            assertEquals(0f, recipe.lensAmount, 0f)
            assertEquals(recipe.film, recipe.filmMiddle)
        }
        assertEquals(0.783f, PrismRecipe.of(GlassRole.CARD, true, designed).film.alpha, 0.004f)
        assertEquals(0.526f, PrismRecipe.of(GlassRole.MENU, true, designed).film.alpha, 0.004f)
        // What is over a Canvas is never the near-solid slab it once was.
        assertTrue(PrismRecipe.of(GlassRole.CARD_OVER_PLAYER, true, designed).film.alpha < 0.7f)
    }

    @Test
    fun theClearerItIsTheMoreItBlurs() {
        fun blur(opacity: Float) = PrismRecipe.of(GlassRole.CARD, true, opacity).blur
        assertTrue(blur(0f) > blur(designed) && blur(designed) > blur(1.5f))
        assertEquals(2.6f, blur(0f) / blur(designed), 0.001f)
    }

    @Test
    fun aMenuGoesFromTheBarsGlassToItsOwnOnlyOutOfABubble() {
        fun drops(side: Float, bubble: Float) = GlassDrops(Rect.Zero, 0f, Rect.Zero, 0f, 0f, side, 300f, bubble)
        assertEquals(0f, opened(drops(46f, 46f)), 0f)
        assertEquals(1f, opened(drops(300f, 46f)), 0f)
        assertEquals("out of a row there is no bubble", 1f, opened(drops(46f, 0f)), 0f)
    }
}
