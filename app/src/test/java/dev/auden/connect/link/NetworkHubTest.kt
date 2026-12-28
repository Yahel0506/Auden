package dev.auden.connect.link

import com.music.bitchord.data.connect.ClientMessage
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectStatus
import com.music.bitchord.data.connect.ConnectTransport
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.ConnectTransportListener
import com.music.bitchord.data.connect.DeviceEntry
import com.music.bitchord.data.connect.ServerMessage
import dev.auden.sync.SyncCollection
import dev.auden.sync.SyncExchange
import dev.auden.sync.SyncRecord
import dev.auden.sync.SyncRecords
import dev.auden.sync.SyncVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

/** Several devices, each a [LinkHub] of its own, over a server that only passes on what it is sent. */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkHubTest {

    private class Server {
        val rooms = HashMap<String, MutableList<Socket>>()

        inner class Socket(val room: String, val device: ConnectDevice, val listener: ConnectTransportListener) : ConnectTransport {
            private val others get() = rooms[room].orEmpty().filter { it !== this }

            override fun start() {
                val here = rooms.getOrPut(room) { mutableListOf() }
                here += this
                listener.onStatus(ConnectStatus.ONLINE)
                val entries = here.map { DeviceEntry(it.device.deviceId, it.device.name, it.device.platform, true) }
                listener.onMessage(ServerMessage.Welcome(0, entries))
                others.forEach { it.listener.onMessage(ServerMessage.Devices(0, entries)) }
            }

            override fun stop() {
                if (rooms[room]?.remove(this) != true) return
                val entries = others.map { DeviceEntry(it.device.deviceId, it.device.name, it.device.platform, true) }
                others.forEach { it.listener.onMessage(ServerMessage.Devices(0, entries)) }
            }

            override fun send(message: ClientMessage): Boolean {
                val data = message as ClientMessage.Data
                if (rooms[room]?.contains(this) != true) return false
                others.filter { it.device.deviceId == data.to }.forEach { it.listener.onMessage(ServerMessage.Data(0, device.deviceId, data.data)) }
                return true
            }
        }
    }

    private class NoLibrary : LinkLibrary {
        val joined = mutableListOf<String>()
        var forgets = 0
        override suspend fun exchange(incoming: SyncRecords, plays: Boolean, from: String?) = SyncExchange(emptyMap(), emptyMap())
        override suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>?) = Unit
        override suspend fun has(c: SyncCollection, records: List<SyncRecord>) = emptyList<SyncVersion>()
        override suspend fun setPeers(ids: Set<String>) = Unit
        override suspend fun joined(id: String) { joined += id }
        override suspend fun mergeTwins() = SyncExchange(emptyMap(), emptyMap())
        override suspend fun digest() = SyncCollection.entries.associateWith { "same" }
        override suspend fun indexOf(c: SyncCollection) = emptyList<SyncVersion>()
        override suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>) = emptyList<SyncRecord>()
        override suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>) = false
        override suspend fun forget() { forgets++ }
        override fun setServerOffset(ms: Long) = Unit
        override val changes = MutableSharedFlow<Unit>()
        override val restored = MutableSharedFlow<Unit>()
    }

    private inner class Device(val test: TestScope, server: Server, val id: String, model: String, platform: String = "android") {
        val store = LinkStore(LinkHubTest.Memory())
        val library = NoLibrary()
        val devices = MutableStateFlow<List<LinkedDevice>>(emptyList())
        val room = MutableStateFlow<String?>(null)
        val name = MutableStateFlow<String?>(null)
        val hub = LinkHub(
            scope = CoroutineScope(test.backgroundScope.coroutineContext + Job(test.backgroundScope.coroutineContext[Job])),
            openStore = { store },
            library = library,
            transports = ConnectTransportFactory { id, device, listener -> server.Socket(id, device, listener) },
            device = { ConnectDevice(id, model, platform) },
            backup = { },
            enableConnect = { },
            devices = devices,
            syncEnabled = MutableStateFlow(true),
            playbackRoom = room,
            ownName = name,
            work = EmptyCoroutineContext,
            nowMs = { 1_000_000_000L + test.testScheduler.currentTime },
        )

        fun on() { hub.setActive(true); test.runCurrent() }
        fun off() { hub.setActive(false); test.runCurrent() }

        /** Everyone else, by name, with those who are away in brackets. */
        val sees get() = devices.value.map { if (it.online) it.name else "(${it.name})" }.sorted()
    }

    private suspend fun TestScope.link(shows: Device, reads: Device): Pair<LinkResult, LinkResult> {
        var code: String? = null
        val shown = async { shows.hub.show { if (it != null) code = it } }
        runCurrent()
        val read = async { reads.hub.link(code!!) }
        settle()
        return shown.await() to read.await()
    }

    private fun TestScope.settle() {
        advanceTimeBy(3_000)
        runCurrent()
    }

    private suspend fun TestScope.three(): Triple<Device, Device, Device> {
        val server = Server()
        val phone = Device(this, server, "b-phone", "Pixel")
        val tablet = Device(this, server, "c-tablet", "Tab")
        val pc = Device(this, server, "a-pc", "Desk", "pc")
        listOf(phone, tablet, pc).forEach { it.on() }
        assertEquals(LinkResult.Linked("Pixel") to LinkResult.Linked("Tab"), link(shows = tablet, reads = phone))
        assertEquals(LinkResult.Linked("Pixel") to LinkResult.Linked("Desk"), link(shows = pc, reads = phone))
        return Triple(phone, tablet, pc)
    }

    @Test
    fun whoeverIsAddedByOneIsLinkedWithAll() = runTest {
        val (phone, tablet, pc) = three()
        assertEquals(listOf("Desk", "Tab"), phone.sees)
        assertEquals(listOf("Desk", "Pixel"), tablet.sees)
        assertEquals(listOf("Pixel", "Tab"), pc.sees)
        assertEquals(1, setOf(phone.room.value, tablet.room.value, pc.room.value).size)
        assertEquals(1, setOf(phone.store.network, tablet.store.network, pc.store.network).size)
        // The two that never saw each other's code: neither has a secret stored for the other.
        assertEquals(listOf("b-phone"), tablet.store.links.map { it.id })
        assertTrue("a-pc" in tablet.library.joined)
    }

    @Test
    fun anyOfThemRenamesAny_andThoseAwayLearnItLater() = runTest {
        val (phone, tablet, pc) = three()
        phone.off()
        settle()
        assertEquals(listOf("(Pixel)", "Desk"), tablet.sees)
        tablet.hub.rename("b-phone", "  Celular ")
        pc.hub.rename("a-pc", "Escritorio")
        settle()
        assertEquals(listOf("(Celular)", "Tab"), pc.sees)
        assertEquals("Escritorio", pc.name.value)
        phone.on()
        settle()
        assertEquals("Celular", phone.name.value)
        assertEquals(listOf("Escritorio", "Tab"), phone.sees)
    }

    @Test
    fun takingOneOutForgetsItEverywhere_andChangesTheRoom() = runTest {
        val (phone, tablet, pc) = three()
        val before = phone.room.value
        // Taken out by one that did not link it.
        pc.hub.remove("c-tablet")
        settle()
        assertEquals(listOf("Desk"), phone.sees)
        assertEquals(listOf("Pixel"), pc.sees)
        assertEquals(phone.room.value, pc.room.value)
        assertNotEquals(before, phone.room.value)
        assertTrue(tablet.devices.value.isEmpty())
        assertNull(tablet.room.value)
        assertNull(tablet.store.network)
        assertTrue(phone.store.links.none { it.id == "c-tablet" })
    }

    @Test
    fun leavingIsToldToTheRest_whoMoveToAnotherRoomOnce() = runTest {
        val (phone, tablet, pc) = three()
        val before = pc.room.value
        phone.hub.leave()
        settle()
        assertNull(phone.store.network)
        assertEquals(listOf("Tab"), pc.sees)
        assertEquals(listOf("Desk"), tablet.sees)
        assertNotEquals(before, pc.room.value)
        assertEquals(pc.room.value, tablet.room.value)
        assertEquals("a-pc", pc.store.network!!.room!!.at.d)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals("a-pc", tablet.store.network!!.room!!.at.d)
    }

    @Test
    fun oneThatLeftComesBackWithTheNameItHad() = runTest {
        val (phone, tablet, pc) = three()
        tablet.hub.rename("b-phone", "Celular")
        settle()
        phone.hub.leave()
        settle()
        link(shows = phone, reads = pc)
        settle()
        assertEquals(listOf("Desk", "Tab"), phone.sees)
        assertEquals(listOf("Celular", "Desk"), tablet.sees)
        assertEquals("Celular", phone.name.value)
    }

    @Test
    fun theLastTwoPartWhenOneGoes() = runTest {
        val server = Server()
        val phone = Device(this, server, "b", "Pixel").also { it.on() }
        val tablet = Device(this, server, "c", "Tab").also { it.on() }
        link(shows = phone, reads = tablet)
        tablet.hub.leave()
        settle()
        assertTrue(phone.devices.value.isEmpty())
        assertNull(phone.room.value)
        assertNull(phone.store.network)
        assertEquals("Pixel", phone.name.value)
    }

    @Test
    fun twoNetworksBecomeOne() = runTest {
        val server = Server()
        val all = listOf("a" to "A", "b" to "B", "c" to "C", "d" to "D").map { (id, m) -> Device(this, server, id, m).also { it.on() } }
        link(all[0], all[1])
        link(all[2], all[3])
        link(all[3], all[0])
        settle()
        assertEquals(listOf("A", "C", "D"), all[1].sees)
        assertEquals(1, all.map { it.room.value }.toSet().size)
        assertEquals(1, all.map { it.store.network }.toSet().size)
    }

    @Test
    fun aNinthIsTurnedAway() = runTest {
        val server = Server()
        val first = Device(this, server, "d0", "D0").also { it.on() }
        for (i in 1..7) {
            val next = Device(this, server, "d$i", "D$i").also { it.on() }
            assertEquals(LinkResult.Linked("D0") to LinkResult.Linked("D$i"), link(shows = next, reads = first))
        }
        val ninth = Device(this, server, "d8", "D8").also { it.on() }
        assertEquals(LinkResult.Failed(LinkFailure.TOO_MANY), link(shows = first, reads = ninth).second)
        assertEquals(7, first.devices.value.size)
        assertTrue(ninth.devices.value.isEmpty())
    }

    @Test
    fun aCodeRunsOutAndIsFollowedByAnother() = runTest {
        val phone = Device(this, Server(), "b", "Pixel").also { it.on() }
        val codes = mutableListOf<String>()
        val showing = launch { phone.hub.show { if (it != null) codes += it } }
        runCurrent()
        advanceTimeBy(LinkHub.CODE_LASTS_MS + 1)
        runCurrent()
        assertEquals(2, codes.toSet().size)
        showing.cancel()
        runCurrent()
    }
}
