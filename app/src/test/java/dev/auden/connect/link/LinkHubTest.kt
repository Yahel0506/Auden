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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext

private const val ME = "phone-1"
private const val CODE = "ABCD2345"

/** The phone's side of the conversation against a fake room and a fake library. */
@OptIn(ExperimentalCoroutinesApi::class)
class LinkHubTest {

    private class Wire(val room: String, val listener: ConnectTransportListener) : ConnectTransport {
        val sent = mutableListOf<ClientMessage.Data>()
        var stopped = false

        override fun start() = Unit

        override fun stop() {
            stopped = true
        }

        override fun send(message: ClientMessage): Boolean {
            if (stopped) return false
            sent += message as ClientMessage.Data
            return true
        }

        fun welcome(vararg others: String) {
            listener.onStatus(ConnectStatus.ONLINE)
            listener.onMessage(ServerMessage.Welcome(0, (listOf(ME) + others).map { DeviceEntry(it, it, "pc", true) }))
        }

        suspend fun hears(key: ByteArray, from: String, message: String) {
            val sealed = LinkCrypto.seal(key) { it.write(message.toByteArray()) }!!
            repeat(sealed.count) { listener.onMessage(ServerMessage.Data(0, from, sealed.part(it))) }
        }

        fun said(key: ByteArray): List<JsonObject> {
            val opener = Opener(key)
            return sent.mapNotNull { opener.take(it.data) }
        }
    }

    internal class Memory : LinkStorage {
        private val values = HashMap<String, String>()
        override fun get(key: String) = values[key]
        override fun put(values: Map<String, String?>) {
            values.forEach { (k, v) -> if (v == null) this.values.remove(k) else this.values[k] = v }
        }
    }

    private class Library : LinkLibrary {
        var forgets = 0
        var answer: (SyncRecords) -> SyncExchange = { SyncExchange(emptyMap(), emptyMap()) }
        val exchanged = mutableListOf<SyncRecords>()

