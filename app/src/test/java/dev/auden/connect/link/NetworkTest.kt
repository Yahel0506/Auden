package dev.auden.connect.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkTest {
    private fun member(id: String, t: Long = 5, inside: Boolean = true, name: String = id, nt: Long = 1, by: String = id) =
        Member(id, "android", inside, Stamp(t, by), "04" + "ab".repeat(64), name, Stamp(nt, by))

    private fun net(vararg members: Member, room: NetRoom? = NetRoom("a".repeat(32), Stamp(1, "a"))) =
        members.fold(Network(room, emptyMap())) { all, m -> all.with(m) }

    @Test
    fun beingInAndTheNameAreMergedApart() {
        val renamed = net(member("a"), member("b")).renamed("b", "Tablet", 20, "a")
        val removed = net(member("a"), member("b")).without("b", 30, "c")
        val merged = renamed.merge(removed)
        assertEquals("Tablet", merged["b"]!!.name)
        assertFalse(merged["b"]!!.inside)
        assertEquals(merged, removed.merge(renamed))
        assertEquals(merged, merged.merge(renamed).merge(removed))
    }

    @Test
    fun theGreaterIdWinsATie() {
        val x = net(member("a", nt = 7, name = "From a", by = "a"))
        val y = net(member("a", nt = 7, name = "From z", by = "z"))
        assertEquals("From z", x.merge(y)["a"]!!.name)
        assertEquals("From z", y.merge(x)["a"]!!.name)
    }

    @Test
    fun aChangeIsLaterThanWhatItChanges_whateverTheClock() {
        val ahead = net(member("a", nt = 1_000, name = "Old"))
        assertEquals("New", ahead.merge(ahead.renamed("a", "New", 10, "b"))["a"]!!.name)
        assertTrue(ahead.without("a", 1, "b")["a"]!!.at.t > ahead["a"]!!.at.t)
    }

    @Test
    fun theRoomFollowsWhoeverWent() {
        val here = net(member("a"), member("b"))
        assertFalse(here.needsRoom)
        val gone = here.without("b", 40, "a")
        assertTrue(gone.needsRoom)
        val moved = gone.movedTo("b".repeat(32), 1, "a")
        assertFalse(moved.needsRoom)
        assertEquals("b".repeat(32), here.merge(moved).room!!.id)
    }

    @Test
    fun isReadBackAsItWasWritten_andSkipsWhatItCannotRead() {
        val net = net(member("a"), member("b", inside = false).copy(pub = null))
        assertEquals(net, Network.read(net.toJson()))
        val odd = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"v":1,"room":{"id":"nope","t":1,"d":"a"},"dev":[{"id":"x"},7,
               {"id":"c","plat":"pc","in":true,"t":3,"d":"c","pub":"05","name":" Desk ","nt":1,"nd":"c","more":1}]}""",
        ) as kotlinx.serialization.json.JsonObject
        val read = Network.read(odd)
        assertNull(read.room)
        assertEquals(listOf("c"), read.members.keys.toList())
        assertEquals("Desk", read["c"]!!.name)
        assertNull(read["c"]!!.pub)
    }

    @Test
    fun onlyTheLastToGoAreRemembered() {
        var net = net(member("me"))
        for (i in 1..80) net = net.with(member("x%02d".format(i), t = i.toLong(), inside = false))
        assertEquals(65, net.members.size)
        assertTrue("x80" in net.members && "me" in net.members && "x16" !in net.members)
    }
}
