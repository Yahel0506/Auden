package dev.auden.connect.link

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.connect.ConnectDevice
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
 * This device's side of CONNECT_LINK.md and of red-de-dispositivos.md, what `link.ts` is on the computer: pairing, the
 * network its devices make up, one channel per other device while active, and when to send what. The library is looked at
 * whenever there is another device, active or not and syncing or not: each change has to be dated when it was made, not
 * when it could be told.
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
    private val devices: MutableStateFlow<List<LinkedDevice>>,
    private val syncEnabled: MutableStateFlow<Boolean>,
    private val playbackRoom: MutableStateFlow<String?>,
    private val ownName: MutableStateFlow<String?> = MutableStateFlow(null),
    private val work: CoroutineContext = Dispatchers.Default,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /** Another device's channel, while it is open. */
    private inner class Peer(val link: StoredLink) : ConversationListener {
        val id = link.id
        var online = false
        var theySync = false

        /** Its `hi` said it knows of networks: null until it says anything. */
        var knowsNetwork: Boolean? = null
        var setup: Job? = null
        var greetedBackAt: Long? = null
        val talk = LinkConversation(LinkCrypto.linkChannel(link.secret), self(), transports, scope, work, this)

        private val current get() = peers[id] === this

        override fun onOffline() {
            if (!current) return
            online = false
            theySync = false
            knowsNetwork = null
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
            // Only the device this link was made with has anything to say here.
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

    /** The devices there is a way to talk to, worked out from the network and what the codes left. */
    private var links: List<StoredLink> = emptyList()

    /** The device of a version before networks whose room is the network's: it takes no other. */
    private var roomOwner: String? = null
    private var rooming: Job? = null

    /** The devices whose `hi` said this version of the library's format, in this process. */
    private val speaks = HashSet<String>()

    init {
        // The first thing on the scope, so everything after it finds the store open.
        scope.launch {
            store = openStore()
            syncEnabled.value = store.sync
            if (store.network == null && store.links.isNotEmpty()) store.network = fromLinksAlone()
            links = reachable()
            show()
            if (links.isNotEmpty()) {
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

    private fun linkedIds(): Set<String> = links.mapTo(HashSet()) { it.id }

    private val network: Network get() = store.network ?: Network.EMPTY

    private val myId: String get() = device().deviceId

    private fun serverNow(): Long = nowMs() + store.serverOffset

    /** This device as the network calls it. */
    private fun self(): ConnectDevice = device().let { it.copy(name = network[it.deviceId]?.name ?: store.ownName ?: it.name) }

    /** This device as a member, in as of now: later than whatever took it out before. */
    private fun Network.withSelf(): Network {
        val me = device()
        val known = this[me.deviceId]
        val named = when {
            known != null -> known.name to known.named
            store.ownName != null -> store.ownName!! to Stamp(serverNow(), me.deviceId)
            else -> me.name to Stamp(1, me.deviceId)
        }
        val at = (known?.at ?: Stamp(0, "")).next(serverNow(), me.deviceId)
        return with(Member(me.deviceId, me.platform, true, at, store.key.public, named.first, named.second))
    }

    /** The network of a version that had only links, each a computer: nobody has to link again. */
    private fun fromLinksAlone(): Network {
        val me = myId
        var made = Network(NetRoom(store.oldRoom ?: LinkCrypto.randomHex(16), Stamp(1, me)), emptyMap()).withSelf()
        for (link in store.links) {
            made = made.with(Member(link.id, "pc", true, Stamp(1, me), null, link.name.ifBlank { "Auden" }, Stamp(0, "")))
        }
        return made
    }

    /** One link per other device in the network: the code's secret where there was one, and else the two keys'. */
    private fun reachable(): List<StoredLink> {
        val me = myId
        val coded = store.links.associateBy { it.id }
        return network.inside.filter { it.id != me }.mapNotNull { m ->
            coded[m.id] ?: m.pub?.let { LinkCrypto.networkSecret(store.key.private, it) }?.let { StoredLink(it, m.id, m.name) }
        }
    }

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
        val others = network.inside.filter { it.id != myId }
        devices.value = others.map { LinkedDevice(it.id, it.name, peers[it.id]?.online == true, it.platform) }
        playbackRoom.value = if (others.isEmpty()) null else network.room?.id
        ownName.value = self().name
    }

    fun setActive(on: Boolean) {
        scope.launch {
            if (on == active) return@launch
            active = on
            if (on) {
                links.forEach(::openPeer)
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

    /** What the other device says of a code: who it is and its network, that it is full, or that nothing gets there. */
    private sealed interface Answer {
        class Paired(val name: String, val network: Network?) : Answer
        data object Full : Answer
        data object Unsupported : Answer
    }

    /** Reads a code another device shows. */
    private suspend fun pair(code: String): LinkResult {
        val channel = LinkCrypto.pairChannel(code, work)
        val welcomed = CompletableDeferred<ServerMessage.Welcome>()
        val answer = CompletableDeferred<Answer>()
        var other: String? = null
        val me = self()
        val talk = LinkConversation(
            channel, me, transports, scope, work,
            object : ConversationListener {
                override fun onServer(message: ServerMessage) {
                    if (message is ServerMessage.Welcome) welcomed.complete(message)
                    // The server does not know `data`.
                    if (message is ServerMessage.Error && message.code == "bad_message") answer.complete(Answer.Unsupported)
                }

                override fun onMessage(message: JsonObject, from: String) {
                    if (from != other) return
                    when (message.text("k")) {
                        "paired" -> answer.complete(Answer.Paired(nameIn(message), (message["net"] as? JsonObject)?.let(Network::read)))
                        "pair.no" -> answer.complete(Answer.Full)
                    }
                }
            },
        )
        try {
            val welcome = withTimeoutOrNull(CONNECT_MS) { welcomed.await() } ?: return failed(LinkFailure.OFFLINE)
            val there = welcome.devices.firstOrNull { it.online && it.deviceId != me.deviceId }?.deviceId
                ?: return failed(LinkFailure.NOT_FOUND)
            store.serverOffset = welcome.serverMs - nowMs()
            val mine = joining()
            if (mine.inside.size >= Network.MAX_DEVICES && mine[there]?.inside != true) return failed(LinkFailure.TOO_MANY)
            other = there
            val secret = LinkCrypto.randomHex(32)
            val sent = talk.send(
                there,
                message("pair") {
                    put("key", secret)
                    put("room", mine.room!!.id)
                    put("device", buildJsonObject { put("id", me.deviceId); put("name", me.name) })
                    put("net", mine.toJson())
                },
            )
            if (!sent) return failed(LinkFailure.OFFLINE)
            return when (val heard = withTimeoutOrNull(ANSWER_MS) { answer.await() }) {
                null -> failed(LinkFailure.NO_ANSWER)
                Answer.Unsupported -> failed(LinkFailure.UNSUPPORTED)
                Answer.Full -> failed(LinkFailure.TOO_MANY)
                is Answer.Paired -> {
                    keep(StoredLink(secret, there, heard.name), mine, heard.network, platformOf(welcome, there))
                    LinkResult.Linked(nameOf(there) ?: heard.name)
                }
            }
        } finally {
            talk.close()
        }
    }

    /**
     * Shows a code for another device to read, [onCode] being told it, or null while there is no connection. A code that
     * runs out is followed by another. Ends when one has linked, or with whoever asked.
     */
    suspend fun show(onCode: (String?) -> Unit): LinkResult = linking.withLock {
        withContext(scope.coroutineContext[ContinuationInterceptor]!!) {
            var result: LinkResult? = null
            while (result == null) result = showOne(onCode)
            result
        }
    }

    private suspend fun showOne(onCode: (String?) -> Unit): LinkResult? {
        onCode(null)
        val code = LinkCrypto.newCode()
        val channel = LinkCrypto.pairChannel(code, work)
        val done = CompletableDeferred<LinkResult>()
        val asked = Channel<Pair<String, JsonObject>>(Channel.UNLIMITED)
        var room: ServerMessage.Welcome? = null
        val seen = HashMap<String, String>()
        val me = self()
        val talk = LinkConversation(
            channel, me, transports, scope, work,
            object : ConversationListener {
                override fun onServer(message: ServerMessage) {
                    when (message) {
                        is ServerMessage.Welcome -> {
                            store.serverOffset = message.serverMs - nowMs()
                            room = message
                            onCode(code)
                        }
                        is ServerMessage.Devices -> message.devices.forEach { seen[it.deviceId] = it.platform }
                        is ServerMessage.Error -> if (message.code == "bad_message") done.complete(failed(LinkFailure.UNSUPPORTED))
                        else -> Unit
                    }
                }

                override fun onOffline() = onCode(null)

                override fun onMessage(message: JsonObject, from: String) {
                    if (message.text("k") == "pair") asked.trySend(from to message)
                }
            },
        )
        val answering = scope.launch {
            for ((from, message) in asked) {
                val secret = message.text("key")?.takeIf { Network.isHex(it, 64) } ?: continue
                val theirRoom = message.text("room")?.takeIf { Network.isHex(it, 32) } ?: continue
                if ((message["device"] as? JsonObject)?.text("id") != from) continue
                val name = nameIn(message)
                val theirs = (message["net"] as? JsonObject)?.let(Network::read)
                val platform = seen[from] ?: room?.let { platformOf(it, from) } ?: "android"
                val mine = joining()
                val together = joined(mine, StoredLink(secret, from, name), theirs, platform)
                if (together.inside.size > Network.MAX_DEVICES) {
                    talk.send(from, message("pair.no") { put("why", "full") })
                    talk.drained()
                    done.complete(failed(LinkFailure.TOO_MANY))
                    return@launch
                }
                val answered = talk.send(
                    from,
                    message("paired") {
                        put("device", buildJsonObject { put("id", me.deviceId); put("name", me.name) })
                        put("net", together.toJson())
                    },
                )
                if (!answered || !talk.drained()) continue
                delay(LINGER_MS)
                // A version before networks has a room of its own and takes no other.
                val base = if (theirs == null) mine.movedTo(theirRoom, serverNow(), me.deviceId) else mine
                if (theirs == null) roomOwner = roomOwner ?: from
                keep(StoredLink(secret, from, name), base, theirs, platform)
                done.complete(LinkResult.Linked(nameOf(from) ?: name))
                return@launch
            }
        }
        return try {
            withTimeoutOrNull(CODE_LASTS_MS) { done.await() }
        } finally {
            answering.cancel()
            talk.close()
        }
    }

    private fun nameIn(message: JsonObject): String =
        Network.cleanName((message["device"] as? JsonObject)?.text("name")) ?: "Auden"

    private fun nameOf(id: String): String? = network[id]?.takeIf { it.inside }?.name

    private fun platformOf(welcome: ServerMessage.Welcome, id: String): String =
        welcome.devices.firstOrNull { it.deviceId == id }?.platform ?: "pc"

    /** This device's network as it goes to another: itself in it as of now, and a room, which gives way to one already in use. */
    private fun joining(): Network {
        val mine = network.withSelf()
        return if (mine.room != null) mine else mine.copy(room = NetRoom(LinkCrypto.randomHex(16), Stamp(1, myId)))
    }

    /** [mine] with whoever is at the other end of [link], and its network where it knows of them. */
    private fun joined(mine: Network, link: StoredLink, theirs: Network?, platform: String): Network {
        var all = if (theirs == null) mine else mine.merge(theirs)
        // Both are here now, whatever one that was in it before and forgot it is remembered to have done.
        if (all[myId]?.inside != true) all = all.withSelf()
        val known = all[link.id]
        if (theirs?.get(link.id) != null) {
            if (known?.inside == true) return all
            return all.with(known!!.copy(inside = true, at = known.at.next(serverNow(), myId), pub = theirs[link.id]!!.pub))
        }
        val named = known?.takeIf { it.named.t > 1 }
        return all.with(
            Member(
                id = link.id,
                platform = platform,
                inside = true,
                at = (known?.at ?: Stamp(0, "")).next(serverNow(), myId),
                pub = null,
                name = named?.name ?: link.name,
                named = named?.named ?: Stamp(0, ""),
            ),
        )
    }

    /** Saves a link the other device has already accepted: queued, so a caller that goes away does not undo half of it. */
    private suspend fun keep(link: StoredLink, mine: Network, theirs: Network?, platform: String) {
        val done = CompletableDeferred<Unit>()
        enqueue {
            try {
                // A first link starts from nothing: what an earlier one left would read as deletions.
                if (links.isEmpty()) library.forget()
            } finally {
                store.links = store.links.filterNot { it.id == link.id } + link
                speaks.remove(link.id)
                // Linked again, it is as new: its channel has another key and it may have been set up anew.
                peers.remove(link.id)?.let(::shut)
                links = links.filterNot { it.id == link.id }
                // What was told meanwhile is not lost: this is one more copy to merge.
                adopt(joined(network.merge(mine), link, theirs, platform))
                enableConnect()
                tellNetworkToAll(but = link.id)
                enqueue { look() }
                done.complete(Unit)
            }
        }
        done.await()
    }

    private fun shut(peer: Peer) {
        peer.setup?.cancel()
        peer.talk.close()
    }

    // ---- The network ------------------------------------------------------------------------

    /** Makes [next] what this device knows, and opens and closes channels to match. */
    private fun adopt(next: Network) {
        val before = links
        store.network = next
        store.links = store.links.filter { next[it.id]?.inside == true }
        links = reachable()
        val now = links.associateBy { it.id }
        val changed = before.filter { now[it.id]?.secret != it.secret }
        for (gone in changed) {
            speaks.remove(gone.id)
            val peer = peers.remove(gone.id) ?: continue
            if (gone.id in now) shut(peer) else goodbye(peer)
        }
        if (next.inside.none { it.id != myId }) {
            forgetNetwork()
            return
        }
        val new = links.filter { link -> before.none { it.id == link.id && it.secret == link.secret } }
        if (new.isNotEmpty() || changed.isNotEmpty()) {
            val ids = linkedIds()
            enqueue {
                library.setPeers(ids)
                new.forEach { library.joined(it.id) }
            }
        }
        if (active) links.forEach(::openPeer)
        watchOrNot()
        show()
        roomSoon()
    }

    /** Tells whoever is out that it is, if it is there to hear it, and closes the channel. */
    private fun goodbye(peer: Peer) {
        peer.setup?.cancel()
        if (!peer.online) return peer.talk.close()
        scope.launch {
            withTimeoutOrNull(GOODBYE_MS) {
                if (peer.talk.send(peer.id, message("unlink")) && peer.talk.drained()) delay(LINGER_MS)
            }
            peer.talk.close()
        }
    }

    private fun peersWithNetwork() = peers.values.filter { it.online && it.knowsNetwork == true }

    private suspend fun tellNetwork(peer: Peer) = say(peer, message("net") { network.write(this) })

    /** What this device knows, to everyone who knows of networks; the rest only hear of the room, in a `hi`. */
    private fun tellNetworkToAll(but: String? = null, room: String? = null) {
        peersWithNetwork().forEach { if (it.id != but) enqueue { tellNetwork(it) } }
        if (room != network.room?.id) peers.values.filter { it.online && it.knowsNetwork == false }.forEach { enqueue { greet(it) } }
    }

    private suspend fun hearNetwork(peer: Peer, theirs: Network) {
        val before = network
        peer.knowsNetwork = true
        val merged = before.merge(theirs)
        // Out, by someone who said so to the rest and not here.
        if (merged[myId]?.inside != true) return forgetNetwork()
        if (merged != before) {
            adopt(merged)
            tellNetworkToAll(but = peer.id, room = before.room?.id)
        }
        // What it lacks; two that know the same have nothing more to say.
        if (merged != theirs) tellNetwork(peer)
    }

    /** A `hi` of a version before networks: its name is told on its behalf, and a phone's room is the network's. */
    private fun hearOld(peer: Peer, message: JsonObject) {
        val before = network
        var next = before
        val name = Network.cleanName(message.text("name"))
        val said = store.links.firstOrNull { it.id == peer.id }
        val member = next[peer.id] ?: return
        if (name != null && said != null && (name != said.name || member.named.t == 0L && name != member.name)) {
            store.links = store.links.map { if (it.id == peer.id) it.copy(name = name) else it }
            next = next.renamed(peer.id, name, serverNow(), myId)
        }
        val room = message.text("room")?.takeIf { Network.isHex(it, 32) }
        if (room != null) {
            if (roomOwner == null) roomOwner = peer.id
            if (member.platform == "pc") next = next.with(next[peer.id]!!.copy(platform = "android", at = member.at.next(serverNow(), myId)))
            if (roomOwner == peer.id && room != next.room?.id) next = next.movedTo(room, serverNow(), myId)
        }
        if (next == before) return
        adopt(next)
        tellNetworkToAll(room = before.room?.id)
    }

    /**
     * Someone went and the room is still the one it knows. Whoever takes a device out changes the room as well; after one
     * that went on its own it is for one of those left: the first by id, or anybody if in a while it has not been.
     */
    private fun roomSoon() {
        if (!network.needsRoom || roomOwner != null) {
            rooming?.cancel()
            rooming = null
            return
        }
        if (rooming?.isActive == true) return
        rooming = scope.launch {
            if (peersWithNetwork().any { it.id < myId }) delay(ROOM_MS)
            rooming = null
            if (!network.needsRoom || roomOwner != null || links.isEmpty()) return@launch
            val before = network.room?.id
            adopt(network.movedTo(LinkCrypto.randomHex(16), serverNow(), myId))
            tellNetworkToAll(room = before)
        }
    }

    /** Another name for [id], this device or any other, everywhere. */
    fun rename(id: String, name: String) {
        val clean = Network.cleanName(name) ?: return
        scope.launch {
            if (id == myId) store.ownName = clean
            if (network[id]?.inside == true) {
                store.network = network.renamed(id, clean, serverNow(), myId)
                tellNetworkToAll(room = if (id == myId) null else network.room?.id)
            }
            show()
        }
    }

    /** Takes [id] out of the network, whoever linked it. */
    fun remove(id: String) {
        scope.launch { putOut(id) }
    }

    private fun putOut(id: String) {
        if (id == myId || network[id]?.inside != true) return
        if (roomOwner == id) roomOwner = null
        val before = network.room?.id
        var next = network.without(id, serverNow(), myId)
        // Whoever left knows the old room and must not stay in it.
        if (roomOwner == null) next = next.movedTo(LinkCrypto.randomHex(16), serverNow(), myId)
        adopt(next)
        tellNetworkToAll(room = before)
    }

    /** This device leaves: the others are told, and nothing of the network stays here. The music does. */
    fun leave() {
        scope.launch {
            val last = message("net") { network.without(myId, serverNow(), myId).write(this) }
            val there = peers.values.filter { it.online }
            peers.values.removeAll(there.toSet())
            for (peer in there) {
                peer.setup?.cancel()
                launch {
                    withTimeoutOrNull(GOODBYE_MS) {
                        val word = if (peer.knowsNetwork == true) last else message("unlink")
                        if (peer.talk.send(peer.id, word) && peer.talk.drained()) delay(LINGER_MS)
                    }
                    peer.talk.close()
                }
            }
            forgetNetwork()
        }
    }

    private fun forgetNetwork() {
        val closing = peers.values.toList()
        peers.clear()
        closing.forEach(::shut)
        rooming?.cancel()
        rooming = null
        roomOwner = null
        speaks.clear()
        // A name it was given outlives the network it was given in.
        network[myId]?.takeIf { it.named.t > 1 }?.let { store.ownName = it.name }
        store.forgetNetwork()
        links = emptyList()
        watchOrNot()
        show()
        enqueue { if (links.isEmpty()) library.forget() }
    }

    // ---- When to send what ------------------------------------------------------------------

    /** The library is watched while there is another device, whether or not channels are open or syncing is on. */
    private fun watchOrNot() {
        val wanted = links.isNotEmpty()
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
                put("name", self().name)
                put("sync", store.sync)
                network.room?.let { put("room", it.id) }
                put("net", Network.VERSION)
            },
        )
    }

    /** Looked at with every other device away or syncing off too, so each change keeps the time it was made. */
    private suspend fun look() {
        if (links.isEmpty()) return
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
     * [changed] goes to every device syncing (except [but]); [accepted], what [from] sent, to every one but it.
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
                val network = (message["net"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 0L
                peer.knowsNetwork = network >= 1
                // Who is in, told before the library is compared.
                if (network >= 1) {
                    if (roomOwner == peer.id) roomOwner = null
                    tellNetwork(peer)
                } else {
                    hearOld(peer, message)
                }
                // A second `hi` may be a reconnection this side never saw, and theirs forgot our flag with it.
                if (again) greetBack(peer)
                compare(peer)
            }

            "net" -> hearNetwork(peer, Network.read(message))

            // From a device that knows of networks it means being out of this one; from another, that link's end.
            "unlink" -> if (peer.knowsNetwork ?: (network[peer.id]?.pub != null)) {
                forgetNetwork()
            } else {
                // It has said it: nothing to tell it back.
                peers.remove(peer.id)?.let(::shut)
                putOut(peer.id)
            }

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
            enqueue { if (store.sync && links.isNotEmpty() && mergesTwins()) tell(library.mergeTwins().changed) }
        }
    }

    /** One device does it for all: two doing it at once would each tell the other's half done. */
    private fun mergesTwins(): Boolean =
        peers.values.none { it.id < myId && syncing(it) && network[it.id]?.platform == "android" }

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

    /** The backup, as a computer being set up from this device asked for it. One at a time each. */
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

    companion object {
        private const val TAG = "AudenLink"
        const val CONNECT_MS = 12_000L
        const val ANSWER_MS = 15_000L
        const val GOODBYE_MS = 2_000L

        /** How long a code shown here is good for. */
        const val CODE_LASTS_MS = 10 * 60_000L

        /** Whoever goes on its own leaves the room to change to one device; the others wait this long for it. */
        const val ROOM_MS = 10_000L
        private const val LINGER_MS = 200L

        /** Edits come in bursts: one look for all of them. */
        const val LOOK_MS = 2_500L
        const val LOOK_MAX_MS = 10_000L

        /** The listening changes with every song, and a month of it is told whole. */
        const val PLAYS_MS = 5 * 60_000L
        /** `hi`'s `v`: how the library is told. Nothing is synced with a device that tells it in another way. */
        const val SYNC_VERSION = 2
        const val GREET_BACK_MS = 30_000L
        const val MERGE_MS = 5_000L
        private val FIRST_LOOKS_MS = longArrayOf(0L, 5_000L, 20_000L, 60_000L)
        private const val RECORDS = 400
        private const val PLAY_RECORDS = 4
        private const val MAX_PUT_CHARS = 2 * 1024 * 1024
    }
}
