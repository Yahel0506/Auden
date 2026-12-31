package dev.auden.toppicks

import com.music.bitchord.data.model.TopPickKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TopPickPlanTest {
    private fun files(vararg ids: String) = ids.associateWith { "file:///music/$it" }

    private fun plan(
        previous: List<String> = listOf("a", "b"),
        fresh: List<String>? = listOf("b", "c"),
        others: List<List<String>> = emptyList(),
        liked: Set<String> = emptySet(),
        brought: Set<String> = setOf("a", "b"),
        saved: Map<String, String> = files("a", "b"),
        got: Set<String> = emptySet(),
        playing: Set<String> = emptySet(),
        connected: Boolean = true,
    ) = planTopPickSync(previous, fresh, others, liked, brought, saved, got, playing, connected)

    @Test
    fun `new songs are downloaded and those that left are removed`() {
        val plan = plan()
        assertEquals(listOf("b", "c"), plan.edition)
        assertEquals(listOf("c"), plan.download)
        assertEquals(listOf("a"), plan.remove)
    }

    @Test
    fun `a failed or empty build removes nothing and keeps the edition`() {
        for (fresh in listOf(null, emptyList<String>())) {
            val plan = plan(fresh = fresh)
            assertEquals(listOf("a", "b"), plan.edition)
            assertTrue(plan.remove.isEmpty())
            assertTrue(plan.download.isEmpty())
        }
    }

    @Test
    fun `an unknown day still fetches what the current edition is missing`() {
        assertEquals(listOf("b"), plan(fresh = null, saved = files("a")).download)
    }

    @Test
    fun `a song another Top pick or downloaded playlist holds stays`() {
        assertTrue(plan(others = listOf(listOf("a"))).remove.isEmpty())
    }

    @Test
    fun `a liked song stays, named by id or by file`() {
        assertTrue(plan(liked = setOf("a")).remove.isEmpty())
        assertTrue(plan(liked = setOf("file:///music/a")).remove.isEmpty())
    }

    @Test
    fun `what the listener downloaded before the pick is never removed`() {
        // Already saved when the sync looked, so it was never marked as brought.
        val plan = plan(brought = setOf("b"))
        assertTrue(plan.remove.isEmpty())
    }

    @Test
    fun `what the listener asks for after the pick brought it is never removed`() {
        val store = store()
        store.bring(listOf("a", "b"))
        store.claim(listOf("a"), files("a", "b"))
        assertTrue(plan(brought = store.state.brought).remove.isEmpty())
    }

    @Test
    fun `what the listener asked for and never arrived is not the sync's when the pick fetches it`() {
        val store = store()
        store.claim(listOf("a"))
        store.bring(listOf("a", "b"))
        assertEquals(setOf("b"), store.state.brought)
    }

    @Test
    fun `a file that is gone is forgotten, whoever had it`() {
        val store = store()
        store.claim(listOf("a"))
        store.forget("a")
        store.bring(listOf("a"))
        assertEquals(setOf("a"), store.state.brought)
    }

    @Test
    fun `asking for the other id of the same file claims it too`() {
        val store = store()
        store.bring(listOf("video"))
        store.claim(listOf("catalogue"), mapOf("video" to "file:///one", "catalogue" to "file:///one"))
        assertTrue(store.state.brought.isEmpty())
    }

    @Test
    fun `a file held under its other id stays`() {
        val saved = mapOf("a" to "file:///one", "x" to "file:///one", "b" to "file:///music/b")
        assertTrue(plan(others = listOf(listOf("x")), saved = saved).remove.isEmpty())
    }

    @Test
    fun `a sync cut short resumes with what is missing`() {
        val edition = listOf("a", "b", "c", "d")
        val plan = plan(previous = edition, fresh = edition, saved = files("a", "b"))
        assertEquals(listOf("c", "d"), plan.download)
        assertTrue(plan.remove.isEmpty())
    }

    @Test
    fun `a download the listener deleted is not fetched again while it stays in the list`() {
        val first = plan(previous = listOf("a"), fresh = listOf("a"), saved = files("a"))
        val after = plan(previous = listOf("a"), fresh = listOf("a"), saved = emptyMap(), got = first.got)
        assertTrue(after.download.isEmpty())
        // Once it has left the list and comes back, it is new again.
        val gone = plan(previous = listOf("a"), fresh = listOf("z"), saved = emptyMap(), got = after.got)
        assertEquals(listOf("a"), plan(previous = listOf("z"), fresh = listOf("a"), saved = emptyMap(), got = gone.got).download)
    }

    @Test
    fun `removing the pick's download applies the same count`() {
        val removed = unneededDownloads(
            brought = setOf("a", "b", "c", "d"),
            saved = files("a", "b", "c", "d", "mine"),
            lists = listOf(listOf("a")),
            liked = setOf("b"),
            playing = setOf("c"),
        )
        assertEquals(listOf("d"), removed)
    }

    @Test
    fun `a song playing now waits until it is not`() {
        assertTrue(plan(playing = setOf("a")).remove.isEmpty())
        assertEquals(listOf("a"), plan().remove)
    }

    @Test
    fun `offline or in Local nothing is fetched or removed`() {
        // Local's lists are made of what is here only: that must not wipe a synced download.
        val plan = plan(fresh = listOf("local"), connected = false)
        assertEquals(listOf("a", "b"), plan.edition)
        assertTrue(plan.download.isEmpty())
        assertTrue(plan.remove.isEmpty())
    }

    @Test
    fun `after everything was deleted there is nothing to remove`() {
        assertTrue(plan(saved = emptyMap()).remove.isEmpty())
        val store = store()
        store.bring(listOf("a"))
        store.put("local:mix:loop", TopPickStore.Pick(TopPickKind.IN_LOOP))
        store.clear()
        assertEquals(TopPickStore.State(), store.state)
    }

    @Test
    fun `what the sync brought outlives the process and a damaged file removes nothing`() {
        val file = folder.newFile()
        TopPickStore.load(file)
        TopPickStore.bring(listOf("a"))
        TopPickStore.load(file)
        assertEquals(setOf("a"), TopPickStore.state.brought)
        file.writeText("not json")
        TopPickStore.load(file)
        assertTrue(TopPickStore.state.brought.isEmpty())
    }

    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = TopPickStore.apply { load(folder.newFile()) }
}
