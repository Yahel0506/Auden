package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** UiUi's flex, at the sizes the app has: a 44 dp button and the 350 x 62 dp bar. */
class GlassFlexTest {
    private val eps = 0.001f

    @Test
    fun `a button lifts far more than a bar`() {
        val button = FlexTarget.of(44f, 44f, Offset.Zero, Offset.Zero)
        assertEquals(1f + 16f / 44f, button.scaleX, eps)
        assertEquals(button.scaleX, button.scaleY, eps)
        val bar = FlexTarget.of(350f, 62f, Offset.Zero, Offset.Zero)
        assertEquals(1.0404f, bar.scaleX, eps)
        assertEquals(0f, bar.shiftX, eps)
    }

    @Test
    fun `a drag away stretches it along, thins it across and pulls it after`() {
        val lift = 1f + 16f / 44f
        val pulled = FlexTarget.of(44f, 44f, Offset(-100f, 0f), Offset(-20f, 0f))
        assertEquals(lift + 0.0425f, pulled.scaleX, eps)
        assertEquals(lift - 0.0425f, pulled.scaleY, eps)
        assertEquals(-44f * 0.0425f, pulled.shiftX, eps)
    }

    @Test
    fun `a menu does not lift, gives with the pace from where it hangs, and only so far`() {
        fun menu(drag: Offset, pace: Float, hangs: Float) =
            FlexTarget.of(250f, 300f, drag, Offset.Zero, FlexKind.Menu, pace, hangs)
        assertEquals(FlexTarget(1f, 1f, 0f, 0f), menu(Offset.Zero, 0f, 0f))
        assertEquals(1f + 0.25f * 32f / 300f, menu(Offset.Zero, 2000f, 0f).scaleY, eps)
        assertEquals(1f - 0.25f * 32f / 300f, menu(Offset.Zero, 2000f, 1f).scaleY, eps)
        assertTrue(menu(Offset(0f, 5000f), 0f, 0f).scaleY < 1.17f)
    }

    @Test
    fun `the springs get there whatever the frames`() {
        fun run(step: Float, damping: Float): FlexSpring = FlexSpring(1f).apply {
            repeat((0.2f / step + 0.5f).toInt()) { advance(step, 0f, 0.4f, damping) }
        }
        for (damping in listOf(0.375f, 1f)) {
            assertEquals(run(0.1f, damping).value, run(0.005f, damping).value, eps)
            assertEquals(run(0.1f, damping).velocity, run(0.005f, damping).velocity, 0.01f)
        }
        val spring = FlexSpring(1f)
        var lowest = 1f
        repeat(300) {
            spring.advance(0.01f, 0f, 0.4f, 0.375f)
            lowest = minOf(lowest, spring.value)
        }
        assertEquals(-0.28f, lowest, 0.02f)
        assertTrue(spring.restsAt(0f, eps))
    }
}
