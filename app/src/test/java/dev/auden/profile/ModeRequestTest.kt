package dev.auden.profile

import dev.auden.profile.MusicProfile.LOCAL
import dev.auden.profile.MusicProfile.STREAMING
import org.junit.Assert.assertEquals
import org.junit.Test

class ModeRequestTest {
    @Test
    fun `asking for the mode already on does nothing`() {
        assertEquals(ModeRequest.NOTHING, modeRequest(STREAMING, shown = STREAMING, running = false))
    }

    @Test
    fun `asking for the other mode starts the change`() {
        assertEquals(ModeRequest.START, modeRequest(LOCAL, shown = STREAMING, running = false))
    }

    @Test
    fun `asking twice for the mode on its way does nothing more`() {
        assertEquals(ModeRequest.NOTHING, modeRequest(LOCAL, shown = LOCAL, running = true))
    }

    @Test
    fun `going back while it is under way turns it around`() {
        assertEquals(ModeRequest.RETARGET, modeRequest(STREAMING, shown = LOCAL, running = true))
    }
}
