package dev.auden.connect.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAnnouncementTest {
    private fun may(
        phone: Boolean = true,
        seen: Boolean = false,
        complete: Boolean = true,
        onboarded: Boolean = false,
        busy: Boolean = false,
    ) = mayAnnounceDesktop(phone, seen, complete, onboarded, busy)

    @Test
    fun comesUpOnAPhoneThatUpdated() = assertTrue(may())

    @Test
    fun waitsBehindEverythingElse() {
        assertFalse(may(phone = false))
        assertFalse(may(seen = true))
        assertFalse(may(complete = false))
        assertFalse(may(onboarded = true))
        assertFalse(may(busy = true))
    }
}
