package dev.auden

import dev.auden.perf.SlowFrameTally
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlowFrameTallyTest {
    private val tally = SlowFrameTally(slowMs = 50, badMs = 120, everyMs = 10_000)

    @Test
    fun `quick frames and a few slightly slow ones say nothing`() {
        assertNull(tally.add(16, "Home", false, 0))
        repeat(4) { assertNull(tally.add(60, "Home", false, 0)) }
    }

    @Test
    fun `a frozen frame is told at once and the rest wait their turn`() {
        assertEquals("1 slow frames, the worst 300 ms on player", tally.add(300, "player", false, 0))
        assertNull(tally.add(200, "Home", true, 500))
        assertNull(tally.add(90, "Library", false, 900))
        assertEquals("3 slow frames, the worst 200 ms on Home, while filming a cover", tally.add(130, "Library", false, 11_000))
    }
}
