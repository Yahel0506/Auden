package dev.auden.sync

import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.data.stats.StoredBucket
import com.music.bitchord.data.stats.TrackEntry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class Clock(var now: Long = 1_000_000L)

internal class MemoryStore : ShadowStore {
    val rows = LinkedHashMap<String, Shadow>()
    override fun load() = rows.values.toList()
    override fun save(rows: Collection<Shadow>) = rows.forEach { this.rows[it.k] = it }
    override fun replaceAll(rows: Collection<Shadow>) {
        this.rows.clear()
        save(rows)
    }
}

internal class FakeLibrary : SyncLibrary {
    var state = LibrarySnapshot(emptyList(), emptyList(), emptyList(), null)
    val own = LinkedHashMap<String, StoredBucket>()
    val linked = HashMap<Pair<String, String>, StoredBucket>()

    /** The listener doing something between the engine's look and its changes. */
    var meanwhile: (() -> Unit)? = null
    var fail = false

    override suspend fun read(plays: Boolean) = state.copy(
        plays = if (plays) own.values.filterNot(::isSilent).associate { it.month to portableShare(it) } else null,
    )

    override suspend fun apply(changes: LibraryChanges) {
        check(!fail) { "disk full" }
        meanwhile?.invoke()
        meanwhile = null
        state = applyChanges(state, changes, 6)
        changes.linked.forEach { linked[it.device to it.month] = it.bucket }
    }
}

/** A song id of YouTube's shape. */
private fun vid(name: String) = name.padEnd(11, '_')

private fun song(name: String, addedAt: Long = 0L) = LibrarySong(
    "v:${vid(name)}",
    SongData(vid(name), null, null, name, "X", null, null, null, null, null, false),
    addedAt,
)

private fun file(name: String) = LibrarySong(null, null, 0L, name)

private class Device(val id: String, private val clock: Clock, firstAt: Long) {
    val lib = FakeLibrary()
    val store = MemoryStore()
    val sync = LibrarySync(lib, store, id, { clock.now }, firstAt)

    fun look(incoming: SyncRecords = emptyMap(), plays: Boolean = true) = runBlocking { sync.exchange(incoming, plays) }
    fun digest() = runBlocking { sync.digest() }

    fun row(id: String) = lib.state.lists.firstOrNull { it.id == id }

    fun list(id: String, title: String, cover: String? = null) {
        val old = row(id)
        put(old?.copy(title = title, coverUrl = cover ?: old.coverUrl) ?: LibraryList(id, title, 1L, null, "PLAYLIST", cover, null, emptyList()))
    }

    private fun put(list: LibraryList) {
        val rest = lib.state.lists.filterNot { it.id == list.id }
        lib.state = lib.state.copy(lists = rest + list)
    }

    fun add(list: String, name: String) = put(row(list)!!.let { it.copy(songs = it.songs + song(name, clock.now)) })
    fun addFile(list: String, name: String) = put(row(list)!!.let { it.copy(songs = it.songs + file(name)) })
    fun drop(list: String, name: String) = put(row(list)!!.let { l -> l.copy(songs = l.songs.filterNot { it.data?.title == name }) })
    fun delete(list: String) {
        lib.state = lib.state.copy(lists = lib.state.lists.filterNot { it.id == list })
    }

    fun songs(list: String): List<String> = row(list)?.songs?.map { it.data?.title ?: it.ref as String }.orEmpty()
    fun artists() = lib.state.artists.map { it.id }
    fun follow(vararg ids: String) {
        lib.state = lib.state.copy(artists = ids.map { LibraryArtist(it, it, null, null, null, 5L) })
    }

    fun hear(month: String, id: String, ms: Long) {
        val old = lib.own[month]
        val had = old?.tracks?.firstOrNull { it.id == id }
        val tracks = old?.tracks.orEmpty().filterNot { it.id == id } +
            TrackEntry(id = id, title = id, artist = "X", ms = (had?.ms ?: 0L) + ms, plays = (had?.plays ?: 0) + 1)
        lib.own[month] = StoredBucket(
            month = month,
            tracks = tracks,
            artists = listOf(NameEntry(name = "X", ms = tracks.sumOf { it.ms }, days = mutableMapOf("$month-05" to DayStats(1, 1)))),
            days = mapOf(5 to tracks.sumOf { it.ms }),
        )
    }

