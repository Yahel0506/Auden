package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** UiUi's regular glass, at the sizes the app has: a bar (62 dp) and a card (160 dp and up). */
class GlassMaterialTest {
    private val eps = 0.001f

    @Test
    fun `a bar is clear, with no bleed`() {
        val bar = GlassMaterial.resolve(62f, dark = true, tint = 0.5f)
        assertEquals(-31f, bar.innerAmount, eps)
        assertEquals(15.5f, bar.innerHeight, eps)
        assertEquals(16f, bar.outerAmount, eps)
        assertEquals(0f, bar.blur, eps)
        assertEquals(0f, bar.bleedOpacity, eps)
        assertEquals(0.6f, bar.maxLuminance, eps)
        assertEquals(0.04f, bar.shadowOpacity, eps)
        assertEquals(16f, bar.margin, eps)
    }

    @Test
    fun `a card is deep and dim`() {
        val card = GlassMaterial.resolve(200f, dark = true, tint = 0.5f)
        assertEquals(-60f, card.innerAmount, eps)
        assertEquals(20f, card.innerHeight, eps)
        assertEquals(0.35f, card.maxLuminance, eps)
        assertEquals(0.8f, card.bleedOpacity, eps)
        assertEquals(70f, card.margin, eps)
        assertEquals(24f, card.shadowRadius, eps)
    }

    @Test
    fun `the slider's default is the standard tint`() {
        assertEquals(0f, GlassMaterial.tintOf(0f), eps)
        assertEquals(0.5f, GlassMaterial.tintOf(0.9f), eps)
        assertEquals(1f, GlassMaterial.tintOf(1.5f), eps)
        assertEquals(0.2f, GlassMaterial.resolve(62f, dark = false, tint = 0.5f).filmOpacity, eps)
        assertEquals(0.5f, GlassMaterial.resolve(62f, dark = false, tint = 1f).filmOpacity, eps)
    }

    @Test
    fun `the colour transfer puts black and white where it says`() {
        val rows = glassColorMatrix(white = 1.03f, black = 0.4f, saturation = 1.2f)
        for (row in rows) {
            assertEquals(0.4f, row[3], eps)
            assertEquals(1.03f, row[0] + row[1] + row[2] + row[3], eps)
        }
    }
}
