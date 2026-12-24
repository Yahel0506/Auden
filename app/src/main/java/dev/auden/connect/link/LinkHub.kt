package dev.auden.connect.link

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectLimits
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.DeviceEntry
import com.music.bitchord.data.connect.ServerMessage
import dev.auden.sync.SyncCollection
import dev.auden.sync.SyncRecord
import dev.auden.sync.SyncRecords
import dev.auden.sync.SyncVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.OutputStream
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext

/**
 * The phone's side of sections 3 to 6 of CONNECT_LINK.md, what `link.ts` is on the computer: pairing, one
 * channel per linked computer while active, and when to send what. The library is looked at whenever a computer is
 * linked, active or not and syncing or not: each change has to be dated when it was made, not when it could be told.
 *
 * All its state is touched from [scope], whose dispatcher runs one thing at a time. Everything that asks the
 * library engine and sends what it answers also goes through one queue, so two exchanges never overtake each
 * other on the wire.
 */
internal class LinkHub(
    private val scope: CoroutineScope,
    openStore: () -> LinkStore,
    private val library: LinkLibrary,
    private val transports: ConnectTransportFactory,
    private val device: () -> ConnectDevice,
    private val backup: suspend (OutputStream) -> Unit,
    private val enableConnect: () -> Unit,
    private val computers: MutableStateFlow<List<LinkedComputer>>,
    private val syncEnabled: MutableStateFlow<Boolean>,
    private val playbackRoom: MutableStateFlow<String?>,
    private val work: CoroutineContext = Dispatchers.Default,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /** A linked computer's channel, while it is open. */
    private inner class Peer(var link: StoredLink) : ConversationListener {
        val id = link.id
        var online = false
        var theySync = false
        var setup: Job? = null
        var greetedBackAt: Long? = null
        val talk = LinkConversation(LinkCrypto.linkChannel(link.secret), device(), transports, scope, work, this)

        private val current get() = peers[id] === this

        override fun onOffline() {
            if (!current) return
            online = false
            theySync = false
            show()
        }

        override fun onServer(message: ServerMessage) {
            if (!current) return
            val devices: List<DeviceEntry> = when (message) {
                is ServerMessage.Welcome -> message.devices.also {
                    store.serverOffset = message.serverMs - nowMs()
                    library.setServerOffset(store.serverOffset)
                }
                is ServerMessage.Devices -> message.devices
                else -> return
            }
            val here = devices.any { it.deviceId == id && it.online }
            val came = here && !online
            online = here
            if (!here) theySync = false
            show()
            if (came) enqueue { greet(this) }
        }

        override fun onMessage(message: JsonObject, from: String) {
            // Only the computer this link was made with has anything to say here.
            if (from == id && current) enqueue { if (current) handle(this, message) }
        }
    }

    private lateinit var store: LinkStore
    private val peers = LinkedHashMap<String, Peer>()
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val linking = Mutex()
    private var active = false
    private var watching: Job? = null
    private var merging: Job? = null
    private var playsAt = 0L

    /** The computers whose `hi` said this version of the library's format, in this process. */
    private val speaks = HashSet<String>()

    init {
        // The first thing on the scope, so everything after it finds the store open.
        scope.launch {
            store = openStore()
            syncEnabled.value = store.sync
            show()
            if (store.links.isNotEmpty()) {
                library.setServerOffset(store.serverOffset)
                val ids = linkedIds()
                enqueue { library.setPeers(ids) }
                watchOrNot()
                launch { firstLook() }
            }
        }
        scope.launch {
            for (task in queue) {
                try {
                    task()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The library is never logged, only what kind of thing went wrong.
                    Log.w(TAG, "link task failed: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    private fun enqueue(task: suspend () -> Unit) {
        queue.trySend(task)
    }

    private fun linkedIds(): Set<String> = store.links.mapTo(HashSet()) { it.id }

    /** One look as the process starts, for what changed while it was not running; again if the stores are not ready. */
    private suspend fun firstLook() {
        for (wait in FIRST_LOOKS_MS) {
            delay(wait)
            val looked = CompletableDeferred<Boolean>()
            enqueue {
                var done = false
                try {
                    look()
                    done = true
                } finally {
                    looked.complete(done)
                }
            }
            if (looked.await()) return
        }
    }

    private fun show() {
        computers.value = store.links.map { LinkedComputer(it.id, it.name, peers[it.id]?.online == true) }
        playbackRoom.value = if (store.links.isEmpty()) null else store.room
    }

    fun setActive(on: Boolean) {
        scope.launch {
            if (on == active) return@launch
            active = on
            if (on) {
                store.links.forEach(::openPeer)
            } else {
                val closing = peers.values.toList()
                peers.clear()
                closing.forEach {
                    it.setup?.cancel()
                    it.talk.close()
                }
            }
            show()
        }
    }

    private fun openPeer(link: StoredLink) {
        if (link.id !in peers) peers[link.id] = Peer(link)
    }

    fun nudge() {
        scope.launch { peers.values.forEach { it.talk.nudge() } }
    }

    fun setSyncEnabled(value: Boolean) {
        scope.launch {
            if (store.sync == value) return@launch
            store.sync = value
            syncEnabled.value = value
            if (value) enqueue { look() } else merging?.cancel()
            for (peer in peers.values) {
                enqueue {
                    greet(peer)
                    if (value) compare(peer)
                }
            }
        }
    }

    // ---- Linking ----------------------------------------------------------------------------

    suspend fun link(text: String): LinkResult {
        val code = LinkCode.parse(text) ?: return failed(LinkFailure.BAD_CODE)
        return linking.withLock {
            withContext(scope.coroutineContext[ContinuationInterceptor]!!) { pair(code) }
        }
    }

    private fun failed(reason: LinkFailure) = LinkResult.Failed(reason)

    private suspend fun pair(code: String): LinkResult {
        val channel = LinkCrypto.pairChannel(code, work)
        val welcomed = CompletableDeferred<ServerMessage.Welcome>()
        // The computer's name once it answers; null when the server does not know `data`.
        val answer = CompletableDeferred<String?>()
        var computer: String? = null
        val me = device()
        val talk = LinkConversation(
            channel, me, transports, scope, work,
            object : ConversationListener {
                override fun onServer(message: ServerMessage) {
                    if (message is ServerMessage.Welcome) welcomed.complete(message)
                    if (message is ServerMessage.Error && message.code == "bad_message") answer.complete(null)
                }

                override fun onMessage(message: JsonObject, from: String) {
                    if (from != computer || message.text("k") != "paired") return
                    answer.complete(cleanName((message["device"] as? JsonObject)?.text("name")) ?: "Auden")
                }
            },
        )
        try {
            val welcome = withTimeoutOrNull(CONNECT_MS) { welcomed.await() } ?: return failed(LinkFailure.OFFLINE)
            val there = welcome.devices.firstOrNull { it.online && it.deviceId != me.deviceId }?.deviceId
                ?: return failed(LinkFailure.NOT_FOUND)
            if (store.links.size >= LinkManager.MAX_COMPUTERS && store.links.none { it.id == there }) return failed(LinkFailure.TOO_MANY)
            computer = there
            val secret = LinkCrypto.randomHex(32)
            val sent = talk.send(
                there,
                message("pair") {
                    put("key", secret)
                    put("room", store.room)
                    put("device", buildJsonObject { put("id", me.deviceId); put("name", me.name) })
                },
            )
            if (!sent) return failed(LinkFailure.OFFLINE)
            val heard = withTimeoutOrNull(ANSWER_MS) { answer.await() ?: "" } ?: return failed(LinkFailure.NO_ANSWER)
            if (heard.isEmpty()) return failed(LinkFailure.UNSUPPORTED)
            keep(StoredLink(secret, there, heard))
            return LinkResult.Linked(heard)
        } finally {
            talk.close()
        }
    }

    /** Saves a link the computer has already accepted: queued, so a caller that goes away does not undo half of it. */
    private suspend fun keep(link: StoredLink) {
        val done = CompletableDeferred<Unit>()
        enqueue {
            try {
                // A first link starts from nothing: what an earlier one left would read as deletions.
                if (store.links.isEmpty()) library.forget()
            } finally {
                store.links = store.links.filterNot { it.id == link.id } + link
                speaks.remove(link.id)
                try {
                    library.setPeers(linkedIds())
                    library.joined(link.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "linking could not mark the library: ${e.javaClass.simpleName}")
                }
                peers.remove(link.id)?.let {
                    it.setup?.cancel()
                    it.talk.close()
                }
                if (active) openPeer(link)
                show()
                enableConnect()
                watchOrNot()
                enqueue { look() }
                done.complete(Unit)
            }
        }
        done.await()
    }

    fun unlink(id: String) {
        scope.launch { remove(id, tellThem = true) }
    }

    private fun remove(id: String, tellThem: Boolean) {
        if (store.links.none { it.id == id }) return
        store.links = store.links.filterNot { it.id == id }
        // Whoever left knows the old room and must not stay in it.
        store.newRoom()
        speaks.remove(id)
        watchOrNot()
        val peer = peers.remove(id)
        peer?.setup?.cancel()
        show()
        if (peer != null) {
            if (tellThem && peer.online) {
                scope.launch {
                    withTimeoutOrNull(GOODBYE_MS) {
                        if (peer.talk.send(id, message("unlink")) && peer.talk.drained()) delay(LINGER_MS)
                    }
                    peer.talk.close()
                }
            } else {
                peer.talk.close()
            }
        }
        peers.values.forEach { rest -> enqueue { greet(rest) } }
        enqueue { if (store.links.isEmpty()) library.forget() else library.setPeers(linkedIds()) }
    }

    // ---- When to send what ------------------------------------------------------------------

    /** The library is watched while a computer is linked, whether or not channels are open or syncing is on. */
    private fun watchOrNot() {
        val wanted = store.links.isNotEmpty()
        if (wanted && watching == null) watching = watch()
        if (!wanted) {
            watching?.cancel()
            watching = null
            merging?.cancel()
        }
    }

    private fun watch(): Job = scope.launch {
        launch {
            var since: Long? = null
            var timer: Job? = null
            library.changes.collect {
                val now = nowMs()
                if (timer?.isActive != true) since = now
                timer?.cancel()
                // A burst of edits waits for its end, but not forever.
                val wait = minOf(LOOK_MS, (since ?: now) + LOOK_MAX_MS - now).coerceAtLeast(0)
                timer = launch {
                    delay(wait)
                    enqueue { look() }
                }
            }
        }
        launch { library.restored.collect { peers.values.forEach { peer -> enqueue { compare(peer) } } } }
        // Listening is not among the changes: it is looked at on its own, a month of it being told whole. No two devices
        // write the same month, so its time decides nothing and it can wait for syncing to be on.
        launch {
            while (true) {
                delay(PLAYS_MS)
                if (store.sync) enqueue { look() }
            }
        }
    }

    private fun syncing(peer: Peer): Boolean = store.sync && peer.online && peer.theySync && peers[peer.id] === peer

    private suspend fun say(peer: Peer, message: JsonObject): Boolean =
        peer.online && peers[peer.id] === peer && peer.talk.send(peer.id, message)

    private suspend fun greet(peer: Peer) {
        say(
            peer,
            message("hi") {
                put("v", SYNC_VERSION)
                put("name", device().name)
                put("sync", store.sync)
                put("room", store.room)
            },
        )
    }

    /** Looked at with every computer away or syncing off too, so each change keeps the time it was made. */
    private suspend fun look() {
        if (store.links.isEmpty()) return
        val plays = store.sync && nowMs() - playsAt >= PLAYS_MS
        if (plays) playsAt = nowMs()
        tell(library.exchange(plays = plays).changed)
    }

    private suspend fun compare(peer: Peer) {
        if (!syncing(peer)) return
        playsAt = nowMs()
        // What this finds is not found again: the others are told now, this one by comparing.
        tell(library.exchange(plays = true).changed, but = peer)
        val mine = library.digest()
        say(peer, message("digest") { put("c", JsonObject(mine.entries.associate { it.key.wire to JsonPrimitive(it.value) })) })
    }

    /**
     * [changed] goes to every computer syncing (except [but]); [accepted], what [from] sent, to every one but it.
     * By collection, so lists still arrive before their songs.
     */
    private suspend fun tell(changed: SyncRecords, accepted: SyncRecords = emptyMap(), from: Peer? = null, but: Peer? = null) {
        for (c in SyncCollection.entries) {
            for (peer in peers.values.toList()) {
                if (peer === but || !syncing(peer)) continue
                val records = changed[c].orEmpty() + if (peer === from) emptyList() else accepted[c].orEmpty()
                putRecords(peer, c, records)
            }
        }
    }

    private suspend fun putRecords(peer: Peer, c: SyncCollection, records: List<SyncRecord>) {
        val most = if (c == SyncCollection.PLAY) PLAY_RECORDS else RECORDS
        var batch = ArrayList<JsonElement>()
        var chars = 0
        suspend fun flush(): Boolean {
            if (batch.isEmpty()) return true
            val sent = say(peer, message("put") { put("c", c.wire); put("r", JsonArray(batch)) })
            batch = ArrayList()
            chars = 0
            return sent
        }
        for (record in records) {
            val row = JsonArray(
                listOf(JsonPrimitive(record.id), JsonPrimitive(record.t), JsonPrimitive(record.d), record.value ?: JsonNull),
            )
            val size = row.toString().length
            if (batch.size >= most || chars + size > MAX_PUT_CHARS) if (!flush()) return
            batch.add(row)
            chars += size
        }
        flush()
    }

    private suspend fun handle(peer: Peer, message: JsonObject) {
        val c = message.text("c")?.let { wire -> SyncCollection.entries.firstOrNull { it.wire == wire } }
        val kind = message.text("k")
        if (kind == "digest" || kind == "index" || kind == "put" || kind == "ack") {
            // Another format would undo names, pins and orders: nothing is taken until a `hi` has said it is this one.
            if (peer.id !in speaks) {
                greetBack(peer)
                return
            }
            // They only send these while syncing: said after a reconnection neither side saw, it stands for their `hi`.
            if (kind != "ack") peer.theySync = true
        }
        when (kind) {
            "hi" -> {
                val again = peer.theySync
                val same = (message["v"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull == SYNC_VERSION.toLong()
                if (same) speaks.add(peer.id) else speaks.remove(peer.id)
                peer.theySync = same && (message["sync"] as? JsonPrimitive)?.booleanOrNull == true
                val name = cleanName(message.text("name")) ?: peer.link.name
                if (name != peer.link.name) {
                    peer.link = peer.link.copy(name = name)
                    store.links = store.links.map { if (it.id == peer.id) peer.link else it }
                    show()
                }
                // A second `hi` may be a reconnection this side never saw, and theirs forgot our flag with it.
                if (again) greetBack(peer)
                compare(peer)
            }

            "unlink" -> remove(peer.id, tellThem = false)

            "digest" -> {
                val theirs = message["c"] as? JsonObject ?: return
                if (!syncing(peer)) return
                val mine = library.digest()
                for (x in SyncCollection.entries) {
                    if (theirs.text(x.wire) == mine[x]) library.told(x, peer.id) else sendIndex(peer, x, answer = false)
                }
            }

            "index" -> {
                if (c == null || !syncing(peer)) return
                val theirs = rows(message).map { SyncVersion(it.id, it.t, it.d) }
                library.told(c, peer.id, theirs)
                // They may have what this phone lacks: they only know once told what it has. An answer is not answered.
                val answered = (message["re"] as? JsonPrimitive)?.booleanOrNull == true
                if (!answered && library.lacks(c, theirs)) sendIndex(peer, c, answer = true)
                putRecords(peer, c, library.newerThan(c, theirs))
            }

            "put" -> {
                if (c == null || !syncing(peer)) return
                val records = rows(message)
                // Returns once it is on disk: only then is it said to be here, and before anything else is sent.
                val result = library.exchange(mapOf(c to records), from = peer.id)
                if (c != SyncCollection.PLAY) sendVersions(peer, "ack", c, library.has(c, records))
                tell(result.changed, result.accepted, from = peer)
                if (c == SyncCollection.LIST || c == SyncCollection.DETAIL || c == SyncCollection.ITEM) mergeSoon()
            }

            "ack" -> if (c != null && store.sync) library.told(c, peer.id, rows(message).map { SyncVersion(it.id, it.t, it.d) })

            "setup.get" -> answerSetup(peer)
        }
    }

    /** A `hi` asking for theirs. Spaced out, so two sides doing this could not answer each other forever. */
    private suspend fun greetBack(peer: Peer) {
        val last = peer.greetedBackAt
        if (last != null && nowMs() - last < GREET_BACK_MS) return
        peer.greetedBackAt = nowMs()
        greet(peer)
    }

    /** Once nothing has come for a while, two copies of one list are made one. */
    private fun mergeSoon() {
        merging?.cancel()
        merging = scope.launch {
            delay(MERGE_MS)
            enqueue { if (store.sync && store.links.isNotEmpty()) tell(library.mergeTwins().changed) }
        }
    }

    private suspend fun sendIndex(peer: Peer, c: SyncCollection, answer: Boolean) =
        sendVersions(peer, "index", c, library.indexOf(c), answer)

    private suspend fun sendVersions(peer: Peer, kind: String, c: SyncCollection, versions: List<SyncVersion>, answer: Boolean = false) {
        val rows = versions.map { JsonArray(listOf(JsonPrimitive(it.id), JsonPrimitive(it.t), JsonPrimitive(it.d))) }
        say(
            peer,
            message(kind) {
                put("c", c.wire)
                if (answer) put("re", true)
                put("r", JsonArray(rows))
            },
        )
    }

    /** `[id, t, d]` or `[id, t, d, value]`; a row that is not one is left out. */
    private fun rows(message: JsonObject): List<SyncRecord> = (message["r"] as? JsonArray).orEmpty().mapNotNull { row ->
        if (row !is JsonArray || row.size < 3) return@mapNotNull null
        val id = (row[0] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
        val t = (row[1] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return@mapNotNull null
        val d = (row[2] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
        SyncRecord(id, t, d, row.getOrNull(3)?.takeIf { it !is JsonNull })
    }

    /** The backup, as the computer being set up from this phone asked for it. One at a time per computer. */
    private fun answerSetup(peer: Peer) {
        if (peer.setup?.isActive == true) return
        peer.setup = scope.launch {
            val sealed = try {
                peer.talk.seal { out ->
                    out.write("""{"k":"setup","file":""".toByteArray())
                    backup(out)
                    out.write('}'.code)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Running out of memory over a huge library included: the computer is told and offers to retry.
                Log.w(TAG, "setup backup failed: ${e.javaClass.simpleName}")
                null
            }
            if (sealed == null) peer.talk.send(peer.id, message("setup.no")) else peer.talk.send(peer.id, sealed)
        }
    }

    private fun message(kind: String, fields: JsonObjectBuilder.() -> Unit = {}): JsonObject = buildJsonObject {
        put("k", kind)
        fields()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun cleanName(name: String?): String? = name?.trim()?.take(ConnectLimits.MAX_DEVICE_NAME)?.takeIf { it.isNotEmpty() }

    companion object {
        private const val TAG = "AudenLink"
        const val CONNECT_MS = 12_000L
        const val ANSWER_MS = 15_000L
        const val GOODBYE_MS = 2_000L
        private const val LINGER_MS = 200L

        /** Edits come in bursts: one look for all of them. */
        const val LOOK_MS = 2_500L
        const val LOOK_MAX_MS = 10_000L

        /** The listening changes with every song, and a month of it is told whole. */
        const val PLAYS_MS = 5 * 60_000L
        /** `hi`'s `v`: how the library is told. Nothing is synced with a computer that tells it in another way. */
        const val SYNC_VERSION = 2
        const val GREET_BACK_MS = 30_000L
        const val MERGE_MS = 5_000L
        private val FIRST_LOOKS_MS = longArrayOf(0L, 5_000L, 20_000L, 60_000L)
        private const val RECORDS = 400
        private const val PLAY_RECORDS = 4
        private const val MAX_PUT_CHARS = 2 * 1024 * 1024
    }
}