    /** What this device holds of [month] from [other], by track. */
    fun heardFrom(other: String, month: String) = lib.linked[other to month]?.tracks?.associate { it.id to it.ms }
}

/** What two devices do when they meet. */
private fun meet(a: Device, b: Device): Pair<Map<SyncCollection, String>, Map<SyncCollection, String>> = runBlocking {
    a.look()
    b.look()
    for (c in SyncCollection.entries) {
        val ia = a.sync.indexOf(c)
        val ib = b.sync.indexOf(c)
        val ra = a.sync.newerThan(c, ib)
        val rb = b.sync.newerThan(c, ia)
        b.look(mapOf(c to ra))
        a.look(mapOf(c to rb))
    }
    a.digest() to b.digest()
}

class LibrarySyncTest {
    private val clock = Clock()
    private val pc = Device("pc", clock, 1L)
    private val phone = Device("phone", clock, 2L)

    private fun same(list: String): List<String> {
        assertEquals(pc.songs(list), phone.songs(list))
        return pc.songs(list)
    }

    private fun assertMet(a: Device, b: Device) {
        val (x, y) = meet(a, b)
        assertEquals(x, y)
    }

    private fun rec(id: String, t: Long, value: JsonElement?, d: String = "pc") = SyncRecord(id, t, d, value)

    private fun listRecord(id: String, t: Long, title: String, order: List<String>, pinned: Boolean = false) =
        rec(id, t, listValue(ListDetails(title, 1L, null, "PLAYLIST", null, null), pinned, order))

    private fun itemRecord(list: String, key: String, t: Long, name: String) = rec(
        "$list\n$key",
        t,
        itemValue(
            SongData(key.takeIf { it.startsWith("v:") }?.drop(2), key.takeIf { it.startsWith("s:") }?.drop(2), null, name, "X", null, null, null, null, 225_000L, false),
            5L,
        ),
    )

    @Test
    fun theFirstTimeBothLibrariesAddUpAndNothingIsTakenForRemoved() {
        pc.list("p1", "Mine"); pc.add("p1", "aaa")
        phone.list("p2", "Theirs"); phone.add("p2", "bbb")
        pc.list(LIKED, "Liked"); pc.add(LIKED, "l1")
        phone.list(LIKED, "Liked"); phone.add(LIKED, "l2")
        assertMet(pc, phone)
        assertEquals(listOf("aaa"), same("p1"))
        assertEquals(listOf("bbb"), same("p2"))
        assertEquals(setOf("l1", "l2"), pc.songs(LIKED).toSet())
        assertEquals(setOf("l1", "l2"), phone.songs(LIKED).toSet())
    }

    @Test
    fun whatThePhoneHasWinsTheFirstTime() {
        pc.list("p1", "From PC")
        phone.list("p1", "From phone")
        assertMet(pc, phone)
        assertEquals("From phone", pc.row("p1")?.title)
        assertEquals("From phone", phone.row("p1")?.title)
    }

    @Test
    fun anUntouchedLikedDoesNotWinOverAComputers() {
        pc.list(LIKED, "Liked"); pc.add(LIKED, "a"); pc.add(LIKED, "b")
        phone.list(LIKED, "Liked")
        assertMet(pc, phone)
        assertEquals(2, phone.songs(LIKED).size)
        assertEquals(2, pc.songs(LIKED).size)
    }

