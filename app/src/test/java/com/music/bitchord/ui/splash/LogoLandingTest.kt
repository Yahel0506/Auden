package com.music.bitchord.ui.splash

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class LogoLandingTest {
    private val splash = Rect(0f, 630f, 1080f, 1710f)
    private val clip = Rect(0f, 160f, 1080f, 1240f)

    @Test
    fun `starts exactly on the splash's video`() = assertEquals(splash, LogoLanding.squareAt(0f, splash, clip))

    @Test
    fun `lands on the clip's logo`() {
        val end = LogoLanding.squareAt(1f, splash, clip)
        // The logo is 368 px wide in the splash's 1080 and 217 in the clip's.
        assertEquals(217f, 368f * end.width / 1080f, 0.5f)
        assertEquals(clip.center.x, end.center.x, 0.5f)
        assertEquals(clip.center.y, end.center.y, 0.5f)
    }

    @Test
    fun `follows a clip of another width`() {
        val small = Rect(100f, 0f, 640f, 540f)
        assertEquals(LogoLanding.squareAt(1f, splash, clip).width / 2f, LogoLanding.squareAt(1f, splash, small).width, 0.01f)
    }

    @Test
    fun `flies without turning back and arrives`() {
        val way = (0..90).map { LogoLanding.flown(it / 120f) }
        assertEquals(0f, way.first(), 0f)
        assertEquals(1f, way.last(), 0f)
        way.zipWithNext { a, b -> assert(b >= a) }
    }
}
