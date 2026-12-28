package dev.auden.sync

import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.data.stats.StoredBucket
import com.music.bitchord.data.stats.TrackEntry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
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
    override fun save(rows: Collection<Shadow>, removed: Collection<String>) {
        removed.forEach { this.rows.remove(it) }
        rows.forEach { this.rows[it.k] = it }
    }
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

    fun look(incoming: SyncRecords = emptyMap(), plays: Boolean = true, from: String? = null) =
        runBlocking { sync.exchange(incoming, plays, from) }

    /** The records of this device the computer (or phone) [peer] has not said it has. */
    fun unconfirmed(peer: String) = store.rows.values
        .filter { !it.gone && !it.k.startsWith("play\n") && !(it.t == 0L && it.d.isEmpty()) && peer !in it.confirmed }
        .map { it.k }

    fun merge() = runBlocking { sync.mergeTwins() }

    fun pin(vararg lists: String) {
        lib.state = lib.state.copy(pins = lists.map { if (it.startsWith("x")) it else pageOf(it) })
    }

    fun pins() = lib.state.pins.filterNot { it.startsWith("x") }.map { it.removePrefix("local:playlist:").removePrefix("local:offline:") }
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

/** [from] sends [records] and [to] says what it has of them; returns what [to] has to say back. */
private fun tell(from: Device, to: Device, records: SyncRecords): SyncRecords = runBlocking {
    val back = to.look(records, from = from.id)
    for ((c, of) in records) if (c != SyncCollection.PLAY) from.sync.told(c, to.id, to.sync.has(c, of))
    back.changed
}