    @Test
    fun aRenameASongAddedASongRemovedAndAListRemovedAreCarried() {
        pc.list("p1", "Mine")
        listOf("a", "b", "c").forEach { pc.add("p1", it) }
        meet(pc, phone)
        clock.now += 1000
        phone.drop("p1", "b"); phone.add("p1", "d"); phone.list("p1", "Renamed")
        val told = phone.look().changed
        assertEquals(2, told[SyncCollection.ITEM]?.size)
        assertTrue(pc.look(told).changed.isEmpty())
        assertEquals(listOf("a", "c", "d"), same("p1"))
        assertEquals("Renamed", pc.row("p1")?.title)
        assertEquals(pc.digest(), phone.digest())
        clock.now += 1000
        pc.delete("p1")
        assertTrue(phone.look(pc.look().changed).changed.isEmpty())
        assertNull(phone.row("p1"))
        assertMet(pc, phone)
        assertNull(pc.row("p1"))
        assertNull(phone.row("p1"))
    }

    @Test
    fun whatBothChangedWhileApartIsSettled() {
        pc.list("p1", "One"); pc.add("p1", "a")
        meet(pc, phone)
        clock.now += 1000
        pc.list("p1", "From PC"); pc.add("p1", "b"); pc.look()
        clock.now += 1000
        phone.list("p1", "From phone"); phone.add("p1", "c"); phone.look()
        assertMet(pc, phone)
        assertEquals("From phone", pc.row("p1")?.title)
        assertEquals(listOf("a", "b", "c"), pc.songs("p1").sorted())
        assertEquals(listOf("a", "b", "c"), phone.songs("p1").sorted())
    }

    @Test
    fun aFileOnlyOneDeviceHasKeepsItsPlaceThroughARemoval() {
        phone.list("p1", "Mixed")
        phone.add("p1", "a"); phone.addFile("p1", "file"); phone.add("p1", "b")
        meet(pc, phone)
        assertEquals(listOf("a", "b"), pc.songs("p1"))
        clock.now += 1000
        pc.drop("p1", "a"); pc.add("p1", "z")
        phone.look(pc.look().changed)
        assertEquals(listOf("file", "b", "z"), phone.songs("p1"))
        clock.now += 1000
        pc.drop("p1", "b")
        phone.look(pc.look().changed)
        assertEquals(listOf("file", "z"), phone.songs("p1"))
    }

    @Test
    fun aCoverMadeHereStaysWhenTheOtherHasNoneToShow() {
        pc.list("p1", "Art", "file:///covers/a.jpg")
        meet(pc, phone)
        clock.now += 1000
        phone.list("p1", "Art 2")
        pc.look(phone.look().changed)
        assertEquals("Art 2", pc.row("p1")?.title)
        assertEquals("file:///covers/a.jpg", pc.row("p1")?.coverUrl)
    }

    @Test
    fun artistsAreFollowedAndLeftOnBoth() {
        pc.follow("UC1")
        meet(pc, phone)
        assertEquals(listOf("UC1"), phone.artists())
        clock.now += 1000
        phone.follow()
        pc.look(phone.look().changed)
        assertEquals(emptyList<String>(), pc.artists())
    }

    @Test
    fun aNewerMonthReplacesTheOlderOneAndIsNeverAddedTwice() {
        pc.hear("2026-12", "a", 60_000)
        phone.hear("2026-12", "a", 30_000)
        repeat(3) {
            assertMet(pc, phone)
            clock.now += 1000
        }
        assertEquals(mapOf("a" to 60_000L), phone.heardFrom("pc", "2026-12"))
        assertEquals(mapOf("a" to 30_000L), pc.heardFrom("phone", "2026-12"))
        pc.hear("2026-12", "a", 5_000)
        meet(pc, phone)
        assertEquals(mapOf("a" to 65_000L), phone.heardFrom("pc", "2026-12"))
        runBlocking { pc.sync.forget(); phone.sync.forget() }
        meet(pc, phone)
        assertEquals(mapOf("a" to 65_000L), phone.heardFrom("pc", "2026-12"))
        // Its own month is never what another says it is.
        assertEquals(30_000L, phone.lib.own.getValue("2026-12").tracks.single().ms)
        assertNull(phone.heardFrom("phone", "2026-12"))
    }