        /** What was asked of the library about who has what, in order. */
        val calls = mutableListOf<String>()
        var twins: SyncRecords = emptyMap()
        var offset = 0L
        var notReady = 0
        override suspend fun exchange(incoming: SyncRecords, plays: Boolean, from: String?): SyncExchange {
            check(notReady-- <= 0) { "not ready" }
            exchanged += incoming
            return answer(incoming)
        }
        override suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>?) {
            calls += "told ${c.wire} $peer ${versions?.map { it.id } ?: "all"}"
        }
        override suspend fun has(c: SyncCollection, records: List<SyncRecord>) = records.map { SyncVersion(it.id, it.t, it.d) }
        override suspend fun setPeers(ids: Set<String>) { calls += "peers ${ids.sorted()}" }
        override suspend fun joined(id: String) { calls += "joined $id" }
        override suspend fun mergeTwins(): SyncExchange {
            calls += "merge"
            return SyncExchange(twins, emptyMap())
        }
        override suspend fun digest() = SyncCollection.entries.associateWith { "mine" }
        override suspend fun indexOf(c: SyncCollection) = emptyList<SyncVersion>()
        override suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>) = emptyList<SyncRecord>()
        override suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>) = false
        override suspend fun forget() { forgets++ }
        override fun setServerOffset(ms: Long) { offset = ms }
        override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        override val restored = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    }

    private inner class Rig(
        private val test: TestScope,
        links: List<StoredLink>,
        val memory: Memory = Memory(),
        val library: Library = Library(),
    ) {
        val store = LinkStore(memory).also { it.links = links }
        val wires = mutableListOf<Wire>()
        val devices = MutableStateFlow<List<LinkedDevice>>(emptyList())
        val room = MutableStateFlow<String?>(null)
        var enabled = false
        var backup: String? = """{"app":"auden"}"""
        val hub = LinkHub(
            scope = test.backgroundScope,
            openStore = { store },
            library = library,
            transports = ConnectTransportFactory { id, _, listener -> Wire(id, listener).also { wires += it } },
            device = { ConnectDevice(ME, "Pixel", "android") },
            backup = { out -> out.write((backup ?: throw IOException("no")).toByteArray()) },
            enableConnect = { enabled = true },
            devices = devices,
            syncEnabled = MutableStateFlow(true),
            playbackRoom = room,
            work = EmptyCoroutineContext,
            nowMs = { 1_000_000_000L + test.testScheduler.currentTime },
        )

        /** The open channel of [link]. */
        fun wire(link: StoredLink) = wires.last { it.room == LinkCrypto.linkChannel(link.secret).room }

        fun key(link: StoredLink) = LinkCrypto.linkChannel(link.secret).key

        suspend fun hears(link: StoredLink, message: String, from: String = link.id) {
            wire(link).hears(key(link), from, message)
            test.runCurrent()
        }

        fun said(link: StoredLink) = wire(link).said(key(link))

        fun kinds(link: StoredLink) = said(link).map { it.text("k") }

        /** Both there, each having said it syncs; what was sent doing so is forgotten. */
        suspend fun together(vararg links: StoredLink) {
            hub.setActive(true)
            test.runCurrent()
            links.forEach { wire(it).welcome(it.id) }
            test.runCurrent()
            links.forEach { hears(it, """{"k":"hi","v":2,"name":"${it.name}","sync":true}""") }
            links.forEach { wire(it).sent.clear() }
        }
    }

    private val one = StoredLink("ab".repeat(32), "pc-1", "Desk")
    private val two = StoredLink("cd".repeat(32), "pc-2", "Laptop")

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    private fun TestScope.rig(vararg links: StoredLink) = Rig(this, links.toList()).also { runCurrent() }

    // ---- Pairing ----------------------------------------------------------------------------

    @Test
    fun pairs_forgetsBeforeAFirstLink_andOpensTheChannel() = runTest {
        val rig = rig()
        // Before linking: worked out on a real thread, it lets the virtual clock run past the hub's wait.
        val channel = LinkCrypto.pairChannel(CODE)
        rig.hub.setActive(true)
        val result = async { rig.hub.link("abcd-2345") }
        runCurrent()
        val meeting = rig.wires.single()
        assertEquals(channel.room, meeting.room)
        meeting.welcome("pc-1")
        runCurrent()

        val pair = meeting.said(channel.key).single()
        assertEquals("pair", pair.text("k"))
        assertEquals(ME, pair["device"]!!.jsonObject.text("id"))
        assertTrue(Regex("[0-9a-f]{64}").matches(pair.text("key")!!))

        meeting.hears(channel.key, "pc-1", """{"k":"paired","device":{"id":"pc-1","name":"Desk"}}""")
        runCurrent()

        assertEquals(LinkResult.Linked("Desk"), result.await())
        assertEquals(listOf(StoredLink(pair.text("key")!!, "pc-1", "Desk")), rig.store.links)
        assertEquals(1, rig.library.forgets)
        assertTrue(rig.enabled)
        assertTrue(meeting.stopped)
        assertEquals(pair.text("room"), rig.room.value)
        assertEquals(LinkCrypto.linkChannel(pair.text("key")!!).room, rig.wires.last().room)
    }

    @Test
    fun sayWhyPairingFailed_andCloseTheSocket() = runTest {
        val rig = rig()
        val channel = LinkCrypto.pairChannel(CODE)
        fun failed(reason: LinkFailure) = LinkResult.Failed(reason)

        assertEquals(failed(LinkFailure.BAD_CODE), rig.hub.link("nope"))

        val offline = async { rig.hub.link(CODE) }
        runCurrent()
        advanceTimeBy(LinkHub.CONNECT_MS + 1)
        assertEquals(failed(LinkFailure.OFFLINE), offline.await())

        val nobody = async { rig.hub.link(CODE) }
        runCurrent()
        rig.wires.last().welcome()
        assertEquals(failed(LinkFailure.NOT_FOUND), nobody.await())

        val silent = async { rig.hub.link(CODE) }
        runCurrent()
        rig.wires.last().welcome("pc-1")
        runCurrent()
        // Someone else in the room answering is not an answer.
        rig.wires.last().hears(channel.key, "pc-9", """{"k":"paired","device":{"id":"pc-9","name":"Other"}}""")
        runCurrent()
        advanceTimeBy(LinkHub.ANSWER_MS + 1)
        assertEquals(failed(LinkFailure.NO_ANSWER), silent.await())

        val old = async { rig.hub.link(CODE) }
        runCurrent()
        rig.wires.last().welcome("pc-1")
        runCurrent()
        rig.wires.last().listener.onMessage(ServerMessage.Error("bad_message"))
        assertEquals(failed(LinkFailure.UNSUPPORTED), old.await())

        val cancelled = async { rig.hub.link(CODE) }
        runCurrent()
        cancelled.cancel()
        runCurrent()

        assertTrue(rig.wires.all { it.stopped })
        assertTrue(rig.store.links.isEmpty())
    }

    @Test
    fun refusesAnEighthComputer() = runTest {
        val rig = rig(*Array(LinkManager.MAX_DEVICES - 1) { StoredLink("$it".repeat(64), "pc-$it", "PC $it") })
        val result = async { rig.hub.link(CODE) }
        runCurrent()
        rig.wires.last().welcome("pc-new")
        assertEquals(LinkResult.Failed(LinkFailure.TOO_MANY), result.await())
        assertTrue(rig.wires.last().stopped)
    }

    // ---- Linked -----------------------------------------------------------------------------

    @Test
    fun greetsAComputerThatAppears_andComparesWhenItGreetsBack() = runTest {
        val rig = rig(one)
        rig.hub.setActive(true)
        runCurrent()
        rig.wire(one).welcome(one.id)
        runCurrent()
        val hi = rig.said(one).single()
        assertEquals("hi", hi.text("k"))
        assertEquals("true", hi.text("sync"))
        assertEquals(rig.store.network?.room?.id, hi.text("room"))
        assertTrue(rig.devices.value.single().online)

        rig.hears(one, """{"k":"hi","v":2,"name":"Renamed","sync":true}""")

        assertEquals(listOf("hi", "digest"), rig.kinds(one))
        assertEquals("Renamed", rig.devices.value.single().name)

        rig.wire(one).listener.onStatus(ConnectStatus.CONNECTING)
        runCurrent()
        assertTrue(!rig.devices.value.single().online)
    }

    @Test
    fun passesAPutOnToTheOtherComputers() = runTest {
        val rig = rig(one, two)
        rig.together(one, two)
        rig.library.answer = { incoming ->
            if (incoming.isEmpty()) {
                SyncExchange(emptyMap(), emptyMap())
            } else {
                SyncExchange(
                    changed = mapOf(SyncCollection.LIST to listOf(SyncRecord("mine", 3, ME, null))),
                    accepted = incoming,
                )
            }
        }

        rig.hears(one, """{"k":"put","c":"item","r":[["theirs",2,"pc-1",null]]}""")

        // The sender hears first that this phone has it.
        assertEquals(listOf("ack", "put"), rig.kinds(one))
        fun puts(link: StoredLink) = rig.said(link).filter { it.text("k") == "put" }.associate { it.text("c") to it["r"]!!.jsonArray.map { row -> row.jsonArray[0].jsonPrimitive.content } }
        assertEquals(mapOf("list" to listOf("mine")), puts(one))
        assertEquals(mapOf("list" to listOf("mine"), "item" to listOf("theirs")), puts(two))
    }

    @Test
    fun ignoresWhatAnUnknownSenderSays() = runTest {
        val rig = rig(one)
        rig.together(one)
        val exchanges = rig.library.exchanged.size

        rig.hears(one, """{"k":"unlink"}""", from = "stranger")
        rig.hears(one, """{"k":"put","c":"list","r":[["x",1,"d",null]]}""", from = "stranger")

        assertEquals(exchanges, rig.library.exchanged.size)
        assertEquals(listOf(one), rig.store.links)
        assertTrue(rig.wire(one).sent.isEmpty())
    }

    @Test
    fun unlinkingTellsThatOne_makesANewRoom_andTellsTheRest() = runTest {
        val rig = rig(one, two)
        rig.together(one, two)
        val before = rig.room.value
        val gone = rig.wire(one)

        rig.hub.remove(one.id)
        runCurrent()
        advanceTimeBy(LinkHub.GOODBYE_MS)

        assertEquals("unlink", gone.said(rig.key(one)).single().text("k"))
        assertTrue(gone.stopped)
        assertNotEquals(before, rig.room.value)
        assertEquals(rig.room.value, rig.said(two).single().text("room"))
        assertEquals(listOf("pc-2"), rig.devices.value.map { it.id })
        assertEquals(0, rig.library.forgets)
    }

    @Test
    fun beingUnlinkedByTheLastOneForgets() = runTest {
        val rig = rig(one)
        rig.together(one)
        val gone = rig.wire(one)

        rig.hears(one, """{"k":"unlink"}""")

        assertTrue(gone.sent.isEmpty())
        assertTrue(gone.stopped)
        assertTrue(rig.store.links.isEmpty())
        assertNull(rig.room.value)
        assertEquals(1, rig.library.forgets)
    }

    @Test
    fun answersASetupWithTheBackup_orSaysItCannot() = runTest {
        val rig = rig(one)
        rig.together(one)

        rig.hears(one, """{"k":"setup.get"}""")
        assertEquals(Json.parseToJsonElement("""{"k":"setup","file":{"app":"auden"}}"""), rig.said(one).single())

        rig.backup = null
        rig.wire(one).sent.clear()
        rig.hears(one, """{"k":"setup.get"}""")
        assertEquals("setup.no", rig.said(one).single().text("k"))
    }

    // ---- What is synced, and with whom -------------------------------------------------------

    @Test
    fun aComputerWithAnotherFormatGetsNothingAndConfirmsNothing() = runTest {
        val rig = rig(one)
        rig.hub.setActive(true)
        runCurrent()
        rig.wire(one).welcome(one.id)
        runCurrent()
        rig.wire(one).sent.clear()
        rig.library.calls.clear()

        rig.hears(one, """{"k":"hi","v":1,"name":"Desk","sync":true}""")
        assertTrue(rig.wire(one).sent.isEmpty())
        val looks = rig.library.exchanged.size
        for (kind in listOf("digest", "index", "put", "ack")) rig.hears(one, """{"k":"$kind","c":"list","r":[["x",1,"d",null]]}""")

        assertEquals(looks, rig.library.exchanged.size)
        assertEquals(emptyList<String>(), rig.library.calls)
        // Asked once, spaced, to say what it is.
        assertEquals(listOf("hi"), rig.kinds(one))
        assertEquals("2", rig.said(one).single().text("v"))
    }

    @Test
    fun aDigestOfAComputerNotHeardFromIsDroppedUntilItsHi() = runTest {
        val rig = rig(one)
        rig.hub.setActive(true)
        runCurrent()
        rig.wire(one).welcome(one.id)
        runCurrent()
        rig.wire(one).sent.clear()

        rig.hears(one, """{"k":"digest","c":{}}""")
        assertEquals(listOf("hi"), rig.kinds(one))

        rig.hears(one, """{"k":"hi","v":2,"name":"Desk","sync":true}""")
        assertTrue("digest" in rig.kinds(one))
    }

    @Test
    fun equalDigestsAndIndexesConfirm_andAcksDo() = runTest {
        val rig = rig(one)
        rig.together(one)
        rig.library.calls.clear()

        rig.hears(one, """{"k":"digest","c":{"list":"mine","detail":"other","item":"mine","artist":"mine","play":"mine"}}""")
        rig.hears(one, """{"k":"index","c":"item","r":[["a",1,"pc-1"]]}""")
        rig.hears(one, """{"k":"ack","c":"list","r":[["p",2,"pc-1"]]}""")

        assertEquals(
            listOf("told list pc-1 all", "told item pc-1 all", "told artist pc-1 all", "told play pc-1 all", "told item pc-1 [a]", "told list pc-1 [p]"),
            rig.library.calls,
        )
        assertEquals("detail", rig.said(one).first().text("c"))
    }

    @Test
    fun looksWhileNothingIsOpen_andWithSyncOffToo() = runTest {
        val rig = rig(one)
        // The one look of a process that starts with a computer linked.
        assertEquals(1, rig.library.exchanged.size)
        assertTrue(rig.wires.isEmpty())

        rig.library.changes.emit(Unit)
        advanceTimeBy(LinkHub.LOOK_MS + 1)
        assertEquals(2, rig.library.exchanged.size)

        rig.hub.setSyncEnabled(false)
        runCurrent()
        rig.library.changes.emit(Unit)
        advanceTimeBy(LinkHub.LOOK_MS + 1)
        assertEquals("a change made with syncing off is dated then", 3, rig.library.exchanged.size)
        advanceTimeBy(LinkHub.PLAYS_MS * 2)
        assertEquals("the listening waits", 3, rig.library.exchanged.size)

        rig.hub.setSyncEnabled(true)
        runCurrent()
        assertEquals(4, rig.library.exchanged.size)
    }

    @Test
    fun withSyncOffAChangeIsNotToldToAnyone() = runTest {
        val rig = rig(one)
        rig.together(one)
        rig.hub.setSyncEnabled(false)
        runCurrent()
        val before = rig.library.exchanged.size
        val told = rig.kinds(one).size
        rig.library.answer = { SyncExchange(mapOf(SyncCollection.ITEM to listOf(SyncRecord("p1\nv:a", 5, "phone", JsonObject(emptyMap())))), emptyMap()) }
        rig.library.changes.emit(Unit)
        advanceTimeBy(LinkHub.LOOK_MS + 1)
        assertEquals(before + 1, rig.library.exchanged.size)
        assertEquals(told, rig.kinds(one).size)
    }

    @Test
    fun theFirstLookIsTakenAgainWhileTheStoresAreNotReady() = runTest {
        val library = Library().also { it.notReady = 2 }
        val rig = Rig(this, listOf(one), library = library)
        runCurrent()
        assertEquals(0, library.exchanged.size)
        advanceTimeBy(60_000)
        assertEquals(1, rig.library.exchanged.size)
    }

    @Test
    fun withNobodyLinkedTheLibraryIsLeftAlone() = runTest {
        val rig = rig()
        rig.library.changes.emit(Unit)
        advanceTimeBy(LinkHub.PLAYS_MS * 2)
        assertEquals(0, rig.library.exchanged.size)
        assertEquals(emptyList<String>(), rig.library.calls)
    }

    @Test
    fun linkingTellsWhoIsLinkedThenWhoJoined_andUnlinkingWhoIsLeft() = runTest {
        val rig = rig(one, two)
        assertEquals(listOf("peers [pc-1, pc-2]"), rig.library.calls)
        rig.library.calls.clear()
        rig.hub.remove(two.id)
        runCurrent()
        assertEquals(listOf("peers [pc-1]"), rig.library.calls)

        rig.library.calls.clear()
        val channel = LinkCrypto.pairChannel(CODE)
        val result = async { rig.hub.link(CODE) }
        runCurrent()
        rig.wires.last().welcome("pc-3")
        runCurrent()
        rig.wires.last().hears(channel.key, "pc-3", """{"k":"paired","device":{"id":"pc-3","name":"New"}}""")
        runCurrent()
        result.await()
        assertEquals(listOf("peers [pc-1, pc-3]", "joined pc-3"), rig.library.calls)
    }

    @Test
    fun theServersClockOutlivesTheProcess() = runTest {
        val rig = rig(one)
        rig.hub.setActive(true)
        runCurrent()
        rig.wire(one).welcome(one.id)
        runCurrent()
        val offset = rig.library.offset
        assertNotEquals(0L, offset)

        val again = Rig(this, listOf(one), memory = rig.memory)
        runCurrent()
        assertEquals(offset, again.library.offset)
    }

    @Test
    fun copiesAreMadeOneOnceThingsAreQuiet() = runTest {
        val rig = rig(one, two)
        rig.together(one, two)
        rig.library.calls.clear()
        rig.library.twins = mapOf(SyncCollection.LIST to listOf(SyncRecord("gone", 3, ME, null)))

        rig.hears(one, """{"k":"put","c":"list","r":[["a",2,"pc-1",null]]}""")
        advanceTimeBy(LinkHub.MERGE_MS - 1_000)
        rig.hears(two, """{"k":"put","c":"item","r":[["a\nv:x",2,"pc-2",null]]}""")
        advanceTimeBy(LinkHub.MERGE_MS - 1_000)
        assertTrue("merge" !in rig.library.calls)
        advanceTimeBy(1_001)

        assertEquals(1, rig.library.calls.count { it == "merge" })
        assertTrue("put" in rig.kinds(one) && "put" in rig.kinds(two))
    }

    // ---- Versions before networks -----------------------------------------------------------

    @Test
    fun linksOfTheVersionBeforeBecomeANetworkWithTheirRoomAndSecrets() = runTest {
        val memory = Memory().apply { put(mapOf("room" to "9".repeat(32))) }
        val rig = Rig(this, listOf(one, two), memory).also { runCurrent() }
        assertEquals("9".repeat(32), rig.room.value)
        assertEquals(listOf("Desk", "Laptop"), rig.devices.value.map { it.name })
        assertNull(rig.store.network!!["pc-1"]!!.pub)
        assertEquals(listOf(one, two), rig.store.links)
        rig.hub.setActive(true)
        runCurrent()
        assertEquals(setOf(one, two).map { LinkCrypto.linkChannel(it.secret).room }.toSet(), rig.wires.map { it.room }.toSet())
    }

    @Test
    fun anOldComputerIsNamedByItsNetwork_untilItCallsItselfSomethingElse() = runTest {
        val rig = rig(one)
        rig.together(one)
        rig.hub.rename("pc-1", "Sala")
        runCurrent()
        rig.hears(one, """{"k":"hi","v":2,"name":"Desk","sync":true}""")
        assertEquals("Sala", rig.devices.value.single().name)
        rig.hears(one, """{"k":"hi","v":2,"name":"Torre","sync":true}""")
        assertEquals("Torre", rig.devices.value.single().name)
        assertTrue("net" !in rig.kinds(one))
    }

    @Test
    fun anOldPhoneReadsTheCode_andItsRoomIsTheNetworks() = runTest {
        val rig = rig()
        rig.hub.setActive(true)
        var code: String? = null
        val shown = async { rig.hub.show { if (it != null) code = it } }
        runCurrent()
        rig.wires.single().welcome()
        runCurrent()
        val meeting = rig.wires.single()
        val key = LinkCrypto.pairChannel(code!!, EmptyCoroutineContext).key
        val secret = "ef".repeat(32)
        meeting.hears(key, "old", """{"k":"pair","key":"$secret","room":"${"7".repeat(32)}","device":{"id":"old","name":"Moto"}}""")
        runCurrent()
        advanceTimeBy(2_000)
        assertEquals("paired", meeting.said(key).single().text("k"))
        assertEquals(LinkResult.Linked("Moto"), shown.await())
        assertEquals("7".repeat(32), rig.room.value)
        // It unlinks a computer of its own and moves: the network goes along.
        val old = StoredLink(secret, "old", "Moto")
        rig.wire(old).welcome("old")
        runCurrent()
        rig.hears(old, """{"k":"hi","v":2,"name":"Moto","sync":true,"room":"${"8".repeat(32)}"}""")
        assertEquals("8".repeat(32), rig.room.value)
    }
}