/** What two devices do when they meet. */
private fun meet(a: Device, b: Device): Pair<Map<SyncCollection, String>, Map<SyncCollection, String>> = runBlocking {
    a.look()
    b.look()
    for (c in SyncCollection.entries) {
        val ia = a.sync.indexOf(c)
        val ib = b.sync.indexOf(c)
        a.sync.told(c, b.id, ib)
        b.sync.told(c, a.id, ia)
        val ra = a.sync.newerThan(c, ib)
        val rb = b.sync.newerThan(c, ia)
        // As on the wire: what comes may be answered with more.
        tell(b, a, tell(a, b, if (ra.isEmpty()) emptyMap() else mapOf(c to ra)))
        tell(a, b, tell(b, a, if (rb.isEmpty()) emptyMap() else mapOf(c to rb)))
    }
    val x = a.digest()
    val y = b.digest()
    for (c in SyncCollection.entries) {
        if (x[c] != y[c]) continue
        a.sync.told(c, b.id)
        b.sync.told(c, a.id)
    }
    x to y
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
        assertEquals(emptyList<String>(), a.unconfirmed(b.id))
        assertEquals(emptyList<String>(), b.unconfirmed(a.id))
    }

    private fun rec(id: String, t: Long, value: JsonElement?, d: String = "pc") = SyncRecord(id, t, d, value)

    private fun listRecords(id: String, t: Long, title: String, order: List<String>, pinned: Boolean = false): SyncRecords {
        val details = mutableListOf(
            rec("$id\ntitle", t, JsonPrimitive(title)),
            rec("$id\norder", t, JsonArray(order.map(::JsonPrimitive))),
        )
        if (pinned) details.add(rec("$id\npinned", t, JsonPrimitive(true)))
        return mapOf(
            SyncCollection.LIST to listOf(rec(id, t, listValue(ListValue(title, 1L, null, "PLAYLIST")))),
            SyncCollection.DETAIL to details,
        )
    }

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
        // A rename and a song leave the record that says the list is there alone.
        assertNull(told[SyncCollection.LIST])
        assertEquals(listOf("p1\ntitle", "p1\norder"), told[SyncCollection.DETAIL]?.map { it.id })
        assertTrue(tell(phone, pc, told).isEmpty())
        assertEquals(listOf("a", "c", "d"), same("p1"))
        assertEquals("Renamed", pc.row("p1")?.title)
        assertEquals(pc.digest(), phone.digest())
        clock.now += 1000
        pc.delete("p1")
        val gone = pc.look().changed
        // One record says it, and what was of the list is forgotten.
        assertEquals(listOf(SyncCollection.LIST), gone.keys.toList())
        assertTrue(pc.store.rows.keys.none { it.startsWith("item\np1") || it.startsWith("detail\np1") })
        assertTrue(tell(pc, phone, gone).isEmpty())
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
        tell(pc, phone, pc.look().changed)
        assertEquals(listOf("file", "b", "z"), phone.songs("p1"))
        clock.now += 1000
        pc.drop("p1", "b")
        tell(pc, phone, pc.look().changed)
        assertEquals(listOf("file", "z"), phone.songs("p1"))
    }

    @Test
    fun aCoverMadeHereStaysWhenTheOtherHasNoneToShow() {
        pc.list("p1", "Art", "file:///covers/a.jpg")
        meet(pc, phone)
        clock.now += 1000
        phone.list("p1", "Art 2")
        tell(phone, pc, phone.look().changed)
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
        tell(phone, pc, phone.look().changed)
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
        tell(phone, pc, phone.look().changed)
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
        val exchange = phone.look(pc.look().changed, from = pc.id)
        assertTrue(exchange.changed.isEmpty())
        tell(phone, second, exchange.accepted)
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
            listRecords("p1", 2_000_000, "Mine", listOf(x, "s:abc", y)) + mapOf(
                SyncCollection.ITEM to listOf(itemRecord("p1", x, 2_000_000, "x"), item, itemRecord("p1", y, 2_000_000, "y")),
            ),
            from = "pc",
        )
        assertEquals(item, exchange.accepted[SyncCollection.ITEM]?.get(1))
        assertEquals(listOf("x", "y"), phone.songs("p1"))
        clock.now = 3_000_000
        assertTrue(phone.look().changed.isEmpty())
        val handed = phone.sync.newerThan(SyncCollection.ITEM, emptyList()).single { it.id == "p1\ns:abc" }
        assertEquals(item, handed)
        // A new song here tells the order with the unheld one in its place.
        phone.add("p1", "z")
        val told = phone.look().changed.getValue(SyncCollection.DETAIL).single()
        assertEquals("p1\norder", told.id)
        assertEquals(listOf(x, "s:abc", y, "v:${vid("z")}"), told.value.strings())
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun aSongThatCameBeforeItsListGoesInWithIt() {
        phone.look()
        val x = "v:${vid("x")}"
        phone.look(mapOf(SyncCollection.ITEM to listOf(itemRecord("p1", x, 2_000_000, "x"))))
        assertNull(phone.row("p1"))
        assertTrue(phone.look().changed.isEmpty())
        phone.look(listRecords("p1", 2_000_000, "Mine", listOf(x)))
        assertEquals(listOf("x"), phone.songs("p1"))
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun aPinPastTheLimitIsRememberedAndNotTakenBack() {
        val others = (1..6).map { "VL$it" }
        phone.lib.state = phone.lib.state.copy(pins = others)
        phone.look()
        phone.look(listRecords("p1", 2_000_000, "Mine", emptyList(), pinned = true), from = "pc")
        assertEquals(others, phone.lib.state.pins)
        clock.now = 3_000_000
        assertTrue(phone.look().changed.isEmpty())
        // Room appears: it is not pinned by itself, nor unpinned where it is.
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1))
        assertTrue(phone.look().changed.isEmpty())
        assertEquals(others.drop(1), phone.lib.state.pins)
        // Pinned by hand it is an ordinary pin.
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1) + pageOf("p1"))
        assertTrue(phone.look().changed.isEmpty())
        clock.now += 1000
        phone.lib.state = phone.lib.state.copy(pins = others.drop(1))
        val told = phone.look().changed.getValue(SyncCollection.DETAIL).single()
        assertEquals("p1\npinned", told.id)
        assertNull(told.value)
    }

    @Test
    fun anEditMadeWhileTheChangesGoInIsKeptAndTold() {
        pc.list("p1", "Mine"); pc.add("p1", "a"); pc.add("p1", "b")
        meet(pc, phone)
        clock.now += 1000
        pc.add("p1", "c")
        val told = pc.look().changed
        phone.lib.meanwhile = { phone.drop("p1", "a") }
        phone.look(told, from = pc.id)
        assertEquals(listOf("b", "c"), phone.songs("p1"))
        clock.now += 1000
        val mine = phone.look().changed
        assertNull(mine.getValue(SyncCollection.ITEM).single().value)
        tell(phone, pc, mine)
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
        assertTrue(runCatching { phone.look(told, from = pc.id) }.isFailure)
        assertEquals(saved, phone.store.rows.toMap())
        phone.lib.fail = false
        phone.look(told, from = pc.id)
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
                    rec("p3", -1, listValue(ListValue("Negative", 1L, null, "PLAYLIST"))),
                    rec("p4", t, listValue(ListValue("Good", 1L, null, "PLAYLIST"))),
                ),
                SyncCollection.DETAIL to listOf(
                    rec("p1\ntitle", t, null),
                    rec("p1\npinned", t, JsonPrimitive(false)),
                    rec("p1\ncover", t, JsonPrimitive("file:///a.jpg")),
                    rec("p1", t, JsonPrimitive("x")),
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
        assertEquals("4b80abb716de369fd57a1574764bdc8300142fbe13413a6019f0048d31ae960b", digest[SyncCollection.DETAIL])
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

    // ---- Changed apart: the correction's table --------------------------------------------

    private fun trip() {
        pc.list(LIKED, "Liked"); pc.add(LIKED, "l")
        pc.list("p1", "Trip")
        listOf("a", "b", "c").forEach { pc.add("p1", it) }
        assertMet(pc, phone)
    }

    /** Each acts with the other away, the first one before; then they meet, and meeting again says nothing more. */
    private fun apart(vararg acts: Pair<Device, Device.() -> Unit>): List<String> {
        for ((device, act) in acts) {
            clock.now += 1000
            device.act()
            device.look()
        }
        clock.now += 1000
        val (x, y) = meet(pc, phone)
        assertEquals(x, y)
        val again = meet(pc, phone)
        assertEquals(x to y, again)
        assertEquals(emptyList<String>(), pc.unconfirmed(phone.id))
        assertEquals(emptyList<String>(), phone.unconfirmed(pc.id))
        assertEquals(pc.row("p1")?.title, phone.row("p1")?.title)
        return same("p1")
    }

    @Test
    fun aRenameAndASongAddedApartBothStay() {
        trip()
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { list("p1", "New") }, pc to { add("p1", "d") }))
        assertEquals("New", pc.row("p1")?.title)
    }

    @Test
    fun songsAddedOnBothGoByTheLatestOrderWithTheRestAfter() {
        trip()
        assertEquals(listOf("a", "b", "c", "e", "d"), apart(phone to { add("p1", "d") }, pc to { add("p1", "e") }))
    }

    @Test
    fun aSongRemovedAndOneAddedApartBothHappen() {
        trip()
        assertEquals(listOf("b", "c", "d"), apart(phone to { drop("p1", "a") }, pc to { add("p1", "d") }))
    }

    @Test
    fun aListRemovedOnThePhoneAndAddedToOnTheComputerStaysWhole() {
        trip()
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { delete("p1") }, pc to { add("p1", "d") }))
        assertEquals("Trip", phone.row("p1")?.title)
    }

    @Test
    fun aListAddedToOnThePhoneAndRemovedOnTheComputerStaysWhole() {
        trip()
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { add("p1", "d") }, pc to { delete("p1") }))
        assertEquals("Trip", pc.row("p1")?.title)
    }

    @Test
    fun aListRemovedFirstStaysWholeWhenItIsChangedAfterwardsEitherWay() {
        trip()
        assertEquals(listOf("a", "b", "c", "d"), apart(pc to { delete("p1") }, phone to { add("p1", "d") }))
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { list("p1", "Kept") }, pc to { delete("p1") }))
        assertEquals("Kept", pc.row("p1")?.title)
    }

    @Test
    fun aListRemovedAndLeftAloneGoes() {
        trip()
        apart(phone to { delete("p1") })
        assertNull(pc.row("p1"))
        assertNull(phone.row("p1"))
    }

    @Test
    fun aListAddedToAndThenRemovedOnTheSameDeviceGoes() {
        trip()
        apart(phone to { add("p1", "d"); look(); delete("p1") })
        assertNull(pc.row("p1"))
        assertNull(phone.row("p1"))
    }

    @Test
    fun removingSongsOrReorderingDoesNotSaveARemovedList() {
        trip()
        apart(pc to { drop("p1", "a") }, phone to { delete("p1") })
        assertNull(pc.row("p1"))
    }

    @Test
    fun ofTwoRenamesTheLaterStays() {
        trip()
        apart(pc to { list("p1", "From PC") }, phone to { list("p1", "From phone") })
        assertEquals("From phone", pc.row("p1")?.title)
    }

    @Test
    fun thePhonesPinsOfAListAndOfLikedReachTheComputer() {
        trip()
        apart(phone to { pin("p1", LIKED) })
        // The order pins are in does not travel.
        assertEquals(setOf("p1", LIKED), pc.pins().toSet())
    }

    @Test
    fun aPinThatDoesNotFitOnTheComputerStaysOnThePhoneOnly() {
        trip()
        val full = (1..6).map { "x$it" }.toTypedArray()
        pc.pin(*full); pc.look()
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { pin("p1") }, pc to { add("p1", "d") }))
        assertEquals(listOf("p1"), phone.pins())
        assertEquals(emptyList<String>(), pc.pins())
        assertEquals(6, pc.lib.state.pins.size)
    }

    @Test
    fun anUnpinAndASongAddedApartBothHappen() {
        trip()
        apart(phone to { pin("p1") })
        assertEquals(listOf("p1"), pc.pins())
        assertEquals(listOf("a", "b", "c", "d"), apart(phone to { pin() }, pc to { add("p1", "d") }))
        assertEquals(emptyList<String>(), pc.pins())
        assertEquals(emptyList<String>(), phone.pins())
    }

    @Test
    fun aRemovedListGivesUpItsPin() {
        trip()
        apart(phone to { pin("p1") })
        apart(phone to { delete("p1") })
        assertEquals(emptyList<String>(), pc.pins())
        assertEquals(emptyList<String>(), phone.pins())
    }

    @Test
    fun whatEachHeardAddsUpAlsoAfterMeetingAgain() {
        phone.hear("2026-12", "a", 1_000); phone.hear("2026-12", "a", 1_000)
        pc.hear("2026-12", "a", 1_000)
        repeat(2) {
            assertMet(pc, phone)
            val onPc = pc.lib.own.getValue("2026-12").tracks.single().plays + pc.lib.linked.getValue("phone" to "2026-12").tracks.single().plays
            val onPhone = phone.lib.own.getValue("2026-12").tracks.single().plays + phone.lib.linked.getValue("pc" to "2026-12").tracks.single().plays
            assertEquals(3, onPc)
            assertEquals(3, onPhone)
            clock.now += 1000
        }
    }

    // ---- Unconfirmed, provisional, and what is kept -----------------------------------------

    @Test
    fun aListJustReceivedTakesTheNameAndOrderThatComeAfterWhateverTheirDate() {
        phone.look()
        val x = "v:${vid("x")}"
        val y = "v:${vid("y")}"
        phone.look(mapOf(SyncCollection.LIST to listOf(rec("p1", 5, listValue(ListValue("Made", 1L, null, "PLAYLIST"))))), from = "pc")
        val title = phone.store.rows.getValue("detail\np1\ntitle")
        assertEquals(0L to "", title.t to title.d)
        assertTrue(phone.look().changed.isEmpty())
        phone.look(listRecords("p1", 5, "Real", listOf(y, x)).filterKeys { it == SyncCollection.DETAIL }, from = "pc")
        phone.look(mapOf(SyncCollection.ITEM to listOf(itemRecord("p1", x, 5, "x"), itemRecord("p1", y, 5, "y"))), from = "pc")
        assertEquals("Real", phone.row("p1")?.title)
        assertEquals(listOf("y", "x"), phone.songs("p1"))
    }

    @Test
    fun provisionalDetailsTravelAndDoNotCountAsChanges() {
        phone.look()
        phone.look(mapOf(SyncCollection.LIST to listOf(rec("p1", 5, listValue(ListValue("Made", 1L, null, "PLAYLIST"))))), from = "pc")
        // Nothing of it is this phone's: a removal from the computer it came from goes through.
        phone.look(mapOf(SyncCollection.LIST to listOf(rec("p1", 9, null))), from = "pc")
        assertNull(phone.row("p1"))
        val other = Device("other", clock, 1L)
        other.look()
        other.look(mapOf(SyncCollection.DETAIL to listOf(rec("p2\ntitle", 0, JsonPrimitive("T"), d = ""))), from = "phone")
        assertNotNull(other.store.rows["detail\np2\ntitle"])
    }

    @Test
    fun eachComputerHasItsOwnUnconfirmedMarks() = runBlocking {
        val second = Device("second", clock, 1L)
        pc.list("p1", "Mine"); pc.add("p1", "a")
        meet(pc, phone)
        meet(second, phone)
        clock.now += 1000
        phone.add("p1", "b")
        val told = phone.look().changed
        tell(phone, pc, told)
        assertEquals(emptyList<String>(), phone.unconfirmed(pc.id))
        assertEquals(listOf("detail\np1\norder", "item\np1\nv:${vid("b")}"), phone.unconfirmed(second.id).sorted())
        // A removal from the computer that has it all goes through, whatever another still lacks.
        clock.now += 1000
        pc.delete("p1")
        val exchange = phone.look(pc.look().changed, from = pc.id)
        assertNull(phone.row("p1"))
        assertTrue(exchange.changed.isEmpty())
    }

    @Test
    fun aRemovalFromAComputerThatLacksSomethingIsRefused() {
        val second = Device("second", clock, 1L)
        pc.list("p1", "Mine"); pc.add("p1", "a")
        meet(pc, phone)
        meet(second, phone)
        clock.now += 1000
        pc.add("p1", "b")
        // Taken from one computer: the other has not got it yet.
        phone.look(pc.look().changed, from = pc.id)
        clock.now += 1000
        second.delete("p1")
        val back = phone.look(second.look().changed, from = second.id).changed
        assertEquals(listOf("a", "b"), phone.songs("p1"))
        tell(phone, second, back)
        assertEquals(listOf("a", "b"), second.songs("p1"))
        assertEquals("Mine", second.row("p1")?.title)
    }

    @Test
    fun aRemovalPassedOnByAThirdIsTakenWhenWhoMadeItHadItAll() {
        val second = Device("second", clock, 1L)
        phone.list("p1", "Mine"); phone.add("p1", "a")
        meet(phone, pc)
        assertEquals(emptyList<String>(), phone.unconfirmed(pc.id))
        clock.now += 1000
        pc.delete("p1")
        // The second never told the phone it has it: it only passes the removal on.
        val removal = pc.look().changed
        assertTrue(phone.unconfirmed(second.id).isNotEmpty())
        phone.look(removal, from = second.id)
        assertNull(phone.row("p1"))
    }

    @Test
    fun whatIsOfARemovedListIsIgnoredAndNotSaidToBeHeld() = runBlocking {
        trip()
        clock.now += 1000
        pc.add("p1", "d")
        val sent = pc.look().changed
        phone.delete("p1")
        phone.look()
        val exchange = phone.look(sent, from = pc.id)
        assertTrue(exchange.accepted.isEmpty())
        assertEquals(emptyList<SyncVersion>(), phone.sync.has(SyncCollection.ITEM, sent.getValue(SyncCollection.ITEM)))
        assertNull(phone.row("p1"))
    }

    @Test
    fun aRemovedListWithUnheldSongsAComputerLacksStays() = runBlocking {
        val second = Device("second", clock, 1L)
        meet(pc, phone)
        meet(second, phone)
        clock.now = 2_000_000
        phone.look(
            listRecords("p1", clock.now, "Mine", listOf("s:abc")) +
                mapOf(SyncCollection.ITEM to listOf(itemRecord("p1", "s:abc", clock.now, "only on Spotify"))),
            from = pc.id,
        )
        clock.now += 1000
        phone.look(mapOf(SyncCollection.LIST to listOf(rec("p1", clock.now, null, d = "second"))), from = second.id)
        assertNotNull(phone.row("p1"))
        assertEquals(listOf("p1\ns:abc"), phone.sync.newerThan(SyncCollection.ITEM, emptyList()).map { it.id })
    }

    @Test
    fun aComputerLinkedAgainHasConfirmedNothing() = runBlocking {
        trip()
        phone.sync.joined(pc.id)
        assertTrue(phone.unconfirmed(pc.id).isNotEmpty())
        clock.now += 1000
        phone.look(mapOf(SyncCollection.LIST to listOf(rec("p1", clock.now, null))), from = pc.id)
        assertNotNull(phone.row("p1"))
        phone.sync.setPeers(emptySet())
        assertTrue(phone.store.rows.values.all { it.confirmed.isEmpty() })
    }

    @Test
    fun onlyOtherDevicesListeningOutlivesAChangeOfFormat() {
        val v = JsonPrimitive("month")
        val rows = listOf(
            Shadow("play\nphone|2026-12", 3, "phone", l = "x"),
            Shadow("play\npc|2026-12", 4, "pc", v = v),
            Shadow("play\npc|2026-11", 5, "pc", gone = true),
            Shadow("list\np1", 6, "pc", v = v),
            Shadow("item\np1\ns:abc", 7, "pc", v = v),
        )
        assertEquals(listOf(Shadow("play\npc|2026-12", 4, "pc", v = v)), keptListening(rows))
    }

    // ---- One album or playlist saved on both sides ------------------------------------------

    private fun Device.saved(id: String, title: String, source: String?, vararg songs: String, createdAt: Long = 1L) {
        lib.state = lib.state.copy(
            lists = lib.state.lists + LibraryList(id, title, createdAt, source, "ALBUM", null, null, emptyList()),
        )
        songs.forEach { add(id, it) }
    }

    private fun Device.ids() = lib.state.lists.map { it.id }.filter { it != LIKED }.sorted()

    /** The phone joins what it can, and both hear of it until nothing more is said. */
    private fun settle() {
        assertMet(pc, phone)
        clock.now += 1000
        tell(phone, pc, phone.merge().changed)
        clock.now += 1000
        assertMet(pc, phone)
        assertEquals(phone.digest(), pc.digest())
        assertTrue(phone.merge().changed.isEmpty())
    }

    @Test
    fun theSameAlbumSavedOnBothBecomesTheOldestWithTheSongsOfBoth() {
        phone.saved("p9", "Mine", "MPREb_1", "a", "b")
        pc.saved("p1", "Theirs", "MPREb_1", "b", "c", createdAt = 2L)
        pc.lib.state = pc.lib.state.copy(lists = pc.lib.state.lists.map { it.copy(note = "n", coverUrl = "https://i/c.jpg") })
        settle()
        assertEquals(listOf("p9"), phone.ids())
        assertEquals(listOf("p9"), pc.ids())
        assertEquals(listOf("a", "b", "c"), same("p9"))
        for (device in listOf(phone, pc)) {
            assertEquals("Mine", device.row("p9")?.title)
            assertEquals("n", device.row("p9")?.note)
            assertEquals("https://i/c.jpg", device.row("p9")?.coverUrl)
        }
    }

    @Test
    fun twoThatMergeAtOnceKeepTheSameOne() {
        phone.saved("p9", "A", "PL1", "a")
        pc.saved("p1", "A", "PL1", "b", createdAt = 2L)
        assertMet(pc, phone)
        clock.now += 1000
        val mine = phone.merge().changed
        val theirs = runBlocking { pc.sync.mergeTwins() }.changed
        phone.look(theirs, from = pc.id)
        pc.look(mine, from = phone.id)
        assertMet(pc, phone)
        assertEquals(listOf("p9"), phone.ids())
        assertEquals(listOf("p9"), pc.ids())
    }

    @Test
    fun aBrowseIdWithItsPrefixAndWithoutItIsOneList() {
        phone.saved("p1", "A", "VLPL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        settle()
        assertEquals(listOf("p1"), pc.ids())
    }

    @Test
    fun listsWithNoSourceMixesOrSavedOnOneDeviceStayApart() {
        phone.saved("p1", "A", null, "a")
        pc.saved("p2", "A", null, "b")
        phone.saved("p3", "Mix", "local:mix:daily1", "a")
        pc.saved("p4", "Mix", "local:mix:daily1", "b")
        pc.saved("p5", "Twice", "PL5", "a")
        pc.saved("p6", "Twice", "PL5", "b")
        settle()
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), phone.ids())
    }

    @Test
    fun aPinnedCopyGivesItsPlaceToTheOneThatStaysEvenWhenAllAreTaken() {
        phone.saved("p1", "A", "PL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        pc.pin("p2")
        assertMet(pc, phone)
        phone.lib.state = phone.lib.state.copy(pins = phone.lib.state.pins + (1..5).map { "x$it" })
        settle()
        assertEquals(listOf("p1"), phone.pins())
        assertEquals(6, phone.lib.state.pins.size)
        assertEquals(listOf("p1"), pc.pins())
    }

    @Test
    fun aPinThatNeverFittedIsNotMadeByJoiningLists() {
        phone.saved("p1", "A", "PL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        pc.pin("p2")
        val full = (1..6).map { "x$it" }
        phone.lib.state = phone.lib.state.copy(pins = full)
        assertMet(pc, phone)
        phone.lib.state = phone.lib.state.copy(pins = full.drop(1))
        settle()
        assertEquals(full.drop(1), phone.lib.state.pins)
        assertEquals(listOf("p1"), pc.pins())
    }

    @Test
    fun songsThePhoneCannotHoldMoveToTheListThatStays() = runBlocking {
        phone.saved("p1", "A", "PL1", "a")
        phone.look()
        phone.look(
            mapOf(
                SyncCollection.LIST to listOf(rec("p2", clock.now, listValue(ListValue("A", 1L, "PL1", "ALBUM")))),
                SyncCollection.ITEM to listOf(itemRecord("p2", "s:abc", clock.now, "only on Spotify")),
            ),
            from = "pc",
        )
        clock.now += 1000
        val changed = phone.merge().changed
        assertEquals(listOf("p1"), phone.ids())
        assertTrue(changed.getValue(SyncCollection.ITEM).any { it.id == "p1\ns:abc" && it.value != null })
        val order = phone.sync.newerThan(SyncCollection.DETAIL, emptyList()).single { it.id == "p1\norder" }
        assertEquals(listOf("v:${vid("a")}", "s:abc"), order.value.strings())
        assertTrue(phone.look().changed.isEmpty())
    }

    @Test
    fun aRemovedCopyTheComputerStillHadSomethingForComesBackAndIsJoinedAgain() {
        phone.saved("p1", "A", "PL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        assertMet(pc, phone)
        clock.now += 1000
        pc.add("p2", "c")
        pc.look()
        val merged = phone.merge().changed
        assertEquals(listOf("p1"), phone.ids())
        tell(phone, pc, merged)
        assertEquals(listOf("p1", "p2"), pc.ids())
        clock.now += 1000
        settle()
        assertEquals(listOf("p1"), phone.ids())
        assertEquals(listOf("p1"), pc.ids())
        assertEquals(listOf("a", "b", "c"), same("p1").sorted())
    }

    @Test
    fun stoppedBeforeTheOtherCopyGoesBothAreLeftAndTheNextTimeJoinsThem() {
        phone.saved("p1", "A", "PL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        assertMet(pc, phone)
        clock.now += 1000
        phone.lib.meanwhile = { phone.lib.fail = true }
        assertTrue(runCatching { phone.merge() }.isFailure)
        assertEquals(listOf("p1", "p2"), phone.ids())
        assertEquals(listOf("a", "b"), phone.songs("p1"))
        phone.lib.fail = false
        settle()
        assertEquals(listOf("p1"), pc.ids())
        assertEquals(listOf("a", "b"), same("p1"))
    }

    @Test
    fun aCopyWithAPictureMadeHereIsNotDropped() {
        phone.saved("p1", "A", "PL1", "a")
        pc.saved("p2", "A", "PL1", "b")
        assertMet(pc, phone)
        phone.lib.state = phone.lib.state.copy(
            lists = phone.lib.state.lists.map { if (it.id == "p2") it.copy(coverUrl = "file:///mine.jpg") else it },
        )
        clock.now += 1000
        phone.merge()
        assertEquals(listOf("p1", "p2"), phone.ids())
    }
}
