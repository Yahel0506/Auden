package dev.auden.ytmusic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountMergeTest {
    private val now = 10_000_000L
    private fun plan(was: Baseline?, here: Set<String>, there: Set<String>, at: Long = now) = AccountMerge.plan(was, here, there, at)

    @Test fun `the first time only adds`() {
        val p = plan(null, setOf("a", "b"), setOf("b", "c"))
        assertEquals(setOf("c"), p.addHere)
        assertEquals(setOf("a"), p.addThere)
        assertTrue(p.removeHere.isEmpty() && p.removeThere.isEmpty())
        assertEquals(setOf("b"), p.base.both)
    }

    @Test fun `what one side lost, the other loses`() {
        val p = plan(Baseline(setOf("a", "b", "c")), setOf("a", "b"), setOf("b", "c"))
        assertEquals(setOf("a"), p.removeHere)
        assertEquals(setOf("c"), p.removeThere)
        assertTrue(p.addHere.isEmpty() && p.addThere.isEmpty())
        // Not taken out there yet: if that fails, it is tried again rather than brought back.
        val again = plan(p.base, setOf("b"), setOf("b", "c"))
        assertEquals(setOf("c"), again.removeThere)
        assertTrue(again.addHere.isEmpty())
    }

    @Test fun `what was just sent and is not listed yet is not a removal`() {
        val base = AccountMerge.sent(Baseline(setOf("a")), "b", now)
        val p = plan(base, setOf("a", "b"), setOf("a"))
        assertTrue(p.removeHere.isEmpty() && p.addThere.isEmpty())
        // Seen at last, and then gone: now it is.
        val seen = plan(p.base, setOf("a", "b"), setOf("a", "b"))
        assertEquals(setOf("b"), plan(seen.base, setOf("a", "b"), setOf("a")).removeHere)
    }

    @Test fun `what was just taken out and is still listed does not come back`() {
        val base = AccountMerge.removed(Baseline(setOf("a", "b")), "b", now)
        assertTrue(plan(base, setOf("a"), setOf("a", "b"), now + 1_000).addHere.isEmpty())
        // Liked there again, long after.
        assertEquals(setOf("b"), plan(base, setOf("a"), setOf("a", "b"), now + AccountMerge.STALE_MS).addHere)
        // Liked here again meanwhile: the account is told, whatever it still lists.
        val p = plan(base, setOf("a", "b"), setOf("a", "b"), now + 1_000)
        assertEquals(setOf("b"), p.addThere)
        assertFalse("b" in p.base.both)
    }

    @Test fun `a side that reads empty is filled again, not copied`() {
        val all = (1..30).map { "$it" }.toSet()
        val account = plan(Baseline(all), all, emptySet())
        assertTrue(account.removeHere.isEmpty())
        assertEquals(all, account.addThere)
        val library = plan(Baseline(all), emptySet(), all)
        assertTrue(library.removeThere.isEmpty())
        assertEquals(all, library.addHere)
        assertTrue(AccountMerge.push(Baseline(all), emptySet()).removeThere.isEmpty())
    }

    @Test fun `a push sends only what changed here`() {
        val p = AccountMerge.push(Baseline(setOf("a", "b"), sent = mapOf("c" to now)), setOf("a", "c", "d"))
        assertEquals(setOf("d"), p.addThere)
        assertEquals(setOf("b"), p.removeThere)
    }

    @Test fun `same name, same songs`() {
        assertTrue(AccountMerge.sameList(setOf("a", "b"), setOf("b", "c", "d")))
        assertTrue(AccountMerge.sameList(emptySet(), setOf("a")))
        assertFalse(AccountMerge.sameList(setOf("a", "b", "c"), setOf("c", "d", "e")))
    }
}
