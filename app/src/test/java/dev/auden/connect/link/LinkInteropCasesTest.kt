package dev.auden.connect.link

import com.music.bitchord.data.connect.ConnectClient
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.ServerMessage
import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.StoredBucket
import com.music.bitchord.data.stats.TrackEntry
import dev.auden.sync.FakeLibrary
import dev.auden.sync.LIKED
import dev.auden.sync.LibraryList
import dev.auden.sync.LibrarySong
import dev.auden.sync.LibrarySync
import dev.auden.sync.MemoryStore
import dev.auden.sync.SongData
import dev.auden.sync.SyncCollection
import dev.auden.sync.SyncRecord
import dev.auden.sync.SyncRecords
import dev.auden.sync.SyncVersion
import dev.auden.sync.pageOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

private const val ME = "phone-interop"
private const val MONTH = "2026-10"

private data class ListView(val title: String, val songs: List<String>, val sourceId: String?)

/** One device's library as the cases look at it; pins by list id on both. */
private data class View(val lists: Map<String, ListView>, val pins: List<String>, val plays: Int)

/**
 * The protocol's cases between the phone's real [LinkHub] and [LibrarySync] and Auden Desktop's own code, through a
 * Connect server on this machine. Opt-in as [LinkInteropTest]; the computers (`cases.test.ts`) do what they are told
 * through files in `AUDEN_INTEROP_DIR`.
 */
abstract class LinkInteropCases {

    private val url = System.getenv("AUDEN_INTEROP_URL").orEmpty()
    private val dir = File(System.getenv("AUDEN_INTEROP_DIR") ?: "build/interop")

    // ---- The phone ----------------------------------------------------------------------------

