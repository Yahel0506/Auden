package dev.auden.connect.link

import com.music.bitchord.data.connect.ConnectClient
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.stats.Backup
import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.data.stats.StoredBucket
import com.music.bitchord.data.stats.TrackEntry
import dev.auden.library.db.FollowedArtistEntity
import dev.auden.library.db.LyricsVariantEntity
import dev.auden.library.db.PlaylistEntity
import dev.auden.library.db.PlaylistEntryEntity
import dev.auden.library.db.PlaylistOriginEntity
import dev.auden.library.db.TrackEntity
import dev.auden.sync.FakeLibrary
import dev.auden.sync.LIKED
import dev.auden.sync.LibraryArtist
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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.OutputStream
import kotlin.random.Random

private const val ME = "phone-interop"
private const val DOOMED_PHONE = "sp_local_pdoomed"
private const val DOOMED_PC = "sp_local_cdoomed"
private const val SHARED = "sp_local_shared"
private const val PHONE_ONLY = "sp_local_phone"
private const val PC_ONLY = "sp_local_pconly"
private const val BULK = "sp_local_bulk"
private const val DEC = "2026-12"

/**
 * The phone's real [LinkHub], [ConnectClient] and [LibrarySync] against Auden Desktop's own code through a Connect
 * server, both running on this machine. Opt-in: it does nothing unless `AUDEN_INTEROP_URL` names a server
 * (`wrangler dev` of `web/connect`). The computer's side is a second program that meets this one through files in
 * `AUDEN_INTEROP_DIR`: a file says a phase was reached, or carries a code, an id or a digest.
 */
@OptIn(ExperimentalSerializationApi::class)
class LinkInteropTest {

    private val url = System.getenv("AUDEN_INTEROP_URL").orEmpty()
    private val dir = File(System.getenv("AUDEN_INTEROP_DIR") ?: "build/interop")

    private fun say(name: String, content: String = "") {
        dir.mkdirs()
        val part = File(dir, ".$name.part")
        part.writeText(content)
        check(part.renameTo(File(dir, name)))
        println("phone: $name")
    }

    private suspend fun hear(name: String, seconds: Int = 40): String {
        val file = File(dir, name)
        repeat(seconds * 10) {
            check(!File(dir, "abort").exists()) { "the computer gave up: ${File(dir, "abort").readText()}" }
            if (file.exists()) return file.readText()
            delay(100)
        }
        error("no '$name' from the computer")
    }

    private suspend fun until(what: String, seconds: Int = 20, ok: () -> Boolean) {
        repeat(seconds * 20) {
            // The engine writes the library while this looks at it: a look that lands on a write is taken again.
            if (runCatching(ok).getOrDefault(false)) return
            delay(50)
        }
        error("phone: never saw: $what\n${describe()}")
    }

    // ---- The phone's library ----------------------------------------------------------------

    private val lib = FakeLibrary()
    private var offset = 0L
    private val engine = LibrarySync(lib, MemoryStore(), ME, { System.currentTimeMillis() + offset })

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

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

