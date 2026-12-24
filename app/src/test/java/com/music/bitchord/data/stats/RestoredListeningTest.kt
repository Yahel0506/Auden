package com.music.bitchord.data.stats

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

/** Listening that a restore brought back and a linked device also sends is counted once. */
class RestoredListeningTest {
    @get:Rule val folder = TemporaryFolder()

    private val exported = "2026-11-20T12:00:00Z"
    private val exportDay = LocalDate.of(2026, 11, 20)

    /** A month with these (track, day of November, seconds). */
    private fun month(vararg heard: Triple<String, Int, Int>): StoredBucket {
        fun days(of: List<Triple<String, Int, Int>>) = of.groupBy { "2026-11-%02d".format(it.second) }
            .mapValues { (_, rows) -> DayStats(rows.sumOf { it.third * 1000L }, rows.size) }
        return StoredBucket(
            month = "2026-11",
            tracks = heard.groupBy { it.first }.map { (id, rows) ->
                TrackEntry(id = id, ms = rows.sumOf { it.third * 1000L }, plays = rows.size, days = days(rows).toMutableMap())
            },
            hours = List(24) { if (it == 9) heard.sumOf { row -> row.third * 1000L } else 0L },
            days = heard.groupBy { it.second }.mapValues { (_, rows) -> rows.sumOf { it.third * 1000L } },
            trackDays = days(heard.toList()),
        )
    }

    private fun seconds(bucket: StoredBucket) = bucket.tracks.associate { it.id to (it.ms / 1000).toInt() }

    private val mine = Triple("mine", 3, 100)
    private val theirs = Triple("theirs", 5, 200)

    @Before
    fun open() {
        ListeningStats.openAt(folder.newFolder("listening"))
        LinkedListening.init(folder.root)
    }

    private fun own() = runBlocking { ListeningStats.exportAll().single() }

    /** What the Replay adds up: this phone's and every linked device's. */
    private fun total(): Map<String, Int> =
        seconds(LinkedListening.buckets("2026-11").fold(own(), BucketMath::plus))

    @Test
    fun aShareInsideIsTakenOutUpToTheExportDay() {
        val own = month(mine, theirs)
        val later = month(theirs, Triple("theirs", 25, 50))
        val left = BucketMath.takeOut(own, later, exportDay)
        assertEquals(mapOf("mine" to 100), seconds(left))
        assertEquals(100_000L, left.hours[9])
        assertEquals(mapOf(3 to 100_000L), left.days)
    }

    @Test
    fun aShareNotPlainlyInsideIsLeftAlone() {
        val own = month(mine, theirs)
        // Another computer that has one song in common, and one of its own.
        assertSame(own, BucketMath.takeOut(own, month(mine, Triple("other", 4, 10)), exportDay))
        // More of a song than we have.
        assertSame(own, BucketMath.takeOut(own, month(Triple("mine", 3, 102)), exportDay))
        // Nothing from before the export day.
        assertSame(own, BucketMath.takeOut(own, month(Triple("mine", 20, 1)), exportDay))
        // Rounding is let by.
        assertEquals(mapOf("theirs" to 200), seconds(BucketMath.takeOut(own, month(Triple("mine", 3, 101)), exportDay)))
    }

    @Test
    fun aComputersFileRestoredWhileLinked() {
        LinkedListening.put("pc", "2026-11", month(theirs))
        ListeningStats.importAll(LinkedListening.withoutHeld(listOf(month(mine, theirs)), exportDay))
        LinkedListening.restored(exported, listOf("2026-11"))
        LinkedListening.put("pc", "2026-11", month(theirs))
        assertEquals(mapOf("mine" to 100), seconds(own()))
        assertEquals(mapOf("mine" to 100, "theirs" to 200), total())
    }

    @Test
    fun aComputersFileOnANewPhoneLinkedAfterwards() {
        ListeningStats.importAll(listOf(month(mine, theirs)))
        LinkedListening.restored(exported, listOf("2026-11"))
        LinkedListening.put("pc", "2026-11", month(theirs))
        assertEquals(mapOf("mine" to 100), seconds(own()))
        assertEquals(mapOf("mine" to 100, "theirs" to 200), total())
        // A later copy replaces the held one, and takes nothing more.
        LinkedListening.put("pc", "2026-11", month(theirs, Triple("mine", 3, 100)))
        assertEquals(mapOf("mine" to 100), seconds(own()))
    }

    @Test
    fun theOldPhonesMonthsComingBackAndAnUnrelatedComputer() {
        ListeningStats.importAll(listOf(month(mine, theirs)))
        LinkedListening.restored(exported, listOf("2026-11"))
        LinkedListening.put("unrelated", "2026-11", month(mine, Triple("other", 4, 10)))
        assertEquals(mapOf("mine" to 100, "theirs" to 200), seconds(own()))
        LinkedListening.put("old phone", "2026-11", month(mine, theirs))
        assertEquals(emptyMap<String, Int>(), seconds(own()))
    }

    @Test
    fun aMonthNotRestoredIsNeverTouched() {
        ListeningStats.importAll(listOf(month(mine, theirs)))
        LinkedListening.restored(exported, emptyList())
        LinkedListening.put("pc", "2026-11", month(theirs))
        assertEquals(mapOf("mine" to 100, "theirs" to 200), seconds(own()))
    }

    @Test
    fun whatWasHeardSinceTheRestoreStays() {
        ListeningStats.importAll(listOf(month(mine, theirs)))
        LinkedListening.restored(exported, listOf("2026-11"))
        ListeningStats.adjustMonth("2026-11") { BucketMath.plus(it, month(Triple("new", 21, 30))) }
        LinkedListening.put("pc", "2026-11", month(theirs))
        assertEquals(mapOf("mine" to 100, "new" to 30), seconds(own()))
    }
}
