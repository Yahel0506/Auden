package com.music.bitchord.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppVersionTest {
    @Test
    fun aBetaShowsItsNumber() {
        assertEquals("2.6.0 Beta 1", AppVersion.label("2.6.0-beta1"))
        assertEquals("2.6.0 Beta 10", AppVersion.label("2.6.0-beta10"))
        assertEquals("2.6.0", AppVersion.number("2.6.0-beta2"))
        assertEquals("Beta 2", AppVersion.beta("2.6.0-beta2"))
    }

    @Test
    fun aReleaseShowsOnlyItsNumber() {
        assertEquals("2.6.0", AppVersion.label("2.6.0"))
        assertNull(AppVersion.beta("2.6.0"))
    }

    @Test
    fun anotherSuffixIsKept() {
        assertEquals("Beta", AppVersion.beta("2.6.0-beta"))
        assertEquals("rc1", AppVersion.beta("2.6.0-rc1"))
    }
}
