package com.music.bitchord.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkPaletteTest {
    @Test
    fun grayscaleDoesNotAcquireTheDefaultRedHue() {
        assertEquals(0f, adaptedArtworkSaturation(0f, minimum = 0.20f, maximum = 0.62f), 0f)
        assertEquals(0f, adaptedArtworkSaturation(0f, minimum = 0.55f, maximum = 1f), 0f)
    }

    @Test
    fun nearlyNeutralArtworkKeepsItsSubtleSaturation() {
        assertEquals(0.08f, adaptedArtworkSaturation(0.08f, minimum = 0.20f, maximum = 0.62f), 0f)
    }

    @Test
    fun genuinelyChromaticArtworkIsStillStrengthenedAndCapped() {
        assertEquals(0.55f, adaptedArtworkSaturation(0.25f, minimum = 0.55f, maximum = 1f), 0f)
        assertEquals(0.62f, adaptedArtworkSaturation(0.90f, minimum = 0.20f, maximum = 0.62f), 0f)
    }

    private fun contrast(a: Int, b: Int): Float {
        val (x, y) = relativeLuminance(a) to relativeLuminance(b)
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    private fun veiled(behind: Int, page: Int, alpha: Float): Int = listOf(16, 8, 0).fold(0) { out, shift ->
        val from = (behind shr shift) and 0xFF
        out or ((from + (((page shr shift) and 0xFF) - from) * alpha).toInt() shl shift)
    }

    @Test
    fun aCoverThatIsReadAsItIsGetsNoVeil() {
        assertEquals(0f, veilNeeded(behind = 0xF0F0F0, page = 0xE8E8E8, ink = 0x424242), 0f)
        assertEquals(0f, veilNeeded(behind = 0x101010, page = 0x212121, ink = 0xD6D6D6), 0f)
    }

    @Test
    fun theVeilLeavesTheTextReadableOnTheWorstCovers() {
        for ((page, ink) in listOf(0xE8E8E8 to 0x424242, 0x212121 to 0xD6D6D6)) {
            for (behind in listOf(0x000000, 0xFFFFFF, 0xFF0000, 0xFFE000, 0x0020A0, 0x808080)) {
                val alpha = veilNeeded(behind, page, ink)
                assert(contrast(veiled(behind, page, alpha), ink) >= 4.5f) { "%06X on %06X".format(behind, page) }
                assert(alpha < 0.8f) { "nothing left of %06X: $alpha".format(behind) }
            }
        }
    }
}