        override val changes = this@LinkInteropTest.changes
        override val restored = MutableSharedFlow<Unit>()
    }

    private fun vid(name: String) = name.padEnd(11, '_')

    private fun song(name: String, addedAt: Long = System.currentTimeMillis()) = LibrarySong(
        "v:${vid(name)}",
        SongData(vid(name), null, null, name, "Artist", null, null, null, "https://i.ytimg.com/vi/${vid(name)}/hqdefault.jpg", 225_000L, false),
        addedAt,
    )

    private fun list(id: String, title: String, songs: List<String>, note: String? = null) =
        LibraryList(id, title, 1_700_000_000_000L, null, "PLAYLIST", null, note, songs.map { song(it) })

    private fun row(id: String) = lib.state.lists.firstOrNull { it.id == id }
    private fun titles(id: String) = row(id)?.songs.orEmpty().map { it.data!!.title }
    private fun artists() = lib.state.artists.map { it.id }.toSet()

    private fun put(list: LibraryList) {
        val at = lib.state.lists.indexOfFirst { it.id == list.id }
        val lists = lib.state.lists.toMutableList()
        if (at < 0) lists.add(list) else lists[at] = list
        lib.state = lib.state.copy(lists = lists)
    }

    private fun edit(id: String, change: (LibraryList) -> LibraryList) = put(change(row(id)!!))

    private fun follow(id: String) {
        lib.state = lib.state.copy(artists = lib.state.artists + LibraryArtist(id, "Artist $id", null, null, null, 7L))
    }

    private fun heard(month: String, track: String, ms: Long) {
        val old = lib.own[month]
        val had = old?.tracks?.firstOrNull { it.id == track }
        val total = (had?.ms ?: 0L) + ms
        val plays = (had?.plays ?: 0) + 1
        val day = "$month-05"
        val tracks = old?.tracks.orEmpty().filterNot { it.id == track } + TrackEntry(
            id = track, title = track, artist = "Artist", ms = total, plays = plays,
            last = 1_790_000_000_000L, days = mutableMapOf(day to DayStats(total, plays)),
        )
        val all = tracks.sumOf { it.ms }
        val count = tracks.sumOf { it.plays }
        lib.own[month] = StoredBucket(
            month = month,
            tracks = tracks,
            artists = listOf(NameEntry(name = "Artist", ms = all, plays = count, days = mutableMapOf(day to DayStats(all, count)))),
            hours = List(24) { if (it == 9) all else 0L },
            days = mapOf(5 to all),
        )
    }

    private fun linked(device: String, month: String = DEC): Map<String, Long>? =
        lib.linked[device to month]?.tracks?.associate { it.id to it.ms }

    private fun describe(): String = lib.state.lists.joinToString("\n") {
        val songs = it.songs.map { s -> s.data?.title }
        "${it.id} '${it.title}' note=${it.note} (${songs.size}) ${songs.take(8)}"
    } + "\nartists=${artists()} pins=${lib.state.pins}\nlinked=" +
        lib.linked.map { (k, v) -> "$k ${v.tracks.map { t -> t.id to t.ms }}" }

    // ---- The setup file ---------------------------------------------------------------------

    private var backupBytes = 0

    /** What `Backup.writeTo` writes, from this fake library, with the app's own serializer. */
    private fun backup(out: OutputStream) {
        val random = Random(7)
        val words = List(4000) { List(random.nextInt(3, 10)) { 'a' + random.nextInt(26) }.joinToString("") }
        val own = lib.state.lists.filter { it.id != LIKED }
        val songs = LinkedHashMap<String, SongData>()
        own.forEach { l -> l.songs.forEach { songs.putIfAbsent(it.data!!.videoId!!, it.data!!) } }
        val ids = songs.keys.withIndex().associate { (i, id) -> id to (i + 1L) }
        var entry = 0L
        val liked = row(LIKED)?.songs.orEmpty().map { it.data!! }
        val offline = JsonArray(
            listOf(
                JsonObject(
                    mapOf(
                        "id" to JsonPrimitive("liked"),
                        "title" to JsonPrimitive("Liked songs"),
                        "songs" to JsonArray(
                            liked.map {
                                JsonObject(
                                    mapOf(
                                        "videoId" to JsonPrimitive(it.videoId),
                                        "title" to JsonPrimitive(it.title),
                                        "artist" to JsonPrimitive(it.artist),
                                        "thumbnailUrl" to JsonPrimitive(it.thumbnailUrl),
                                        "durationText" to JsonPrimitive("3:45"),
                                    ),
                                )
                            },
                        ),
                        "addedAt" to JsonObject(emptyMap()),
                    ),
                ),
            ),
        ).toString()
        val pref = Backup.PrefValue.Companion
        val file = Backup.BackupFile(
            versionName = "2.5.0",
            exportedAt = java.time.Instant.now().toString(),
            settings = mapOf(
                "pinned_playlists" to pref.of(lib.state.pins.joinToString(","))!!,
                "lyrics_offset_ms" to pref.of(0)!!,
                "a_phone_float" to pref.of(0.5f)!!,
                "a_phone_set" to pref.of(setOf("a", "b"))!!,
            ),
            listening = lib.own.values.toList(),
            library = Backup.LibraryData(
                tracks = songs.values.map {
                    TrackEntity(
                        id = ids.getValue(it.videoId!!), videoId = it.videoId, title = it.title, artist = it.artist,
                        thumbnailUrl = it.thumbnailUrl, durationMs = it.durationMs, durationText = "3:45",
                    )
                },
                playlists = own.map { PlaylistEntity(id = it.id, title = it.title, createdAt = it.createdAt, kind = it.kind) },
                entries = own.flatMap { l ->
                    l.songs.mapIndexed { position, s ->
                        PlaylistEntryEntity(++entry, l.id, ids.getValue(s.data!!.videoId!!), position, s.addedAt)
                    }
                },
                lyricsVariants = songs.keys.map { key ->
                    LyricsVariantEntity(key, "LRCLIB", "LRC", List(350) { words[random.nextInt(words.size)] }.joinToString(" "))
                },
                playlistOrigins = listOf(PlaylistOriginEntity(SHARED, """["${vid("s1")}"]""", 1_700_000_000_000L, "Origin")),
                followedArtists = lib.state.artists.map {
                    FollowedArtistEntity(it.id, it.name, it.thumb, it.originService, it.originId, it.addedAt)
                },
            ),
            offlinePlaylists = mapOf("playlists_json" to pref.of(offline)!!, "hidden_account_likes" to pref.of(emptySet<String>())!!),
            listenTogether = Backup.ListenTogetherData("interop"),
        )
        // The settings of `Backup.compactJson`, which is what a setup is answered with.
        val counting = object : java.io.FilterOutputStream(out) {
            override fun write(b: Int) {
                backupBytes++
                out.write(b)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                backupBytes += len
                out.write(b, off, len)
            }
        }
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }.encodeToStream(Backup.BackupFile.serializer(), file, counting)
        counting.flush()
    }

    // ---- The scenarios ----------------------------------------------------------------------

    @Test
    fun interoperatesWithAudenDesktop() {
        assumeTrue("set AUDEN_INTEROP_URL to run", url.isNotEmpty())
        runBlocking {
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
            val sockets = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                scenarios(scope, sockets)
                say("phone-finished")
            } catch (e: Throwable) {
                say("abort", "phone: ${e.message}")
                throw e
            } finally {
                scope.cancel()
                sockets.cancel()
            }
        }
    }

    private suspend fun scenarios(scope: CoroutineScope, sockets: CoroutineScope) {
        val store = LinkStore(LinkHubTest.Memory())
        val computers = MutableStateFlow<List<LinkedDevice>>(emptyList())
        val room = MutableStateFlow<String?>(null)
        val hub = LinkHub(
            scope = scope,
            openStore = { store },
            library = library,
            transports = ConnectTransportFactory { id, device, listener ->
                ConnectClient(url, id, device, listener, sockets)
            },
            device = { ConnectDevice(ME, "Pixel", "android") },
            backup = ::backup,
            enableConnect = {},
            devices = computers,
            syncEnabled = MutableStateFlow(true),
            playbackRoom = room,
        )

        put(list(SHARED, "Shared (phone)", listOf("s1", "s2"), note = "phone note"))
        put(list(PHONE_ONLY, "Phone only", listOf("p1", "p2", "p3")))
        put(list(DOOMED_PHONE, "Phone doomed", listOf("pd1")))
        put(list(LIKED, "", listOf("lp1")))
        follow("UCphone")
        lib.state = lib.state.copy(pins = listOf(pageOf(SHARED)))
        heard("2026-11", vid("h1"), 100_000)
        heard("2026-11", vid("h1"), 20_000)
        heard(DEC, vid("h2"), 50_000)
        hub.setActive(true)

        // 1. Pairing.
        say("phone-ready")
        val code = hear("code-a", 30)
        val parsed = LinkCode.parse("auden://link/$code")
        assertEquals(code, parsed)
        val linkedA = hub.link(parsed!!)
        val a = hear("id-a")
        assertEquals(LinkResult.Linked(hear("name-a")), linkedA)
        assertEquals(listOf(a), store.links.map { it.id })
        until("computer A online") { computers.value.singleOrNull()?.online == true }
        val firstRoom = room.value!!
        say("room-1", firstRoom)

        // 2. First sync: both libraries add up, the phone's words win.
        val h2 = vid("h2")
        val h3 = vid("h3")
        until("the computer's library") {
            row(PC_ONLY) != null && titles(SHARED).contains("s3") && row(DOOMED_PC) != null &&
                artists().size == 2 && titles(LIKED).size == 2 && linked(a) != null
        }
        assertEquals("Shared (phone)", row(SHARED)!!.title)
        assertEquals("phone note", row(SHARED)!!.note)
        assertEquals(listOf("s1", "s2", "s3"), titles(SHARED))
        assertEquals(listOf("p1", "p2", "p3"), titles(PHONE_ONLY))
        assertEquals(listOf("c1", "c2", "c3x"), titles(PC_ONLY))
        assertEquals(setOf("lp1", "lc1"), titles(LIKED).toSet())
        assertEquals(setOf("UCphone", "UCpc"), artists())
        assertEquals(mapOf(h2 to 30_000L, h3 to 20_000L), linked(a))
        assertEquals(50_000L, lib.own[DEC]!!.tracks.single().ms)
        assertNull(linked(a, "2026-11"))
        converge("s2", "a")

        // 3a. Edits on the phone reach the computer.
        edit(PHONE_ONLY) { it.copy(title = "Phone renamed", songs = listOf(song("p4"), it.songs[2], it.songs[0])) }
        lib.state = lib.state.copy(lists = lib.state.lists.filterNot { it.id == DOOMED_PHONE })
        put(list(LIKED, "", listOf("lp2") + titles(LIKED)))
        follow("UCnew")
        edit(PC_ONLY) { it.copy(note = "written on the phone") }
        changes.emit(Unit)
        say("phone-edited")
        hear("a-saw-phone-edits")

        // 3b. Edits on the computer reach the phone.
        hear("a-edited")
        until("the computer's edits") {
            row(PC_ONLY)?.title == "PC renamed" && titles(PC_ONLY) == listOf("c3x", "c2", "c4") && row(DOOMED_PC) == null &&
                "lc2" in titles(LIKED) && "UCfrompc" in artists() && "UCpc" !in artists() &&
                row(PHONE_ONLY)?.note == "written on the computer"
        }
        assertNull(row(DOOMED_PHONE))
        assertEquals("lc2", titles(LIKED).first())
        assertEquals("Phone renamed", row(PHONE_ONLY)!!.title)
        converge("s3", "a")

        // 4. A newer month replaces the old one; nothing is counted twice.
        heard(DEC, h2, 40_000)
        say("phone-heard")
        hear("a-heard")
        hub.setSyncEnabled(false)
        delay(1_500)
        hub.setSyncEnabled(true)
        until("the computer's newer month") { linked(a)?.get(h3) == 45_000L }
        assertEquals(mapOf(h2 to 30_000L, h3 to 45_000L), linked(a))
        assertEquals(90_000L, lib.own[DEC]!!.tracks.single().ms)
        converge("s4", "a")
        // Once more, with nothing new.
        hub.setSyncEnabled(false)
        delay(1_500)
        hub.setSyncEnabled(true)
        converge("s4again", "a")
        assertEquals(mapOf(h2 to 30_000L, h3 to 45_000L), linked(a))
        assertEquals(90_000L, lib.own[DEC]!!.tracks.single().ms)
        say("s4-done")

        // 6. Sync off, then on: the phone's switch first.
        hub.setSyncEnabled(false)
        delay(2_000)
        edit(SHARED) { it.copy(title = "Renamed while off") }
        changes.emit(Unit)
        say("off-phone-edited")
        hear("a-off-edited")
        delay(6_000)
        assertTrue("nothing arrives while off", "off1" !in titles(PC_ONLY))
        assertTrue("c4" in titles(PC_ONLY))
        say("phone-checked-off")
        hear("a-checked-off")
        hub.setSyncEnabled(true)
        until("what was changed while off") { "off1" in titles(PC_ONLY) && "c4" !in titles(PC_ONLY) }
        assertEquals("Renamed while off", row(SHARED)!!.title)
        converge("s6", "a")

        // ... then the computer's.
        hear("a-off2")
        delay(1_000)
        edit(SHARED) { it.copy(title = "Renamed while the computer was off") }
        changes.emit(Unit)
        say("off2-phone-edited")
        hear("a-checked-off2")
        assertTrue("off2" !in titles(PC_ONLY))
        say("phone-checked-off2")
        until("the computer's edit after it turned sync on") { "off2" in titles(PC_ONLY) }
        converge("s6b", "a")

        // 7 and 5. A second computer, set up from the phone.
        val names = List(1_500) { "b$it" }
        put(list(BULK, "Bulk", names))
        for (m in 5..10) repeat(300) { heard("2026-%02d".format(m), vid("m$m-$it"), 60_000L + it) }
        changes.emit(Unit)
        say("phone-bulk")
        hear("a-has-bulk")
        converge("bulk", "a")

        val ownBefore = HashMap(lib.own)
        val listsBefore = lib.state.lists.associate { it.id to (it.title to titles(it.id)) }
        val artistsBefore = artists()
        say("liked-order", titles(LIKED).joinToString(","))
        say("go-b")
        val codeB = hear("code-b", 30)
        val linkedB = hub.link(LinkCode.parse(codeB)!!)
        val b = hear("id-b")
        assertEquals(LinkResult.Linked(hear("name-b")), linkedB)
        assertEquals(setOf(a, b), store.links.map { it.id }.toSet())
        assertEquals(firstRoom, room.value)
        hear("b-set-up", 90)
        println("phone: backup was $backupBytes bytes of JSON")
        assertTrue("a backup of several MB, was $backupBytes", backupBytes > 3_000_000)
        converge("s5", "b")
        converge("s5a", "a")
        assertEquals(listsBefore, lib.state.lists.associate { it.id to (it.title to titles(it.id)) })
        assertEquals(artistsBefore, artists())
        assertEquals(ownBefore, HashMap(lib.own))
        assertTrue("B published nothing heard: ${lib.linked.keys}", lib.linked.keys.none { it.first == b })
        assertEquals(mapOf(h2 to 30_000L, h3 to 45_000L), linked(a))
        say("s5-phone-ok")

        // 7. A change on one computer reaches the other through the phone.
        hear("b-edited")
        until("B's edits") { row(SHARED)?.title == "Renamed on B" && "fromB" in titles(SHARED) && row(PHONE_ONLY) == null }
        hear("a-saw-b")
        hear("a-edited-for-b")
        until("A's edit") { "fromA" in titles(SHARED) }
        hear("b-saw-a")
        converge("s7a", "a")
        converge("s7b", "b")

        // 8a. Unlinked from the phone.
        val keptLists = lib.state.lists.associate { it.id to titles(it.id) }
        val roomBefore = room.value!!
        hub.remove(b)
        hear("b-unlinked")
        assertEquals(listOf(a), computers.value.map { it.id })
        assertNotEquals(roomBefore, room.value)
        assertEquals(keptLists, lib.state.lists.associate { it.id to titles(it.id) })
        say("room-2", room.value!!)
        hear("a-has-room-2")
        edit(SHARED) { it.copy(title = "After B left") }
        changes.emit(Unit)
        say("after-b-edited")
        hear("a-saw-after-b")
        hear("b-checked-gone")

        // 8b. Unlinked from the computer.
        val again = lib.state.lists.associate { it.id to titles(it.id) }
        val roomTwo = store.network?.room?.id
        say("unlink-a-now")
        until("no computer left") { store.links.isEmpty() }
        assertNull(room.value)
        assertTrue(computers.value.isEmpty())
        assertNotEquals(roomTwo, store.network?.room?.id)
        delay(2_000)
        assertEquals(again, lib.state.lists.associate { it.id to titles(it.id) })
        assertEquals(artistsBefore, artists())
        assertEquals(ownBefore, HashMap(lib.own))
        say("phone-kept-everything")
        hear("a-finished")
        hub.setActive(false)
    }

    /** Both have seen what they expected: their digests must then come to be the same. */
    private suspend fun converge(tag: String, side: String) {
        say("ok-$tag-phone")
        hear("ok-$tag-$side")
        var mine = ""
        var theirs = ""
        repeat(100) {
            mine = engine.digest().let { d -> SyncCollection.entries.joinToString("\n") { "${it.wire} ${d[it]}" } }
            val file = File(dir, "digest-$tag-$side")
            theirs = if (file.exists()) file.readText() else ""
            if (mine == theirs) {
                say("same-$tag-phone", mine)
                hear("same-$tag-$side")
                return
            }
            say("digest-$tag-phone", mine)
            delay(200)
        }
        error("digests differ at $tag:\nphone:\n$mine\ncomputer $side:\n$theirs\n${describe()}")
    }
}