    @Test
    fun aPrunedMonthIsNotARemovalAndAPlayUnderMyOwnIdIsNeverTaken() {
        phone.hear("2023-01", "a", 1_000)
        meet(pc, phone)
        clock.now += 1000
        phone.lib.own.clear()
        assertTrue(phone.look().changed.isEmpty())
        val before = phone.store.rows.getValue("play\nphone|2023-01")
        phone.look(mapOf(SyncCollection.PLAY to listOf(rec("phone|2023-01", 9_000_000, portableShare(StoredBucket(month = "2023-01"))))))
        assertEquals(before, phone.store.rows.getValue("play\nphone|2023-01"))
        assertTrue(phone.lib.linked.isEmpty())
    }

    @Test
    fun forgettingKeepsTheListeningOfOthersToHandOn() = runBlocking {
        pc.hear("2026-12", "a", 1_000)
        meet(pc, phone)
        phone.sync.forget()
        val handed = phone.sync.newerThan(SyncCollection.PLAY, emptyList())
        assertEquals(listOf("pc|2026-12"), handed.map { it.id })
        assertNotNull(handed.single().value)
    }

    @Test
    fun aRestoredLibraryCountsAsChangedNowAndRemovesNothing() {
        pc.list("p1", "Old"); pc.add("p1", "a")
        meet(pc, phone)
        clock.now += 1000
        pc.delete("p1")
        pc.list("p9", "Restored")
        runBlocking { pc.sync.forget(asOfNow = true) }
        assertEquals(clock.now, pc.store.rows.getValue("list\np9").t)
        meet(pc, phone)
        assertEquals("Old", phone.row("p1")?.title)
        assertEquals("Restored", phone.row("p9")?.title)
        assertEquals(listOf("a"), same("p1"))
    }

    @Test
    fun replacingTheLibraryNeverTurnsWhatIsGoneIntoARemoval() {
        pc.list("p1", "Old"); pc.add("p1", "a")
        meet(pc, phone)
        clock.now += 1000
        runBlocking {
            phone.sync.replacing {
                phone.delete("p1")
                phone.list("p2", "From the file")
            }
        }
        assertTrue(phone.store.rows.values.none { it.gone })
        meet(pc, phone)
        assertEquals(listOf("a"), same("p1"))
        assertEquals("From the file", pc.row("p2")?.title)
    }

    @Test
    fun linkingLosesNothingThePhoneHadRemovedLongBeforeAndRemovalsGoThroughAfterwards() {
        val other = Device("other", clock, 1L)
        phone.list("p1", "Album"); phone.add("p1", "a")
        meet(other, phone)
        clock.now += 1000
        phone.drop("p1", "a"); phone.look()
        clock.now += 1000
        pc.list("p1", "Album"); pc.add("p1", "a")
        meet(pc, phone)
        assertMet(pc, phone)
        assertEquals(listOf("a"), same("p1"))
        clock.now += 1000
        phone.drop("p1", "a")
        pc.look(phone.look().changed)
        assertEquals(emptyList<String>(), pc.songs("p1"))
    }

    @Test
    fun aComputersChangeIsHandedToTheOtherComputer() {
        val second = Device("second", clock, 1L)
        pc.list("p1", "Mine"); pc.add("p1", "a")
        meet(pc, phone)
        meet(second, phone)
        clock.now += 1000
        pc.list("p1", "Renamed"); pc.add("p1", "b"); pc.follow("UC1"); pc.hear("2026-12", "a", 1_000)
        val exchange = phone.look(pc.look().changed)
        assertTrue(exchange.changed.isEmpty())
        second.look(exchange.accepted)
        assertEquals("Renamed", second.row("p1")?.title)
        assertEquals(listOf("a", "b"), second.songs("p1"))
        assertEquals(listOf("UC1"), second.artists())
        assertEquals(mapOf("a" to 1_000L), second.heardFrom("pc", "2026-12"))
        assertEquals(pc.digest(), phone.digest())
        assertEquals(second.digest(), phone.digest())
    }

