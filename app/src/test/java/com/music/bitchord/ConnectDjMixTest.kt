package com.music.bitchord

import com.music.bitchord.data.connect.ClientMessage
import com.music.bitchord.data.connect.Command
import com.music.bitchord.data.connect.CommandAction
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectDj
import com.music.bitchord.data.connect.ConnectLocal
import com.music.bitchord.data.connect.ConnectManager
import com.music.bitchord.data.connect.ConnectMix
import com.music.bitchord.data.connect.ConnectNow
import com.music.bitchord.data.connect.ConnectRepeat
import com.music.bitchord.data.connect.ConnectSource
import com.music.bitchord.data.connect.ConnectStatus
import com.music.bitchord.data.connect.ConnectTrack
import com.music.bitchord.data.connect.ConnectTransport
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.ConnectTransportListener
import com.music.bitchord.data.connect.DeviceEntry
import com.music.bitchord.data.connect.PlaybackState
import com.music.bitchord.data.connect.ServerMessage
import com.music.bitchord.data.connect.SideCodec
import com.music.bitchord.data.connect.SideMessage
import com.music.bitchord.data.model.DJ_SOURCE_ID
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.adoptedMix
import com.music.bitchord.playback.described
import com.music.bitchord.playback.sharedRow
import com.music.bitchord.ui.player.ConnectDeviceUi
import com.music.bitchord.ui.player.ConnectUi
import com.music.bitchord.ui.player.withDj
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What `now` says of a DJ session and of AutoMix, and the `mix` message (docs/AUDEN_CONNECT.md). */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectDjMixTest {

    private class FakeTransport(val listener: ConnectTransportListener) : ConnectTransport {
        val sent = mutableListOf<ClientMessage>()
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(message: ClientMessage): Boolean = sent.add(message)
    }

    private class FakeLocal : ConnectLocal {
        var snap: PlaybackState? = null
        var here: ConnectNow? = null
        val mixes = mutableListOf<ConnectMix>()
        override val tellsNow = true
        override fun snapshot() = snap
        override fun isPartyQueue() = false
        override fun volume() = 0.7
        override fun takeover(state: PlaybackState, play: Boolean, done: () -> Unit) = done()
        override fun pause() = Unit
        override fun applyCommand(command: Command) = Unit
        override fun now(serverNowMs: Long) = here?.copy(atServerMs = serverNowMs)
        override fun applyMix(change: ConnectMix) { mixes += change }
    }

    private class Rig(scope: TestScope) {
        val local = FakeLocal()
        lateinit var transport: FakeTransport
        val manager = ConnectManager(
            scope = CoroutineScope(scope.backgroundScope.coroutineContext + UnconfinedTestDispatcher(scope.testScheduler)),
            factory = ConnectTransportFactory { _, _, listener -> FakeTransport(listener).also { transport = it } },
            nowMs = { 10_000L },
        )
        val sent get() = transport.sent
        val side get() = sent.filterIsInstance<ClientMessage.Data>().map { it.to to SideCodec.parse(it.data) }

        fun join(active: String, state: PlaybackState?) {
            manager.start("a".repeat(32), ConnectDevice("me", "Galaxy", "android"), local)
            transport.listener.onStatus(ConnectStatus.ONLINE)
            val devices = listOf("me", "pc").map { DeviceEntry(it, it, "pc", true) }
            hear(ServerMessage.Welcome(10_000, devices, active, state, 10_000))
        }

        fun hear(m: ServerMessage) = transport.listener.onMessage(m)
        fun tellMe(m: SideMessage) = hear(ServerMessage.Data(10_000, "pc", SideCodec.encode(m)))
    }

    private val song = "dQw4w9WgXcQ"
    private val state = PlaybackState(listOf(ConnectTrack(song, "A", "X", durationSec = 200)), 0, 0, true, 0.5, false, ConnectRepeat.OFF)
    private val djSource = ConnectSource("Auden DJ", ConnectSource.Types.DJ, DJ_SOURCE_ID)
    private val mix = ConnectMix(on = false, transition = "AUTO", crossfade = 0)
    private val now = ConnectNow(song, 0, 10_000, false, source = djSource, tiers = "c", dj = ConnectDj(true, true, "Hola"), mix = mix)

    private val golden: File = listOf("src/test/resources", "app/src/test/resources")
        .map { File(it, "connect-side-golden.json") }.first { it.exists() }

    @Test
    fun theSharedGoldenJson_isReadAndWrittenAsTheComputerDoes() {
        val cases = Json.parseToJsonElement(golden.readText()).jsonArray
        assertTrue(cases.size > 10)
        for (case in cases.map { it.jsonObject }) {
            val name = case.getValue("name").jsonPrimitive.content
            val parsed = SideCodec.parse(case.getValue("wire").jsonPrimitive.content)
            val expected = case.getValue("expect")
            if (expected is JsonNull) assertNull(name, parsed)
            else assertEquals(name, expected, Json.parseToJsonElement(SideCodec.encode(parsed!!)))
        }
    }

    @Test
    fun whatTheDjSaysAndTheMix_areNews() {
        assertTrue(now.saysNoMoreThan(now, 400))
        assertFalse(now.copy(dj = ConnectDj(true)).saysNoMoreThan(now, 400))
        assertFalse(now.copy(mix = mix.copy(on = true)).saysNoMoreThan(now, 400))
    }

    @Test
    fun whileTheDjTalks_theComingSongIsTheOneShared() {
        // Rows: a clip, a local file, a song.
        val shareable = listOf(false, false, true)::get
        assertEquals(2, sharedRow(3, 0, talking = true, shareable))
        assertNull(sharedRow(1, 0, talking = true) { false })
        assertNull("a song that cannot travel is not replaced", sharedRow(3, 1, talking = false, shareable))
        assertEquals(2, sharedRow(3, 2, talking = false, shareable))
        assertNull(sharedRow(3, 7, talking = false, shareable))
    }

    @Test
    fun aDjRow_isNamedInThisDevicesWords_andHasNoPage() {
        val row = Song(videoId = song, title = "A", artist = "X", thumbnailUrl = null, albumName = "Album")
            .described('c', djSource, djTitle = "התקליטן של Auden")
        assertEquals("התקליטן של Auden", row.playbackSource)
        assertEquals(PlaybackSourceType.QUEUE, row.playbackSourceType)
        assertTrue(row.isDjSource)
        assertEquals("Album", row.albumName)
    }

    @Test
    fun theConnectCard_marksOnlyTheOtherDeviceThatPlays() {
        val ui = ConnectUi(
            visible = true,
            devices = listOf(
                ConnectDeviceUi("me", "Galaxy", "android", isThisDevice = true, isActive = false),
                ConnectDeviceUi("pc", "PC", "pc", isThisDevice = false, isActive = true),
            ),
        ).withDj("Auden DJ")
        assertEquals(listOf(null, "Auden DJ"), ui.devices.map { it.dj })
    }

    @Test
    fun aDeviceWithoutTheEngine_takesTheSettingsButNotTheSwitch() {
        val own = ConnectMix(false, "AUTO", 0)
        val theirs = ConnectMix(true, "BASS", 4)
        assertEquals(ConnectMix(null, "BASS", 4), adoptedMix(theirs, own, engine = false))
        assertEquals(theirs, adoptedMix(theirs, own, engine = true))
        assertTrue("nothing to write twice", adoptedMix(theirs, theirs, engine = true).isEmpty)
    }

    @Test
    fun aRemotesChanges_goTogetherOnceTheyStop_andShowAtOnce() = runTest {
        val r = Rig(this)
        r.join("pc", state)
        r.tellMe(SideMessage.Now(now))
        r.sent.clear()
        assertTrue(r.manager.remoteMix(ConnectMix(crossfade = 3)))
        assertTrue(r.manager.remoteMix(ConnectMix(crossfade = 5)))
        assertTrue(r.manager.remoteMix(ConnectMix(on = true)))
        assertEquals(ConnectMix(true, "AUTO", 5), r.manager.remote.value?.now?.mix)
        assertTrue(r.sent.isEmpty())
        advanceTimeBy(ConnectManager.PUBLISH_DEBOUNCE_MS + 1)
        assertEquals(SideMessage.Mix(ConnectMix(on = true, crossfade = 5)), r.side.single().second)
    }

    @Test
    fun hearingTheMix_sendsNothingBack() = runTest {
        val r = Rig(this)
        r.join("pc", state)
        r.sent.clear()
        r.tellMe(SideMessage.Now(now.copy(mix = mix.copy(on = true))))
        advanceTimeBy(ConnectManager.CLOCK_CHECK_MS * 2)
        assertTrue(r.sent.isEmpty())
    }

    @Test
    fun aPlayingDeviceThatTellsNoMix_isNotSentOne() = runTest {
        val r = Rig(this)
        r.join("pc", state)
        r.tellMe(SideMessage.Now(now.copy(mix = null)))
        assertFalse(r.manager.remoteMix(ConnectMix(on = true)))
    }

    @Test
    fun thePlayingDevice_appliesTheChange_andSaysWhereItStandsEvenWhenNothingMoved() = runTest {
        val r = Rig(this)
        r.local.snap = state
        r.local.here = now.copy(dj = null)
        r.join("me", null)
        r.sent.clear()
        r.tellMe(SideMessage.Mix(ConnectMix(on = true)))
        advanceTimeBy(ConnectManager.PUBLISH_DEBOUNCE_MS + 1)
        assertEquals(listOf(ConnectMix(on = true)), r.local.mixes)
        assertEquals(false, (r.side.single().second as SideMessage.Now).now.mix?.on)
    }

    @Test
    fun aSeekCutsTheTalk_onTheRemotesScreen_andAPauseDoesNot() = runTest {
        val r = Rig(this)
        r.join("pc", state)
        r.tellMe(SideMessage.Now(now))
        r.manager.remoteCommand(Command.of(CommandAction.PAUSE))
        assertEquals(ConnectDj(true, true, "Hola"), r.manager.remote.value?.now?.dj)
        r.manager.remoteCommand(Command.seek(1_000))
        assertEquals(ConnectDj(true, false), r.manager.remote.value?.now?.dj)
    }
}
