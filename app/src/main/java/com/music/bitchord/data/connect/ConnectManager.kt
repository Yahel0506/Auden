package com.music.bitchord.data.connect

import com.music.bitchord.data.DebugLog as Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * What this device's player offers Auden Connect, and what Connect asks of it.
 * [com.music.bitchord.playback.ConnectSync] answers it with the ExoPlayer; a test answers it with a fake.
 *
 * Every method is called on the manager's scope (the main thread in the app), which is also the player's.
 */
interface ConnectLocal {
    /** What is loaded as the protocol states it, or null when there is nothing to share (empty, a local file, a DJ clip). */
    fun snapshot(): PlaybackState?

    /** The loaded queue is a Listen Together party's: not a session to carry to another device. */
    fun isPartyQueue(): Boolean

    /** This device's own output level, 0..1. */
    fun volume(): Double

    /** Replace the queue with [state]'s, at its index and position, and sound when [play]; [done] when applied. */
    fun takeover(state: PlaybackState, play: Boolean, done: () -> Unit)

    /** Stop sounding, keeping the queue (this device just became a remote). */
    fun pause()

    /** Do what a remote asked of the active device. */
    fun applyCommand(command: Command)

    /** [applyCommand] for a `load` whose queue is known to come from [source]. */
    fun applyLoad(command: Command, source: ConnectSource) = applyCommand(command)

    /** Whether this player answers [now]: without it, nothing beside the protocol's own frames is said or asked. */
    val tellsNow: Boolean get() = false

    /**
     * The rest of what [snapshot] last stated: the exact clock, the source, AutoPlay and each row's section, dated
     * [serverNowMs]. Null when there is nothing to share.
     */
    fun now(serverNowMs: Long): ConnectNow? = null

    /** A remote turned AutoPlay on or off here. */
    fun applyAutoSwitch(on: Boolean) = Unit

    /** A remote chose a kind of songs for this device's AutoPlay; null is the plain radio. */
    fun applyAutoChip(chip: String?) = Unit

    /** A remote changed AutoMix: only what it changed is set. */
    fun applyMix(change: ConnectMix) = Unit
}

/**
 * What another device is playing, as it last said so, and the server time it said it. [now] is the rest of it, from a
 * device that tells it (see [ConnectNow]).
 */
data class RemoteSession(val state: PlaybackState, val atServerMs: Long, val now: ConnectNow? = null) {
    /** [now] when it speaks of the song of [state], and not of the one before or after. */
    val clock: ConnectNow? get() = now?.takeIf { it.song == state.current?.videoId }

    /** The song's length: the playing device's own measure, or what its card says. */
    val durationMs: Long? get() = clock?.lengthMs ?: state.current?.durationSec?.takeIf { it > 0 }?.let { it * 1000L }

    /** Where the song is at the server time [serverNowMs]. */
    fun headMs(serverNowMs: Long): Long {
        val c = clock ?: return playheadMs(state, atServerMs, serverNowMs, durationMs)
        val at = (if (state.isPlaying) c else c.copy(moving = false)).headMs(serverNowMs)
        return durationMs?.let { minOf(at, it) } ?: at
    }
}

/**
 * Auden Connect, the logic: one signed-in account's devices handing playback to each other.
 * `web/app/src/auden/connect/session.ts` is the same thing for the browser and this class keeps its semantics.
 *
 * This device is either the ACTIVE one (it makes the sound and publishes what it plays) or a REMOTE (its
 * player is silent, and [remote] is what the active one last said). The room only ever has one active device.
 *
 * Who may claim: only when the user starts playback on this phone ([onLocalIntent], fed by the player's
 * user-action door) or when the socket (re)connects with something already playing. A release pauses the
 * player, and nothing the player then does by itself brings the claim back; so a remote session stays put
 * until the user presses play here.
 *
 * Threading: everything runs on [scope] (the main thread in the app); socket frames are posted onto it.
 */