    @Test
    fun aSongThePhoneCannotHoldIsHandedOnAndNeverRemoved() = runBlocking {
        phone.look()
        val x = "v:${vid("x")}"
        val y = "v:${vid("y")}"
        val item = itemRecord("p1", "s:abc", 2_000_000, "only on Spotify")
        val exchange = phone.look(
            mapOf(
                SyncCollection.LIST to listOf(listRecord("p1", 2_000_000, "Mine", listOf(x, "s:abc", y))),
                SyncCollection.ITEM to listOf(itemRecord("p1", x, 2_000_000, "x"), item, itemRecord("p1", y, 2_000_000, "y")),
            ),
        )
        assertEquals(item, exchange.accepted[SyncCollection.ITEM]?.get(1))
        assertEquals(listOf("x", "y"), phone.songs("p1"))
        clock.now = 3_000_000
        assertTrue(phone.look().changed.isEmpty())
        val handed = phone.sync.newerThan(SyncCollection.ITEM, emptyList()).single { it.id == "p1\ns:abc" }
        assertEquals(item, handed)
        // A rename here still tells the song in its place.
        phone.list("p1", "Renamed")
        val told = phone.look().changed.getValue(SyncCollection.LIST).single()
        assertEquals(listOf(x, "s:abc", y), (told.value as JsonObject)["order"].strings())
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun aSongThatCameBeforeItsListGoesInWithIt() {
        phone.look()
        val x = "v:${vid("x")}"
        phone.look(mapOf(SyncCollection.ITEM to listOf(itemRecord("p1", x, 2_000_000, "x"))))
        assertNull(phone.row("p1"))
        assertTrue(phone.look().changed.isEmpty())
        phone.look(mapOf(SyncCollection.LIST to listOf(listRecord("p1", 2_000_000, "Mine", listOf(x)))))
        assertEquals(listOf("x"), phone.songs("p1"))
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun aPinPastTheLimitIsRememberedAndNotTakenBack() {
        val others = (1..6).map { "VL$it" }
        phone.lib.state = phone.lib.state.copy(pins = others)
        phone.look()
        phone.look(mapOf(SyncCollection.LIST to listOf(listRecord("p1", 2_000_000, "Mine", emptyList(), pinned = true))))
        assertEquals(others, phone.lib.state.pins)
        clock.now = 3_000_000
        assertTrue(phone.look().changed.isEmpty())
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1))
        assertTrue(phone.look().changed.isEmpty())
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1) + pageOf("p1"))
        assertTrue(phone.look().changed.isEmpty())
        clock.now += 1000
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1))
        val told = phone.look().changed.getValue(SyncCollection.LIST).single()
        assertEquals(JsonPrimitive(false), (told.value as JsonObject)["pinned"])
    }

    @Test
    fun anEditMadeWhileTheChangesGoInIsKeptAndTold() {
        pc.list("p1", "Mine"); pc.add("p1", "a"); pc.add("p1", "b")
        meet(pc, phone)
        clock.now += 1000
        pc.add("p1", "c")
        val told = pc.look().changed
        phone.lib.meanwhile = { phone.drop("p1", "a") }
        phone.look(told)
        assertEquals(listOf("b", "c"), phone.songs("p1"))
        clock.now += 1000
        val mine = phone.look().changed
        assertNull(mine.getValue(SyncCollection.ITEM).single().value)
        pc.look(mine)
        assertEquals(listOf("b", "c"), pc.songs("p1"))
    }

    @Test
    fun aFailedWriteSavesNothingAndIsTakenTheNextTime() {
        pc.list("p1", "Mine")
        meet(pc, phone)
        clock.now += 1000
        pc.list("p1", "Renamed")
        val told = pc.look().changed
        val saved = phone.store.rows.toMap()
        phone.lib.fail = true
        assertTrue(runCatching { phone.look(told) }.isFailure)
        assertEquals(saved, phone.store.rows.toMap())
        phone.lib.fail = false
        phone.look(told)
        assertEquals("Renamed", phone.row("p1")?.title)
    }

    @Test
    fun likedIsNeverRemoved() {
        phone.list(LIKED, "Liked"); phone.add(LIKED, "a")
        meet(pc, phone)
        clock.now += 1000
        val changed = phone.look(mapOf(SyncCollection.LIST to listOf(rec(LIKED, clock.now, null)))).changed
        assertNotNull(changed.getValue(SyncCollection.LIST).single().value)
        assertEquals(listOf("a"), phone.songs(LIKED))
    }

    @Test
    fun nonsenseIsIgnoredWithoutFailingTheRest() {
        phone.list("p1", "Mine")
        phone.look()
        val t = 5_000_000L
        val exchange = phone.look(
            mapOf(
                SyncCollection.LIST to listOf(
                    rec("p2", t, JsonObject(mapOf("title" to JsonPrimitive(7)))),
                    rec("a\nb", t, null),
                    listRecord("p3", -1, "Negative", emptyList()),
                    listRecord("p4", t, "Good", emptyList()),
                ),
                SyncCollection.ITEM to listOf(rec("p1\nv:q", t, JsonPrimitive("x")), rec("noseparator", t, null)),
                SyncCollection.ARTIST to listOf(rec("UC", t, JsonPrimitive(3))),
                SyncCollection.PLAY to listOf(
                    rec("pc|2026-12", t, JsonObject(mapOf("month" to JsonPrimitive(1)))),
                    rec("pc|../../x", t, portableShare(StoredBucket(month = "../../x"))),
                    rec("nobar", t, null),
                ),
            ),
        )
        assertEquals(listOf("p4"), exchange.accepted.values.flatten().map { it.id })
        assertNull(phone.row("p2"))
        assertNull(phone.row("p3"))
        assertEquals("Good", phone.row("p4")?.title)
        assertEquals(emptyList<String>(), phone.songs("p1"))
        assertTrue(phone.lib.linked.isEmpty())
        clock.now = 9_000_000
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun theDigestIsTheReferenceFormula() {
        phone.list("p1", "Mine"); phone.add("p1", "aaaaaaaaaaa")
        phone.look()
        val digest = phone.digest()
        assertEquals("3c1a35ad18bdfef2a49e467721884c8ac44e5c4d61539b80156d0b48c2edf2c6", digest[SyncCollection.LIST])
        assertEquals("97ee26eff0a1d1cf8ca73327f62ebecf933d42e58438519d18d38f22b2c271a1", digest[SyncCollection.ITEM])
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", digest[SyncCollection.PLAY])
        // Sorted by UTF-16 units: a surrogate pair comes before U+E000.
        val other = Device("phone", clock, 2L)
        other.follow("b", "a", "\uE000", "\uD834\uDD1E")
        other.look()
        assertEquals("54b030c38e728a0e1f8b326fe4df540f31f30cef5f40dd5c59e8ec8f4db0d4a9", other.digest()[SyncCollection.ARTIST])
    }

    @Test
    fun whatIsLackingIsOnlyWhatIsNewer() = runBlocking {
        phone.list("p1", "Mine")
        phone.look()
        assertFalse(phone.sync.lacks(SyncCollection.LIST, listOf(SyncVersion("p1", 1, "pc"))))
        assertTrue(phone.sync.lacks(SyncCollection.LIST, listOf(SyncVersion("p1", 2, "zz"))))
        assertTrue(phone.sync.lacks(SyncCollection.LIST, listOf(SyncVersion("p2", 1, "pc"))))
        assertFalse(phone.sync.lacks(SyncCollection.PLAY, listOf(SyncVersion("phone|2026-12", 9, "pc"))))
    }

    @Test
    fun aMonthIsSentWholeWithEveryFieldAndNoFilePictures() {
        val share = portableShare(
            StoredBucket(month = "2026-12", tracks = listOf(TrackEntry("b", art = "file:///a.jpg"), TrackEntry("a", art = "https://i/a"))),
        )
        for (field in listOf("month", "tracks", "artists", "albums", "hours", "days")) assertTrue(field, field in share)
        val read = readBucket("2026-12", share)!!
        assertEquals(listOf("a", "b"), read.tracks.map { it.id })
        assertNull(read.tracks[1].art)
    }
}
