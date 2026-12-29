package com.music.bitchord

import com.music.bitchord.data.connect.ClientMessage
import com.music.bitchord.data.connect.Command
import com.music.bitchord.data.connect.CommandAction
import com.music.bitchord.data.connect.ConnectAuto
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectLocal
import com.music.bitchord.data.connect.ConnectManager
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
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.playback.AutoplayMood
import com.music.bitchord.playback.MoodChip
import com.music.bitchord.playback.connectSource
import com.music.bitchord.playback.described
import com.music.bitchord.playback.playbackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The side messages of the playback room: the exact clock, the source, AutoPlay and the rows' sections. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectNowTest {

    private class FakeTransport(val listener: ConnectTransportListener) : ConnectTransport {
        val sent = mutableListOf<ClientMessage>()
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(message: ClientMessage): Boolean = sent.add(message)
    }

    private class FakeLocal : ConnectLocal {
        var snap: PlaybackState? = null
        var here: ConnectNow? = null
        val commands = mutableListOf<Pair<Command, ConnectSource?>>()
        val switches = mutableListOf<Boolean>()
        val chips = mutableListOf<String?>()
        var inheritedAtTakeover: ConnectNow? = null
        lateinit var manager: ConnectManager
        override val tellsNow = true
        override fun snapshot() = snap
        override fun isPartyQueue() = false
        override fun volume() = 0.7
        override fun takeover(state: PlaybackState, play: Boolean, done: () -> Unit) {
            inheritedAtTakeover = manager.inherited
            done()
        }
        override fun pause() = Unit
        override fun applyCommand(command: Command) { commands += command to null }
        override fun applyLoad(command: Command, source: ConnectSource) { commands += command to source }
        override fun now(serverNowMs: Long) = here?.copy(atServerMs = serverNowMs)
        override fun applyAutoSwitch(on: Boolean) { switches += on }
        override fun applyAutoChip(chip: String?) { chips += chip }
    }

    private class Rig(scope: TestScope) {
        val local = FakeLocal()
        lateinit var transport: FakeTransport
        var clock = 10_000L
        val manager = ConnectManager(
            scope = CoroutineScope(scope.backgroundScope.coroutineContext + UnconfinedTestDispatcher(scope.testScheduler)),
            factory = ConnectTransportFactory { _, _, listener -> FakeTransport(listener).also { transport = it } },
            nowMs = { clock },
        ).also { local.manager = it }
        val sent get() = transport.sent
        val side get() = sent.filterIsInstance<ClientMessage.Data>().map { it.to to SideCodec.parse(it.data) }

        fun join(active: String?, state: PlaybackState?, others: List<String> = listOf("pc")) {
            manager.start("a".repeat(32), ConnectDevice("me", "Galaxy", "android"), local)
            transport.listener.onStatus(ConnectStatus.ONLINE)
            hear(ServerMessage.Welcome(clock, devices(others), active, state, clock))
        }

        fun devices(others: List<String>) = (listOf("me") + others).map { DeviceEntry(it, it, "pc", true) }
        fun hear(m: ServerMessage) = transport.listener.onMessage(m)
        fun tellMe(m: SideMessage, from: String = "pc") = hear(ServerMessage.Data(clock, from, SideCodec.encode(m)))
    }

    private fun id(s: String) = s.padEnd(11, '_')
    private fun track(s: String) = ConnectTrack(id(s), s, "X", durationSec = 200)
    private fun state(vararg ids: String, index: Int = 0, at: Long = 0, playing: Boolean = true) =
        PlaybackState(ids.map(::track), index, at, playing, 0.5, false, ConnectRepeat.OFF)
    private val rock = ConnectSource("Rock", ConnectSource.Types.PLAYLIST, "VLPL1")
    private fun now(song: String, at: Long, clock: Long, moving: Boolean = true, tiers: String = "ca") =
        ConnectNow(id(song), at, clock, moving, 215_000, rock, ConnectAuto(true, listOf("known", "genre:rock"), "known"), tiers)

    // ---- The messages ---------------------------------------------------------------------------------------

    @Test
    fun everyMessage_comesBackAsItWas() {
        val all = listOf(
            SideMessage.Now(now("a", 61_250, 1_798_491_961_000)),
            SideMessage.Now(ConnectNow(id("a"), 0, 5, false)),
            SideMessage.AutoSwitch(false),
            SideMessage.AutoChip("genre:rock"),
            SideMessage.AutoChip(null),
            SideMessage.LoadSource(id("a"), rock),
            SideMessage.AskNow,
        )
        for (m in all) assertEquals(m, SideCodec.parse(SideCodec.encode(m)))
    }

    @Test
    fun aComputersOwnJson_isRead_andWhatIsWrongInItIsLeftOut() {
        val m = SideCodec.parse(
            """{"k":"now","v":9,"song":"dQw4w9WgXcQ","pos":61250.4,"at":1000,"moving":true,"len":"x","new":[1],
               "source":{"title":" Rock ","type":"playlist","id":7},"auto":{"on":true,"chips":["known",3,"known"]},"tiers":"cu"}""",
        ) as SideMessage.Now
        assertEquals(61_250L, m.now.positionMs)
        assertNull(m.now.lengthMs)
        assertEquals(ConnectSource("Rock", "playlist", null), m.now.source)
        assertEquals(ConnectAuto(true, listOf("known"), null, false), m.now.auto)
        for (bad in listOf("", "hello", "[]", "{}", """{"k":"later"}""", """{"k":"now","song":"a"}""", """{"k":"auto"}""")) {
            assertNull(bad, SideCodec.parse(bad))
        }
    }

    // ---- This phone mirrors the computer --------------------------------------------------------------------

    @Test
    fun theBar_followsTheClockOfWhoPlays_andWaitsWhileItLoads() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        // The song is loading there: the state already says "playing", the bar must not run.
        r.tellMe(SideMessage.Now(now("a", 0, r.clock, moving = false)))
        r.clock += 2_000
        assertEquals(0L, r.manager.remotePlayheadMs())
        assertTrue(r.manager.remote.value!!.state.isPlaying)
        r.tellMe(SideMessage.Now(now("a", 0, r.clock)))
        r.clock += 3_000
        assertEquals(3_000L, r.manager.remotePlayheadMs())
        // Its own measure of the song, not the card's 200 s.
        assertEquals(215_000L, r.manager.remote.value!!.durationMs)
    }

    @Test
    fun withoutANow_orWithTheOneOfAnotherSong_theStateIsTheClock() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        r.clock += 1_000
        assertEquals(1_000L, r.manager.remotePlayheadMs())
        r.tellMe(SideMessage.Now(now("a", 90_000, r.clock)))
        r.hear(ServerMessage.State(r.clock, "pc", state("a", "b", index = 1)))
        r.clock += 500
        assertEquals(500L, r.manager.remotePlayheadMs())
        assertEquals(200_000L, r.manager.remote.value!!.durationMs)
    }

    @Test
    fun whoeverIsAlreadyPlaying_isAskedOnce() = runTest {
        val r = Rig(this)
        r.join("pc", state("a"))
        r.hear(ServerMessage.State(r.clock, "pc", state("a", at = 5)))
        assertEquals(listOf("pc" to SideMessage.AskNow), r.side)
    }

    @Test
    fun theNowSentBeforeAClaim_isKeptForIt() = runTest {
        val r = Rig(this)
        r.join(null, null)
        r.tellMe(SideMessage.Now(now("a", 0, r.clock)))
        assertNull(r.manager.remote.value)
        r.hear(ServerMessage.Devices(r.clock, r.devices(listOf("pc")), "pc"))
        r.hear(ServerMessage.State(r.clock, "pc", state("a", "b")))
        assertEquals(rock, r.manager.remote.value?.now?.source)
        assertTrue(r.side.isEmpty())
    }

    @Test
    fun aControlFromHere_movesTheClockAtOnce() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        r.tellMe(SideMessage.Now(now("a", 10_000, r.clock)))
        r.clock += 1_000
        r.manager.remoteCommand(Command.of(CommandAction.PAUSE))
        r.clock += 9_000
        assertEquals(11_000L, r.manager.remotePlayheadMs())
        r.manager.remoteCommand(Command.seek(50_000))
        assertEquals(50_000L, r.manager.remotePlayheadMs())
        r.manager.remoteCommand(Command.of(CommandAction.NEXT))
        assertEquals(0L, r.manager.remotePlayheadMs())
        assertEquals(id("b"), r.manager.remote.value?.now?.song)
        assertNull(r.manager.remote.value?.now?.lengthMs)
    }

    @Test
    fun queueEditsFromHere_keepEachRowInItsSection() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b", "c"))
        r.tellMe(SideMessage.Now(now("a", 0, r.clock, tiers = "cca")))
        fun tiers() = r.manager.remote.value?.now?.tiers
        r.manager.remoteCommand(Command.playNext(listOf(track("x"), track("y"))))
        assertEquals("cuuca", tiers())
        r.manager.remoteCommand(Command.move(1, 3))
        assertEquals("cucua", tiers())
        r.manager.remoteCommand(Command.remove(4))
        assertEquals("cucu", tiers())
        r.manager.remoteCommand(Command.clearUpcoming())
        assertEquals("c", tiers())
    }

    @Test
    fun autoplayAndItsChips_areTheOtherDevicesToChange() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        assertFalse("it has said nothing of its AutoPlay", r.manager.remoteAutoSwitch(false))
        r.tellMe(SideMessage.Now(now("a", 0, r.clock)))
        r.sent.clear()
        assertTrue(r.manager.remoteAutoChip("genre:rock"))
        assertEquals(ConnectAuto(true, listOf("known", "genre:rock"), "genre:rock", loading = true), r.manager.remote.value?.now?.auto)
        assertTrue(r.manager.remoteAutoSwitch(false))
        assertEquals(false, r.manager.remote.value?.now?.auto?.on)
        assertEquals(listOf("pc" to SideMessage.AutoChip("genre:rock"), "pc" to SideMessage.AutoSwitch(false)), r.side)
    }

    @Test
    fun aPlaylistSentThere_saysWhichOneItIs() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        r.tellMe(SideMessage.Now(now("a", 0, r.clock)))
        r.sent.clear()
        r.manager.remoteCommand(Command.load(listOf(track("x"), track("y")), 1), rock.copy(title = "Pop"))
        assertEquals(SideMessage.LoadSource(id("y"), rock.copy(title = "Pop")), r.side.single().second)
        assertTrue(r.sent.last() is ClientMessage.Remote)
        assertEquals("Pop", r.manager.remote.value?.now?.source?.title)
        assertEquals("cc", r.manager.remote.value?.now?.tiers)
    }

    @Test
    fun takingTheMusicHere_bringsItsSourceAndSections() = runTest {
        val r = Rig(this)
        r.join("pc", state("a", "b"))
        r.tellMe(SideMessage.Now(now("a", 0, r.clock)))
        r.hear(ServerMessage.Takeover(r.clock, state("a", "b", at = 4_000), true))
        assertEquals(rock, r.local.inheritedAtTakeover?.source)
        assertEquals("ca", r.local.inheritedAtTakeover?.tiers)
        assertNull(r.manager.inherited)
    }

    // ---- This phone plays -----------------------------------------------------------------------------------

    private fun TestScope.playingHere(): Rig {
        val r = Rig(this)
        r.local.snap = state("a", "b")
        r.local.here = now("a", 0, 0)
        r.join("me", null)
        return r
    }

    @Test
    fun theNow_goesBeforeTheState_andOnlyWhenItIsNews() = runTest {
        val r = playingHere()
        assertTrue(r.sent[0] is ClientMessage.Data)
        assertTrue(r.sent[1] is ClientMessage.State)
        r.sent.clear()
        // Two seconds on, exactly where the others count it: nothing to say.
        r.clock += 2_000
        r.local.here = now("a", 2_000, 0)
        r.manager.onLocalNowChanged()
        advanceTimeBy(ConnectManager.PUBLISH_DEBOUNCE_MS + 1)
        assertTrue(r.sent.isEmpty())
        // AutoPlay off is news, without any state.
        r.local.here = now("a", 2_000, 0).copy(auto = ConnectAuto(false))
        r.manager.onLocalNowChanged()
        advanceTimeBy(ConnectManager.PUBLISH_DEBOUNCE_MS + 1)
        assertEquals(false, ((r.side.single().second as SideMessage.Now).now.auto)?.on)
        assertTrue(r.sent.none { it is ClientMessage.State })
    }

    @Test
    fun aStallTheEventsMissed_isCorrectedByTheClockCheck() = runTest {
        val r = playingHere()
        r.sent.clear()
        r.clock += 5_000
        r.local.here = now("a", 4_800, 0)
        advanceTimeBy(ConnectManager.CLOCK_CHECK_MS + 1)
        assertTrue("within what nobody sees", r.sent.isEmpty())
        r.clock += 5_000
        r.local.here = now("a", 8_000, 0)
        advanceTimeBy(ConnectManager.CLOCK_CHECK_MS)
        assertEquals(8_000L, (r.side.single().second as SideMessage.Now).now.positionMs)
    }

    @Test
    fun someoneWhoComes_orAsks_isToldAlone() = runTest {
        val r = playingHere()
        r.sent.clear()
        r.hear(ServerMessage.Devices(r.clock, r.devices(listOf("pc", "tv")), "me"))
        assertEquals(listOf("tv"), r.side.map { it.first })
        r.sent.clear()
        r.tellMe(SideMessage.AskNow)
        assertEquals(listOf("pc"), r.side.map { it.first })
    }

    @Test
    fun remotes_turnAutoplayAndSendTheirSourcesHere() = runTest {
        val r = playingHere()
        r.tellMe(SideMessage.AutoSwitch(false))
        r.tellMe(SideMessage.AutoChip(null))
        assertEquals(listOf(false), r.local.switches)
        assertEquals(listOf<String?>(null), r.local.chips)
        val load = Command.load(listOf(track("x")), 0)
        r.tellMe(SideMessage.LoadSource(id("x"), rock))
        r.hear(ServerMessage.Remote(r.clock, "pc", load))
        r.hear(ServerMessage.Remote(r.clock, "pc", load))
        assertEquals("only the load it was sent with", listOf(load to rock, load to null), r.local.commands)
    }

    @Test
    fun aDeviceThatIsNotPlaying_isNotObeyed() = runTest {
        val r = Rig(this)
        r.join("pc", state("a"))
        r.tellMe(SideMessage.AutoSwitch(false), from = "tv")
        r.tellMe(SideMessage.Now(now("a", 99_000, r.clock)), from = "tv")
        assertTrue(r.local.switches.isEmpty())
        assertNull(r.manager.remote.value?.now)
    }

    // ---- What it means on the phone -------------------------------------------------------------------------

    @Test
    fun aRow_takesItsSectionAndSource_andALocalListOfTheComputerOpensTheQueue() {
        val song = Song(videoId = id("a"), title = "A", artist = "X", thumbnailUrl = null)
        val row = song.described('a', rock)
        assertEquals(QueueTier.AUTOPLAY, row.queueTier)
        assertEquals("Rock", row.playbackSource)
        assertEquals(PlaybackSourceType.BROWSE, row.playbackSourceType)
        assertEquals(rock, row.connectSource())
        assertEquals(PlaybackSourceType.QUEUE, ConnectSource("Mine", ConnectSource.Types.LIBRARY, "pl-1").playbackType())
        assertEquals(PlaybackSourceType.QUEUE, ConnectSource("Mine", "something new").playbackType())
        assertEquals(ConnectSource.Types.ALBUM, connectSource("B", PlaybackSourceType.BROWSE, "MPREb_1")?.type)
        assertNull(connectSource(" ", PlaybackSourceType.HOME, null))
    }

    @Test
    fun aListOfThisLibrary_isTheSameOneOnEveryDevice() {
        val mine = LocalPlaylist("sp_local_ab12", "Corridos", emptyList(), sourceId = "spotify:playlist:37i9")
        val lists = listOf(LocalPlaylist("sp_local_zz", "Otra", emptyList()), mine)
        val song = Song(videoId = id("a"), title = "A", artist = "X", thumbnailUrl = null)

        // Told as the computer names it.
        val told = connectSource("Corridos", PlaybackSourceType.BROWSE, mine.browseId, lists)
        assertEquals(ConnectSource("Corridos", ConnectSource.Types.LIBRARY, "local:playlist:ab12", "spotify:playlist:37i9"), told)
        assertEquals("local:playlist:liked", connectSource("Me gusta", PlaybackSourceType.BROWSE, "local:offline:liked", lists)?.id)
        assertNull("only this phone has it", connectSource("Descargas", PlaybackSourceType.BROWSE, "local:offline:all", lists)?.id)

        fun heard(source: ConnectSource) = song.described(null, source, lists)
        val fromPc = heard(ConnectSource("Corridos (PC)", ConnectSource.Types.LIBRARY, "local:playlist:ab12"))
        assertEquals(mine.browseId, fromPc.playbackSourceId)
        assertEquals("Corridos", fromPc.playbackSource)
        assertEquals(PlaybackSourceType.BROWSE, fromPc.playbackSourceType)
        assertEquals("from another phone", mine.browseId, heard(ConnectSource("Corridos", "library", mine.browseId)).playbackSourceId)
        assertEquals("the page it was copied from", mine.browseId, heard(ConnectSource("Corridos", "playlist", "spotify:37i9")).playbackSourceId)
        assertEquals("a copy of its own there", mine.browseId, heard(ConnectSource("Corridos", "library", "local:playlist:other", "spotify:playlist:37i9")).playbackSourceId)
        val liked = heard(ConnectSource("Liked", "library", "local:playlist:liked"))
        assertEquals("local:offline:liked", liked.playbackSourceId)
        assertEquals("Liked", liked.playbackSource)
        val unknown = heard(ConnectSource("Nueva", "library", "local:playlist:new"))
        assertEquals(PlaybackSourceType.QUEUE, unknown.playbackSourceType)
        assertNull(unknown.playbackSourceId)
    }

    @Test
    fun theChipsShown_areTheOtherDevices_untilTheMirrorEnds() {
        val mine = listOf(MoodChip("known", "Known"), MoodChip("genre:jazz", "Jazz"))
        val asked = mutableListOf<String?>()
        try {
            AutoplayMood.setChips(mine)
            AutoplayMood.mirror(listOf(MoodChip("genre:rock", "Rock")), "genre:rock", loading = false)
            AutoplayMood.elsewhere = { asked += it; true }
            AutoplayMood.toggle("genre:rock")
            assertEquals(listOf<String?>(null), asked)
            assertEquals("until that device says so", "genre:rock", AutoplayMood.selected.value)
            AutoplayMood.setChips(mine.take(1))
            assertEquals(listOf("genre:rock"), AutoplayMood.chips.value.map { it.id })
            AutoplayMood.endMirror()
            assertEquals(mine.take(1), AutoplayMood.chips.value)
            assertNull(AutoplayMood.selected.value)
        } finally {
            AutoplayMood.elsewhere = null
            AutoplayMood.setChips(emptyList())
            AutoplayMood.setLoading(false)
        }
    }
}