    private val lib = FakeLibrary()
    private val rows = MemoryStore()
    private var offset = 0L
    private val engine = LibrarySync(lib, rows, ME, { System.currentTimeMillis() + offset })
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    private val library = object : LinkLibrary {
        override suspend fun exchange(incoming: SyncRecords, plays: Boolean, from: String?) = engine.exchange(incoming, plays, from)
        override suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>?) = engine.told(c, peer, versions)
        override suspend fun has(c: SyncCollection, records: List<SyncRecord>) = engine.has(c, records)
        override suspend fun setPeers(ids: Set<String>) = engine.setPeers(ids)
        override suspend fun joined(id: String) = engine.joined(id)
        override suspend fun mergeTwins() = engine.mergeTwins()
        override suspend fun digest() = engine.digest()
        override suspend fun indexOf(c: SyncCollection) = engine.indexOf(c)
        override suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>) = engine.newerThan(c, theirs)
        override suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>) = engine.lacks(c, theirs)
        override suspend fun forget() = engine.forget()
        override fun setServerOffset(ms: Long) {
            offset = ms
        }

        override val changes = this@LinkInteropCases.changes
        override val restored = MutableSharedFlow<Unit>()
    }

    private lateinit var scope: CoroutineScope
    private lateinit var sockets: CoroutineScope
    private lateinit var hub: LinkHub
    private val store = LinkStore(LinkHubTest.Memory())
    private val computers = MutableStateFlow<List<LinkedDevice>>(emptyList())
    private val transports = ConnectTransportFactory { id, device, listener -> ConnectClient(url, id, device, listener, sockets) }

    private val failures = ArrayList<String>()

    /** Computer ids by role. */
    private val ids = LinkedHashMap<String, String>()

    private fun vid(name: String) = name.padEnd(11, '_')

    private fun song(name: String) = LibrarySong(
        "v:${vid(name)}",
        SongData(vid(name), null, null, name, "Artist", null, null, null, null, 225_000L, false),
        System.currentTimeMillis(),
    )

    private fun list(id: String, title: String, songs: List<String>, source: String? = null, kind: String = "PLAYLIST") =
        LibraryList(id, title, 1_700_000_000_000L, source, kind, null, null, songs.map { song(it) })

    private fun row(id: String) = lib.state.lists.firstOrNull { it.id == id }

    private fun put(list: LibraryList) {
        val lists = lib.state.lists.toMutableList()
        val at = lists.indexOfFirst { it.id == list.id }
        if (at < 0) lists.add(list) else lists[at] = list
        lib.state = lib.state.copy(lists = lists)
    }

    private fun add(id: String, name: String) = put(row(id)!!.let { it.copy(songs = it.songs + song(name)) })
    private fun take(id: String, name: String) = put(row(id)!!.let { it.copy(songs = it.songs.filterNot { s -> s.data?.title == name }) })
    private fun rename(id: String, title: String) = put(row(id)!!.copy(title = title))
    private fun drop(id: String) {
        lib.state = lib.state.copy(lists = lib.state.lists.filterNot { it.id == id }, pins = lib.state.pins - pageOf(id))
    }

    private fun pin(vararg id: String) {
        lib.state = lib.state.copy(pins = lib.state.pins + id.map(::pageOf))
    }

    private fun unpin(vararg id: String) {
        lib.state = lib.state.copy(pins = lib.state.pins - id.map(::pageOf).toSet())
    }

    /** Makes [change] and waits for the hub to have noted it, dated, by itself. */
    private suspend fun noted(change: () -> Unit) {
        delay(2)
        val before = System.currentTimeMillis()
        val had = read { rows.load().map { it.k to it.t }.toSet() }
        change()
        changes.emit(Unit)
        until("the phone noting its change") { rows.load().any { it.d == ME && it.t >= before - 100 && (it.k to it.t) !in had } }
    }

    private fun heard(name: String, ms: Long) {
        val track = lib.own[MONTH]?.tracks?.firstOrNull()
        val total = (track?.ms ?: 0L) + ms
        val plays = (track?.plays ?: 0) + 1
        lib.own[MONTH] = StoredBucket(
            month = MONTH,
            tracks = listOf(
                TrackEntry(
                    id = vid(name), title = name, artist = "Artist", ms = total, plays = plays,
                    last = 1_790_000_000_000L, days = mutableMapOf("$MONTH-05" to DayStats(total, plays)),
                ),
            ),
            hours = List(24) { if (it == 9) total else 0L },
            days = mapOf(5 to total),
        )
    }

    private fun unconfirmed(peer: String) = rows.load().filter {
        !it.gone && !it.k.startsWith("play\n") && !(it.t == 0L && it.d.isEmpty()) && peer !in it.confirmed
    }.map { it.k }

    private fun view(): View = View(
        lib.state.lists.associate { l -> l.id to ListView(l.title, l.songs.mapNotNull { it.data?.title }, l.sourceId) },
        lib.state.pins.map { if (it == pageOf(LIKED)) LIKED else it.removePrefix(pageOf("")) },
        (lib.own[MONTH]?.tracks?.sumOf { it.plays } ?: 0) +
            lib.linked.filterKeys { it.second == MONTH }.values.sumOf { b -> b.tracks.sumOf { it.plays } },
    )

    private suspend fun digest() = engine.digest().let { d -> SyncCollection.entries.joinToString("\n") { "${it.wire} ${d[it]}" } }

    // ---- The computers --------------------------------------------------------------------------

    private val commands = HashMap<String, Int>()

    private suspend fun pc(role: String, op: String, args: JsonObjectBuilder.() -> Unit = {}): JsonElement {
        val n = (commands[role] ?: 0) + 1
        commands[role] = n
        val part = File(dir, ".cmd.part")
        part.writeText(buildJsonObject { put("op", op); put("args", buildJsonObject(args)) }.toString())
        check(part.renameTo(File(dir, "cmd-$role-$n")))
        val answer = File(dir, "res-$role-$n")
        repeat(1200) {
            check(!File(dir, "abort").exists()) { "the computer gave up: ${File(dir, "abort").readText()}" }
            if (answer.exists()) {
                val res = Json.parseToJsonElement(answer.readText()).jsonObject
                res["error"]?.let { error("computer $role, $op: ${it.jsonPrimitive.content}") }
                return res["value"] ?: JsonNull
            }
            delay(25)
        }
        error("computer $role does not answer $op")
    }

    private suspend fun onList(role: String, op: String, list: String, song: String? = null, title: String? = null) =
        pc(role, op) {
            put("list", list)
            song?.let { put("song", it) }
            title?.let { put("title", it) }
        }

    private class Computer(val view: View, val unconfirmed: List<String>, val digest: String)

    private fun JsonElement.strings() = jsonArray.map { it.jsonPrimitive.content }

    private suspend fun computer(role: String): Computer {
        val s = pc(role, "state").jsonObject
        val lists = s.getValue("lists").jsonObject.mapValues { (_, v) ->
            val o = v.jsonObject
            ListView(
                o.getValue("title").jsonPrimitive.content,
                o.getValue("songs").strings(),
                (o["sourceId"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            )
        }
        val plays = s.getValue("plays").jsonObject.filterKeys { it.startsWith(MONTH) }.values.sumOf { it.jsonPrimitive.content.toInt() }
        return Computer(View(lists, s.getValue("pins").strings(), plays), s.getValue("unconfirmed").strings(), s.getValue("digest").jsonPrimitive.content)
    }

    // ---- Both -----------------------------------------------------------------------------------

    private suspend fun <T> read(block: () -> T): T {
        repeat(50) {
            runCatching(block).onSuccess { return it }
            delay(10)
        }
        return block()
    }

    private suspend fun until(what: String, seconds: Int = 15, ok: () -> Boolean) {
        repeat(seconds * 20) {
            if (runCatching(ok).getOrDefault(false)) return
            delay(50)
        }
        error("phone: never saw: $what\n${runCatching { view() }.getOrNull()}")
    }

    /**
     * Waits until the phone and every computer of [roles] show what [expected] says (`phone` tells which is asked),
     * their digests are equal and neither side has anything unconfirmed; then makes sure it stays so.
     */
    private suspend fun settle(what: String, vararg roles: String, seconds: Int = 20, expected: (View, Boolean) -> Boolean) {
        var last = ""
        var good = 0
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) {
            val mine = read { view() }
            val myDigest = digest()
            val wrong = StringBuilder()
            if (!expected(mine, true)) wrong.append("phone shows $mine\n")
            for (role in roles) {
                val other = computer(role)
                val pending = read { unconfirmed(ids.getValue(role)) }
                if (!expected(other.view, false)) wrong.append("computer $role shows ${other.view}\n")
                if (other.digest != myDigest) wrong.append("digests differ with $role:\nphone\n$myDigest\ncomputer\n${other.digest}\n")
                if (pending.isNotEmpty()) wrong.append("phone unconfirmed for $role: $pending\n")
                if (other.unconfirmed.isNotEmpty()) wrong.append("computer $role unconfirmed: ${other.unconfirmed}\n")
            }
            if (wrong.isEmpty()) {
                if (++good == 3) {
                    println("phone: PASS $what")
                    return
                }
            } else {
                good = 0
                last = wrong.toString()
            }
            delay(150)
        }
        error("$what did not settle:\n$last")
    }

    /** Every device named really leaves the room. */
    private suspend fun apart(vararg roles: String) {
        hub.setActive(false)
        roles.forEach { pc(it, "offline") }
        until("the phone out of the room") { computers.value.none { it.online } }
    }

    private suspend fun together(vararg roles: String) {
        roles.forEach { pc(it, "online") }
        hub.setActive(true)
    }

    private suspend fun link(role: String) {
        val shown = pc(role, "link").jsonObject
        val linked = hub.link(shown.getValue("code").jsonPrimitive.content)
        assertTrue("linking $role: $linked", linked is LinkResult.Linked)
        ids[role] = shown.getValue("id").jsonPrimitive.content
        pc(role, "linked")
    }

    protected fun interop(scenarios: suspend () -> Unit) {
        assumeTrue("set AUDEN_INTEROP_URL to run", url.isNotEmpty())
        runBlocking {
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            val mine = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
            scope = mine
            sockets = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                hub = LinkHub(
                    scope = scope,
                    openStore = { store },
                    library = library,
                    transports = transports,
                    device = { ConnectDevice(ME, "Pixel", "android") },
                    backup = { out -> out.write("""{"versionName":"2.5.0"}""".toByteArray()) },
                    enableConnect = {},
                    devices = computers,
                    syncEnabled = MutableStateFlow(true),
                    playbackRoom = MutableStateFlow(null),
                )
                hub.setActive(true)
                scenarios()
                File(dir, "done").writeText("")
                assertTrue(failures.joinToString("\n"), failures.isEmpty())
            } catch (e: Throwable) {
                File(dir, "abort").writeText("phone: ${e.message}")
                throw e
            } finally {
                scope.cancel()
                sockets.cancel()
            }
        }
    }

    // ---- The table ------------------------------------------------------------------------------

    private val abc = listOf("a", "b", "c")
    private fun v(n: Int) = "sp_local_v$n"

    private fun View.has(id: String, songs: List<String>, title: String = "Viaje") =
        lists[id]?.let { it.songs == songs && it.title == title } == true

    private suspend fun case(n: Int, what: String, first: suspend () -> Unit, then: suspend () -> Unit, expected: (View, Boolean) -> Boolean) {
        apart("a")
        first()
        then()
        together("a")
        settle("case $n: $what", "a", expected = expected)
    }

    protected suspend fun table() {
        link("a")
        for (n in 1..12) put(list(v(n), "Viaje", abc))
        put(list(LIKED, "", listOf("lk")))
        changes.emit(Unit)
        settle("twelve lists equal on both", "a") { s, _ -> (1..12).all { s.has(v(it), abc) } && s.lists[LIKED]?.songs == listOf("lk") }

        case(1, "phone renames, Desktop adds d", { noted { rename(v(1), "Nuevo") } }, { onList("a", "add", v(1), "d") }) { s, _ ->
            s.has(v(1), abc + "d", "Nuevo")
        }
        case(2, "phone adds d, Desktop adds e", { noted { add(v(2), "d") } }, { onList("a", "add", v(2), "e") }) { s, _ ->
            s.has(v(2), abc + "e" + "d")
        }
        case(3, "phone removes a, Desktop adds d", { noted { take(v(3), "a") } }, { onList("a", "add", v(3), "d") }) { s, _ ->
            s.has(v(3), listOf("b", "c", "d"))
        }
        case(4, "phone deletes, Desktop adds d", { noted { drop(v(4)) } }, { onList("a", "add", v(4), "d") }) { s, _ ->
            s.has(v(4), abc + "d")
        }
        case(5, "phone adds d, Desktop deletes", { noted { add(v(5), "d") } }, { onList("a", "delete", v(5)) }) { s, _ ->
            s.has(v(5), abc + "d")
        }
        case(6, "phone deletes, nobody else", { noted { drop(v(6)) } }, {}) { s, _ -> v(6) !in s.lists }
        case(7, "phone adds d then deletes", { noted { add(v(7), "d") }; noted { drop(v(7)) } }, {}) { s, _ -> v(7) !in s.lists }
        case(8, "both rename", { noted { rename(v(8), "Del movil") } }, { onList("a", "rename", v(8), title = "De Desktop") }) { s, _ ->
            s.has(v(8), abc, "De Desktop")
        }
        case(9, "phone pins the list and Liked", { noted { pin(v(9), LIKED) } }, {}) { s, _ ->
            s.pins.toSet() == setOf(v(9), LIKED) && s.has(v(9), abc)
        }

        noted { unpin(v(9), LIKED) }
        settle("unpinned again before case 10", "a") { s, _ -> s.pins.isEmpty() }
        pc("a", "fillPins")
        val fillers = List(6) { "VLfiller$it" }
        val refused = { s: View, phone: Boolean -> s.has(v(10), abc + "d") && s.pins == if (phone) listOf(v(10)) else fillers }
        case(10, "phone pins, Desktop is full and adds d", { noted { pin(v(10)) } }, { onList("a", "add", v(10), "d") }, refused)
        pc("a", "clearFillers")
        delay(4_000)
        settle("case 10: room made later, not pinned by itself", "a") { s, phone ->
            s.has(v(10), abc + "d") && s.pins == if (phone) listOf(v(10)) else emptyList()
        }

        noted { unpin(v(10)) }
        noted { pin(v(11)) }
        settle("case 11: pinned on both", "a") { s, _ -> s.pins == listOf(v(11)) }
        case(11, "was pinned on both, phone unpins, Desktop adds d", { noted { unpin(v(11)) } }, { onList("a", "add", v(11), "d") }) { s, _ ->
            s.pins.isEmpty() && s.has(v(11), abc + "d")
        }

        case(12, "phone hears twice, Desktop once", { heard("h12", 60_000); heard("h12", 60_000) }, {
            pc("a", "heard") { put("month", MONTH); put("song", "h12"); put("ms", 60_000) }
        }) { s, _ -> s.plays == 3 }
        apart("a")
        together("a")
        settle("case 12: still 3 after reconnecting", "a") { s, _ -> s.plays == 3 }

        // Nothing drifts once it is quiet.
        delay(6_000)
        settle("the whole table at the end", "a") { s, _ ->
            s.has(v(1), abc + "d", "Nuevo") && s.has(v(2), abc + "e" + "d") && s.has(v(3), listOf("b", "c", "d")) &&
                s.has(v(4), abc + "d") && s.has(v(5), abc + "d") && v(6) !in s.lists && v(7) !in s.lists &&
                s.has(v(8), abc, "De Desktop") && s.has(v(9), abc) && s.has(v(10), abc + "d") && s.has(v(11), abc + "d") &&
                s.pins.isEmpty() && s.plays == 3
        }
    }

    // ---- Versions, twins, three devices -----------------------------------------------------------

    private fun hi(version: Int?) = buildJsonObject {
        put("k", "hi")
        version?.let { put("v", it) }
        put("name", "Old")
        put("sync", true)
        put("room", store.network?.room?.id)
    }

    private fun intruder(): JsonObject = buildJsonObject {
        put("k", "put")
        put("c", "list")
        put(
            "r",
            buildJsonArray {
                add(
                    buildJsonArray {
                        add(JsonPrimitive("sp_local_intruder"))
                        add(JsonPrimitive(System.currentTimeMillis() + 60_000))
                        add(JsonPrimitive("zzzz"))
                        add(
                            buildJsonObject {
                                put("title", "Intruder")
                                put("createdAt", 1)
                                put("sourceId", JsonNull)
                                put("kind", "PLAYLIST")
                            },
                        )
                    },
                )
            },
        )
    }

    private fun digestOfNothing() = buildJsonObject {
        put("k", "digest")
        put("c", buildJsonObject { SyncCollection.entries.forEach { put(it.wire, "0") } })
    }

    private fun emptyIndex() = buildJsonObject {
        put("k", "index")
        put("c", "list")
        put("r", JsonArray(emptyList()))
    }

    private fun ack(c: String, versions: List<SyncVersion>) = buildJsonObject {
        put("k", "ack")
        put("c", c)
        put("r", JsonArray(versions.map { JsonArray(listOf(JsonPrimitive(it.id), JsonPrimitive(it.t), JsonPrimitive(it.d))) }))
    }

    /** The exact versions of the phone's rows a computer has not confirmed, as an `ack` would name them. */
    private fun pendingVersions(peer: String, c: String) = unconfirmed(peer).toSet().let { keys ->
        rows.load().filter { it.k in keys && it.k.startsWith("$c\n") }.map { SyncVersion(it.k.substringAfter('\n'), it.t, it.d) }
    }

    /** A computer that says [version] to the real phone. */
    private suspend fun oldComputer(version: Int?, song: String) {
        val name = version?.let { "v $it" } ?: "no v"
        val a = ids.getValue("a")
        pc("a", "offline")
        until("A gone") { computers.value.none { it.online } }
        pc("a", "fakeStart")
        until("the other version there") { computers.value.single().online }
        suspend fun send(vararg messages: JsonObject) = pc("a", "fakeSend") { put("messages", JsonArray(messages.toList())) }
        send(hi(version))
        delay(300)
        noted { add("sp_local_g", song) }
        val acked = read { pendingVersions(a, "item") }
        assertTrue("something to acknowledge", acked.isNotEmpty())
        send(digestOfNothing(), emptyIndex(), intruder(), ack("item", acked), buildJsonObject { put("k", "setup.get") })
        delay(4_000)
        val got = pc("a", "fakeGot").jsonArray.map { it.jsonObject.getValue("k").jsonPrimitive.content }
        assertTrue("$name: setup.get is answered, got $got", "setup" in got)
        assertTrue("$name: only hi and setup are sent to it, got $got", got.all { it == "hi" || it == "setup" })
        assertTrue("$name: its put is not applied", row("sp_local_intruder") == null)
        assertTrue("$name: its ack is not applied", read { pendingVersions(a, "item") }.containsAll(acked))
        println("phone: PASS a computer saying $name: received $got")
        pc("a", "fakeStop")
    }

    /** A phone that says [version] to the real Desktop. */
    private suspend fun oldPhone(version: Int?, song: String) {
        val name = version?.let { "v $it" } ?: "no v"
        hub.setActive(false)
        until("the phone out") { computers.value.none { it.online } }
        val link = store.links.single { it.id == ids.getValue("a") }
        val got = java.util.Collections.synchronizedList(ArrayList<String>())
        var there = false
        val talk = LinkConversation(
            LinkCrypto.linkChannel(link.secret), ConnectDevice(ME, "Pixel", "android"), transports, sockets, Dispatchers.Default,
            object : ConversationListener {
                override fun onServer(message: ServerMessage) {
                    if (message is ServerMessage.Welcome) there = message.devices.any { it.deviceId == link.id && it.online }
                    if (message is ServerMessage.Devices) there = message.devices.any { it.deviceId == link.id && it.online }
                }

                override fun onMessage(message: JsonObject, from: String) {
                    got.add(message.getValue("k").jsonPrimitive.content)
                }
            },
        )
        try {
            until("Desktop there for the other version") { there }
            until("Desktop's greeting") { "hi" in got }
            assertTrue(talk.send(link.id, hi(version)))
            delay(300)
            onList("a", "add", "sp_local_g", song)
            val pending = pc("a", "versions").jsonArray.map { it.jsonArray }.filter { it[0].jsonPrimitive.content == "item" }
            assertTrue("Desktop has something to be acknowledged", pending.isNotEmpty())
            val acked = pending.map { SyncVersion(it[1].jsonPrimitive.content, it[2].jsonPrimitive.content.toLong(), it[3].jsonPrimitive.content) }
            for (message in listOf(digestOfNothing(), emptyIndex(), intruder(), ack("item", acked))) assertTrue(talk.send(link.id, message))
            delay(4_000)
            val desktop = computer("a")
            assertTrue("$name: Desktop sends only hi, got $got", got.all { it == "hi" })
            assertTrue("$name: Desktop applies no put", "sp_local_intruder" !in desktop.view.lists)
            // Kept to the end, so one failure does not hide what comes after it.
            val applied = acked.map { it.id }.filterNot { "item\n$it" in desktop.unconfirmed }
            if (applied.isEmpty()) {
                println("phone: PASS Desktop facing a phone saying $name: received $got")
            } else {
                failures.add("$name: Desktop applied the ack of ${applied.map { it.replace('\n', ' ') }}; it sent $got")
                println("phone: FAIL ${failures.last()}")
            }
        } finally {
            talk.close()
        }
    }

    protected suspend fun protocol() {
        val g = "sp_local_g"
        link("a")
        put(list(g, "Gate", abc))
        put(list(LIKED, "", listOf("lk")))
        changes.emit(Unit)
        settle("gate list equal", "a") { s, _ -> s.lists[g]?.songs == abc }

        // The version gate, on the phone and then on Desktop.
        oldComputer(1, "d")
        oldComputer(null, "e")
        onList("a", "add", g, "f")
        together("a")
        settle("version gate on the phone: catches up with v 2", "a") { s, _ ->
            s.lists[g]?.songs?.toSet() == setOf("a", "b", "c", "d", "e", "f")
        }
        oldPhone(1, "h")
        oldPhone(null, "i")
        hub.setActive(true)
        settle("version gate on Desktop: catches up with v 2", "a") { s, _ ->
            s.lists[g]?.songs?.toSet() == setOf("a", "b", "c", "d", "e", "f", "h", "i")
        }

        // Desktop's pins, Liked among them.
        apart("a")
        onList("a", "pin", g)
        onList("a", "pin", LIKED)
        together("a")
        settle("Desktop pins a list and Liked", "a") { s, _ -> s.pins.toSet() == setOf(g, LIKED) }
        apart("a")
        onList("a", "unpin", g)
        onList("a", "unpin", LIKED)
        together("a")
        settle("Desktop unpins both", "a") { s, _ -> s.pins.isEmpty() }

        // One album saved on both, apart.
        val mine = "sp_local_twphone"
        val theirs = "sp_local_twpc"
        apart("a")
        noted { put(list(mine, "Album", listOf("x", "y"), "MPREb_twin", "ALBUM")) }
        pc("a", "album") {
            put("list", theirs)
            put("title", "Album")
            put("sourceId", "MPREb_twin")
            put("createdAt", 1_600_000_000_000L)
            put("songs", JsonArray(listOf("y", "z", "s1").map(::JsonPrimitive)))
        }
        together("a")
        val merged = { s: View, phone: Boolean ->
            theirs !in s.lists && s.lists.values.count { it.sourceId == "MPREb_twin" } == 1 &&
                s.lists[mine]?.songs == if (phone) listOf("x", "y", "z") else listOf("x", "y", "z", "s1")
        }
        settle("twins become one list", "a", seconds = 30, expected = merged)
        assertTrue("the song without a videoId is remembered", rows.load().any { it.k == "item\n$mine\ns:s1" && !it.gone })
        delay(7_000)
        settle("twins stay one", "a", expected = merged)

        // A second computer.
        put(list("sp_local_t", "T", abc))
        put(list("sp_local_u", "U", abc))
        changes.emit(Unit)
        link("b")
        settle("three devices equal", "a", "b") { s, _ -> s.lists["sp_local_t"]?.songs == abc && s.lists["sp_local_u"]?.songs == abc }

        pc("b", "offline")
        until("B away") { computers.value.single { it.id == ids.getValue("b") }.online.not() }
        onList("a", "add", "sp_local_t", "d")
        until("A's change on the phone") { row("sp_local_t")!!.songs.size == 4 }
        pc("b", "online")
        settle("A's change while B was away reaches B", "a", "b") { s, _ -> s.lists["sp_local_t"]?.songs == abc + "d" }

        pc("b", "offline")
        until("B away again") { computers.value.single { it.id == ids.getValue("b") }.online.not() }
        onList("b", "add", "sp_local_u", "d")
        onList("a", "delete", "sp_local_u")
        until("A's removal on the phone") { row("sp_local_u") == null }
        pc("b", "online")
        settle("B's change outlives A's removal, on all three", "a", "b", seconds = 30) { s, _ -> s.lists["sp_local_u"]?.songs == abc + "d" }
    }
}

class LinkInteropTableTest : LinkInteropCases() {
    @Test
    fun theCasesTheProtocolMustPass() = interop { table() }
}

class LinkInteropProtocolTest : LinkInteropCases() {
    @Test
    fun versionsTwinsPinsAndThreeDevices() = interop { protocol() }
}