class ConnectManager(
    private val scope: CoroutineScope,
    private val factory: ConnectTransportFactory,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val debounceMs: Long = PUBLISH_DEBOUNCE_MS,
    private val heartbeatMs: Long = ConnectLimits.STATE_HEARTBEAT_MS,
    private val intentSettleMs: Long = INTENT_SETTLE_MS,
) {
    private val _status = MutableStateFlow(ConnectStatus.OFF)
    private val _devices = MutableStateFlow<List<DeviceEntry>>(emptyList())
    private val _activeDeviceId = MutableStateFlow<String?>(null)
    private val _remote = MutableStateFlow<RemoteSession?>(null)
    private val _mirroring = MutableStateFlow(false)

    val status: StateFlow<ConnectStatus> = _status.asStateFlow()

    /** The account's devices that are online now (this one included), in the room's order. */
    val devices: StateFlow<List<DeviceEntry>> = _devices.asStateFlow()
    val activeDeviceId: StateFlow<String?> = _activeDeviceId.asStateFlow()

    /** Another device's playback while it is the active one; null when this device is, or nothing is. */
    val remote: StateFlow<RemoteSession?> = _remote.asStateFlow()

    /**
     * True while this phone's player shows another device's session as its own, silent: the queue is kept in the
     * player, the transport goes to [remoteCommand] and the clock is [remotePlayheadMs]. It is [isRemote] unless
     * the user started something else here ([leaveMirror]), until the room's active device changes.
     */
    val mirroring: StateFlow<Boolean> = _mirroring.asStateFlow()

    var myId: String = ""
        private set

    /** serverNow - localNow, from the welcome. */
    var offsetMs: Long = 0L
        private set

    private var transport: ConnectTransport? = null
    private var local: ConnectLocal? = null
    private var run = 0
    private var applying = false
    private var debounce: Job? = null
    private var intent: Job? = null
    private var heartbeat: Job? = null

    /** The user started something of their own here while another device was playing; see [leaveMirror]. */
    private var leftMirror = false

    /** The last `now` of each device, this session's and the one about to begin: a claim's comes just before it. */
    private val nows = HashMap<String, ConnectNow>()

    /** What the others were last told, and which of them. */
    private var told: ConnectNow? = null
    private val toldTo = HashSet<String>()
    private var askedNow: String? = null
    private var watch: Job? = null
    private var announce: Job? = null

    /** AutoMix changes not sent yet: a slider moves many times a second, and each frame is a request. */
    private var pendingMix = ConnectMix()
    private var mixJob: Job? = null

    /** The source a remote gave for the `load` it is about to send, and when. */
    private class Coming(val from: String, val message: SideMessage.LoadSource, val atMs: Long)
    private var coming: Coming? = null

    /**
     * The `now` of the device this one is taking the music from, for the queue it hands over: read by
     * [ConnectLocal.takeover], and gone after it.
     */
    var inherited: ConnectNow? = null
        private set

    val isActive: Boolean get() = myId.isNotEmpty() && _activeDeviceId.value == myId

    /** True while another device is the one making sound and this one is its remote. */
    val isRemote: Boolean get() = _remote.value != null && _activeDeviceId.value.let { it != null && it != myId }

    val isMirroring: Boolean get() = _mirroring.value

    private fun setActive(id: String?) {
        if (id != _activeDeviceId.value) {
            leftMirror = false
            askedNow = null
            mixJob?.cancel()
            pendingMix = ConnectMix()
            forgetTold()
        }
        _activeDeviceId.value = id
        refreshMirroring()
    }

    private fun setRemote(session: RemoteSession?) {
        _remote.value = session
        refreshMirroring()
    }

    private fun forgetTold() {
        told = null
        toldTo.clear()
    }

    private fun refreshMirroring() {
        _mirroring.value = local != null && !leftMirror && isRemote
    }

    /**
     * The user starts something new on this phone while it mirrors another device: the mirror ends, the player is
     * the phone's own again, and the claim that follows ([onLocalIntent]) makes the phone the active device. When
     * nothing can be claimed (a local file, a party) the other device just plays on and the phone stays out of it
     * until the active device changes.
     */
    fun leaveMirror() {
        if (!_mirroring.value) return
        leftMirror = true
        refreshMirroring()
    }

    fun serverNowMs(): Long = nowMs() + offsetMs

    /** Where the remote song is now, in ms, by the server's clock; 0 without one. */
    fun remotePlayheadMs(): Long {
        return _remote.value?.headMs(serverNowMs()) ?: 0L
    }

    /** Joins [room] as [device] until [stop]. Calling it again leaves the first room. */
    fun start(room: String, device: ConnectDevice, local: ConnectLocal) {
        stop()
        this.local = local
        myId = device.deviceId
        val mine = ++run
        val listener = object : ConnectTransportListener {
            override fun onMessage(message: ServerMessage) {
                scope.launch { if (run == mine) handle(message) }
            }

            override fun onStatus(status: ConnectStatus) {
                scope.launch { if (run == mine) _status.value = status }
            }
        }
        val t = factory.create(room, device, listener)
        transport = t
        t.start()
        heartbeat = scope.launch {
            while (true) {
                delay(heartbeatMs)
                if (isActive && local.snapshot()?.isPlaying == true) publish()
            }
        }
        if (local.tellsNow) {
            // The others count on their own: only a playhead that left theirs behind (a stall, a tempo change) is said.
            watch = scope.launch {
                while (true) {
                    delay(CLOCK_CHECK_MS)
                    if (isActive) tell()
                }
            }
        }
    }

    fun stop() {
        run++
        heartbeat?.cancel(); heartbeat = null
        debounce?.cancel(); debounce = null
        intent?.cancel(); intent = null
        watch?.cancel(); watch = null
        announce?.cancel(); announce = null
        mixJob?.cancel(); mixJob = null
        pendingMix = ConnectMix()
        transport?.stop()
        transport = null
        local = null
        applying = false
        leftMirror = false
        nows.clear()
        forgetTold()
        askedNow = null
        coming = null
        inherited = null
        _status.value = ConnectStatus.OFF
        _devices.value = emptyList()
        _activeDeviceId.value = null
        _remote.value = null
        _mirroring.value = false
    }

    /** The network came back: do not wait out the backoff. */
    fun nudge() {
        transport?.nudge()
    }

    // ---- The player told us something --------------------------------------------------------

    /**
     * The player changed (track, queue, play state, shuffle, repeat, volume, a seek). The active device says
     * so to the room; any other device ignores it, because only the user starting playback claims.
     */
    fun onLocalChanged() {
        if (isActive) publishSoon()
    }

    /** Something only [ConnectLocal.now] says changed (AutoPlay, its chips, a song starting to sound). */
    fun onLocalNowChanged() {
        if (!isActive || local?.tellsNow != true) return
        announce?.cancel()
        announce = scope.launch {
            delay(debounceMs)
            tell()
        }
    }

    /**
     * The user did something to this player. If this is not the active device and it is now playing, that
     * is "start playback here": claim. Delayed a moment because one gesture is several player calls
     * (queue, prepare, play) and the claim must carry the finished queue.
     */
    fun onLocalIntent() {
        if (local == null) return
        if (isActive) {
            publishSoon()
            return
        }
        intent?.cancel()
        intent = scope.launch {
            delay(intentSettleMs)
            claimIfPlaying()
        }
    }

    // ---- Sending ----------------------------------------------------------------------------

    private fun send(message: ClientMessage): Boolean = transport?.send(message) ?: false

    /** The active device says where it is. */
    private fun publish() {
        val l = local ?: return
        if (!isActive || applying) return
        val state = l.snapshot() ?: PlaybackState.IDLE.copy(volume = l.volume())
        tell()
        send(ClientMessage.State(state.trimmedForWire()))
    }

    private fun side(to: String, message: SideMessage): Boolean = send(ClientMessage.Data(to, SideCodec.encode(message)))

    /** Tells the others what [ConnectLocal.now] says, when it is news to them (or to one that just came). */
    private fun tell() {
        val l = local ?: return
        if (!l.tellsNow || applying) return
        val others = _devices.value.map { it.deviceId }.filter { it != myId }
        toldTo.retainAll(others.toSet())
        if (others.isEmpty()) return
        val now = l.now(serverNowMs()) ?: return
        val same = told?.let { now.saysNoMoreThan(it, CLOCK_DRIFT_MS) } == true
        val to = if (same) others - toldTo else others
        if (to.isEmpty()) return
        if (!same) {
            told = now
            toldTo.clear()
        }
        for (id in to) if (side(id, SideMessage.Now(now))) toldTo += id
    }

    /** Asks the playing device, once, for what it has not told: it was playing before this one came. */
    private fun askNow() {
        val active = _activeDeviceId.value ?: return
        if (local?.tellsNow != true || active == myId || askedNow == active || nows[active] != null) return
        if (side(active, SideMessage.AskNow)) askedNow = active
    }

    private fun sessionOf(from: String?, state: PlaybackState, atServerMs: Long) =
        RemoteSession(state, atServerMs, from?.let(nows::get))

    private fun publishSoon() {
        debounce?.cancel()
        debounce = scope.launch {
            delay(debounceMs)
            publish()
        }
    }

    // ---- Becoming active, and giving it up ----------------------------------------------------

    private fun claimIfPlaying() {
        val l = local ?: return
        if (_status.value != ConnectStatus.ONLINE || isActive || applying) return
        // A party's queue is the party's, not a session to carry to another device.
        if (l.isPartyQueue()) return
        val state = l.snapshot() ?: return
        if (!state.isPlaying) return
        setActive(myId)
        setRemote(null)
        tell()
        send(ClientMessage.Claim(state.trimmedForWire()))
    }

    private fun takeover(state: PlaybackState?, play: Boolean) {
        val l = local ?: return
        // What the queue was where it comes from, so it is the same one here: its source, its sections, its AutoPlay.
        val before = _remote.value?.now ?: _activeDeviceId.value?.let(nows::get)
        setActive(myId)
        setRemote(null)
        if (state == null || state.index < 0 || state.queue.isEmpty() || !state.isWellFormed()) return
        applying = true
        inherited = before?.takeIf { it.song == state.current?.videoId || it.tiers.length == state.queue.size }
        l.takeover(state, play) {
            applying = false
            inherited = null
            publish()
        }
    }

    private fun release(to: String?) {
        val l = local ?: return
        val mine = l.snapshot()
        // Until the other device speaks, what this one was playing is what it now shows.
        val now = if (l.tellsNow && mine != null) l.now(serverNowMs()) else null
        l.pause()
        setActive(to)
        setRemote(mine?.let { RemoteSession(it.copy(isPlaying = true), serverNowMs(), now) })
    }

    // ---- Messages ---------------------------------------------------------------------------

    internal fun handle(message: ServerMessage) {
        when (message) {
            is ServerMessage.Welcome -> {
                offsetMs = message.serverMs - nowMs()
                _devices.value = message.devices.filter { it.online }
                setActive(message.activeDeviceId)
                setRemote(
                    message.state?.normalized()
                        ?.takeIf { message.activeDeviceId != null && message.activeDeviceId != myId && it.isWellFormed() }
                        ?.let { sessionOf(message.activeDeviceId, it, message.stateServerMs) },
                )
                nows.keys.retainAll(_devices.value.mapTo(HashSet()) { it.deviceId })
                askNow()
                pauseIfActiveGone()
                // A restart leaves the room thinking this device still plays: say what it really holds.
                if (message.activeDeviceId == myId) publish() else claimIfPlaying()
            }

            is ServerMessage.Devices -> {
                _devices.value = message.devices.filter { it.online }
                setActive(message.activeDeviceId)
                if (message.activeDeviceId == null || message.activeDeviceId == myId) setRemote(null)
                else pauseIfActiveGone()
                nows.keys.retainAll(_devices.value.mapTo(HashSet()) { it.deviceId })
                // Someone who just came has been told nothing.
                if (isActive) tell()
            }

            is ServerMessage.State -> {
                if (message.from.isNotEmpty() && message.from == myId) return
                val state = message.state.normalized()
                if (!state.isWellFormed()) return
                setRemote(if (isActive) null else sessionOf(message.from, state, message.serverMs))
                askNow()
            }

            is ServerMessage.Remote -> {
                if (isActive) {
                    val source = sourceFor(message)
                    if (source != null) local?.applyLoad(message.command, source) else local?.applyCommand(message.command)
                    publishSoon()
                }
            }

            is ServerMessage.Takeover -> takeover(message.state?.normalized(), message.play)

            is ServerMessage.Release ->
                if (isActive || _activeDeviceId.value == null) release(message.to)

            is ServerMessage.Pong -> Unit
            is ServerMessage.Data -> SideCodec.parse(message.data)?.let { onSide(message.from, it) }
            is ServerMessage.Error -> Log.w(TAG, "connect error: ${message.code}")
        }
    }

    private fun onSide(from: String, message: SideMessage) {
        val l = local ?: return
        if (!l.tellsNow || from == myId) return
        when (message) {
            is SideMessage.Now -> {
                nows[from] = message.now
                val session = _remote.value
                // Kept, when it is not the playing device's: its claim comes right behind.
                if (from == _activeDeviceId.value && !isActive && session != null) setRemote(session.copy(now = message.now))
            }
            is SideMessage.AutoSwitch -> if (isActive) {
                l.applyAutoSwitch(message.on)
                onLocalNowChanged()
            }
            is SideMessage.AutoChip -> if (isActive) {
                l.applyAutoChip(message.chip)
                onLocalNowChanged()
            }
            is SideMessage.Mix -> if (isActive) {
                l.applyMix(message.change)
                // Said again even if nothing moved: the sender already shows its change, and one that did not take must go.
                toldTo -= from
                onLocalNowChanged()
            }
            is SideMessage.LoadSource -> coming = Coming(from, message, nowMs())
            SideMessage.AskNow -> if (isActive) {
                toldTo -= from
                tell()
            }
        }
    }

    /** Where the queue of this `load` comes from, if its sender said so just before it. */
    private fun sourceFor(message: ServerMessage.Remote): ConnectSource? {
        if (message.command.action != CommandAction.LOAD) return null
        val c = coming ?: return null
        coming = null
        val song = message.command.index?.let { message.command.tracks?.getOrNull(it) }?.videoId
        return c.message.source.takeIf { c.from == message.from && c.message.song == song && nowMs() - c.atMs < SOURCE_WAIT_MS }
    }

    /**
     * The device that was playing dropped off the room's list — it did not hand over, it went. The room holds its session
     * for a while before letting it go, and until then the session mirrored here would carry on as if it were
     * still sounding: it is paused where it stood.
     */
    private fun pauseIfActiveGone() {
        val active = _activeDeviceId.value ?: return
        if (active == myId || _devices.value.any { it.deviceId == active }) return
        val session = _remote.value ?: return
        if (!session.state.isPlaying) return
        val head = remotePlayheadMs()
        val at = serverNowMs()
        setRemote(
            RemoteSession(
                session.state.copy(isPlaying = false, positionMs = head),
                at,
                session.now?.copy(positionMs = head, atServerMs = at, moving = false),
            ),
        )
    }

    // ---- What the user does -----------------------------------------------------------------

    /** Plays on [targetId]: this device or another one. */
    fun switchTo(targetId: String) {
        val l = local ?: return
        if (targetId == _activeDeviceId.value) return
        val remoteNow = _remote.value
        if (targetId == myId) {
            send(ClientMessage.Transfer(myId, remoteNow?.state?.isPlaying ?: true))
            return
        }
        val mine = if (isActive) l.snapshot() else null
        if (isActive && mine == null) return
        // The room hands over the last state it holds: make it this moment's.
        if (mine != null) send(ClientMessage.State(mine.trimmedForWire()))
        send(ClientMessage.Transfer(targetId, mine?.isPlaying ?: (remoteNow?.state?.isPlaying ?: true)))
    }

    /**
     * A control for the device that is playing (the mirrored player's buttons, a queue edit); false when there is
     * none to drive. The session shown here is updated at once as the command will leave it, and the active
     * device's next state is the truth.
     */
    fun remoteCommand(command: Command, source: ConnectSource? = null): Boolean {
        val current = _remote.value
        if (current == null || isActive) return false
        val first = command.index?.let { command.tracks?.getOrNull(it) }?.videoId
        if (command.action == CommandAction.LOAD && source != null && first != null && current.now != null) {
            _activeDeviceId.value?.let { side(it, SideMessage.LoadSource(first, source)) }
        }
        val sent = send(ClientMessage.Remote(command = command))
        if (sent) {
            val state = current.state
            val now = serverNowMs()
            val head = remotePlayheadMs()
            val next = state.afterCommand(command, head)
            if (next !== state) {
                // A command that moves the playhead or the play state starts a new clock; a queue edit leaves it.
                val rest = current.now?.afterCommand(command, state, next, now)
                    ?.let { if (command.action == CommandAction.LOAD) it.copy(source = source, dj = null) else it }
                setRemote(RemoteSession(next, if (command.reanchors()) now else current.atServerMs, rest))
            }
        }
        return sent
    }

    /** Turns AutoPlay on or off on the device that is playing; false when there is none, or it does not share it. */
    fun remoteAutoSwitch(on: Boolean): Boolean = remoteAuto(SideMessage.AutoSwitch(on)) { it.copy(on = on) }

    /** Chooses a kind of songs on the device that is playing (null: the plain radio); false as [remoteAutoSwitch]. */
    fun remoteAutoChip(chip: String?): Boolean =
        remoteAuto(SideMessage.AutoChip(chip)) { it.copy(chip = chip, loading = it.on) }

    /**
     * Changes AutoMix on the device that is playing; false when there is none, or it does not share it. Shown at once, and
     * sent when the changes stop.
     */
    fun remoteMix(change: ConnectMix): Boolean {
        val session = _remote.value ?: return false
        val mix = session.now?.mix ?: return false
        if (isActive || _activeDeviceId.value == null) return false
        setRemote(session.copy(now = session.now.copy(mix = mix.merged(change))))
        pendingMix = pendingMix.merged(change)
        mixJob?.cancel()
        mixJob = scope.launch {
            delay(debounceMs)
            val send = pendingMix
            pendingMix = ConnectMix()
            val active = _activeDeviceId.value
            if (active != null && !isActive && !send.isEmpty) side(active, SideMessage.Mix(send))
        }
        return true
    }

    private fun remoteAuto(message: SideMessage, then: (ConnectAuto) -> ConnectAuto): Boolean {
        val session = _remote.value ?: return false
        val active = _activeDeviceId.value ?: return false
        val auto = session.now?.auto ?: return false
        if (isActive || !side(active, message)) return false
        setRemote(session.copy(now = session.now.copy(auto = then(auto))))
        return true
    }

    companion object {
        private const val TAG = "ConnectManager"
        const val PUBLISH_DEBOUNCE_MS = 120L
        const val INTENT_SETTLE_MS = 200L

        /** How often the active device looks whether the others still count its playhead right, and how far off is off. */
        const val CLOCK_CHECK_MS = 5_000L
        const val CLOCK_DRIFT_MS = 400L

        /** How long a source waits for the `load` it was sent with. */
        const val SOURCE_WAIT_MS = 10_000L

        /** The app's one manager; the playback service starts it and the UI reads it. */
        val shared: ConnectManager by lazy {
            ConnectManager(
                scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main),
                // A room string may name several rooms (see [MultiRoomTransport]): one socket each, as one.
                factory = ConnectTransportFactory { room, device, listener ->
                    val single = ConnectTransportFactory { id, dev, l ->
                        ConnectClient(
                            serverUrl = com.music.bitchord.BuildConfig.CONNECT_SERVER,
                            room = id,
                            device = dev,
                            listener = l,
                            scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
                        )
                    }
                    val rooms = room.split(MultiRoomTransport.SEPARATOR).filter { it.isNotBlank() }
                    if (rooms.size <= 1) single.create(room, device, listener) else MultiRoomTransport(rooms, device, listener, single)
                },
            )
        }
    }
}
