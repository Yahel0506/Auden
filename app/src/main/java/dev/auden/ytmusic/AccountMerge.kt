package dev.auden.ytmusic

import kotlinx.serialization.Serializable

/**
 * What a sync knows of one list (the likes, the albums, one playlist's songs) from the last time, as ids.
 *
 * [both]: seen on both sides. [sent]: added to the account from here and not yet seen in a reading of it, with when —
 * YouTube Music takes a while to list what it was just given, and that is not a removal. [gone]: taken out of the
 * account from here, with when — for the same while it is still listed, and that is not an addition.
 */
@Serializable
data class Baseline(
    val both: Set<String> = emptySet(),
    val sent: Map<String, Long> = emptyMap(),
    val gone: Map<String, Long> = emptyMap(),
)

/**
 * The three-way merge between the library here and the account's: what each side gained or lost since [Baseline] goes to
 * the other. With no baseline — the first time — nothing is taken out of either.
 */
object AccountMerge {
    /** How long the account may go on listing what was taken out of it. */
    const val STALE_MS = 60L * 60 * 1000

    data class Plan(
        val addHere: Set<String>,
        val removeHere: Set<String>,
        val addThere: Set<String>,
        val removeThere: Set<String>,
        /** What is known before any of it is done; what is done moves it on ([added], [removed]). */
        val base: Baseline,
    )

    fun plan(was: Baseline?, here: Set<String>, there: Set<String>, now: Long): Plan {
        val known = was ?: Baseline()
        val waiting = known.sent.filterKeys { it !in there }
        val confirmed = known.both + known.sent.keys.filter { it in there }
        val lostThere = confirmed.filterTo(LinkedHashSet()) { it !in there }.takeUnless { unlikely(it.size, confirmed.size) }.orEmpty()
        val lostHere = (confirmed + waiting.keys).filterTo(LinkedHashSet()) { it !in here }
            .takeUnless { unlikely(it.size, confirmed.size + waiting.size) }.orEmpty()
        val stale = known.gone.filter { (id, at) -> id in there && now - at < STALE_MS }

        val addHere = there.filterTo(LinkedHashSet()) { it !in here && it !in lostHere && it !in stale }
        // Taken out and put back while the account still listed it: it is told again.
        val again = stale.keys.filterTo(LinkedHashSet()) { it in here }
        val addThere = here.filterTo(LinkedHashSet()) { it in again || it !in there && it !in lostThere && it !in waiting }
        val removeThere = lostHere.filterTo(LinkedHashSet()) { it in there || it in waiting }
        val both = here.filterTo(LinkedHashSet()) { it in there && it !in again }
        return Plan(
            addHere = addHere,
            removeHere = lostThere.filterTo(LinkedHashSet()) { it in here },
            addThere = addThere,
            removeThere = removeThere,
            // Still to be taken out there: remembered until it is, or it would come back as new.
            base = Baseline(both + removeThere.filter { it in there }, waiting, stale),
        )
    }

    /** What changed here alone, without reading the account: only once there is something to compare with. */
    fun push(was: Baseline, here: Set<String>): Plan {
        val known = was.both + was.sent.keys
        val lost = known.filterTo(LinkedHashSet()) { it !in here }
        return Plan(
            addHere = emptySet(),
            removeHere = emptySet(),
            addThere = here.filterTo(LinkedHashSet()) { it !in known },
            removeThere = if (unlikely(lost.size, known.size)) emptySet() else lost,
            base = was,
        )
    }

    /** [id] was added to the account. */
    fun sent(base: Baseline, id: String, now: Long) = base.copy(sent = base.sent + (id to now), gone = base.gone - id)

    /** [id] was taken out of the account. */
    fun removed(base: Baseline, id: String, now: Long) =
        Baseline(base.both - id, base.sent - id, base.gone + (id to now))

    /**
     * Too much gone at once to have been taken out one by one: a session that reads empty, a library put back from a
     * backup. Taken for a side that has to be filled again, never for one that was emptied.
     */
    fun unlikely(lost: Int, known: Int): Boolean = lost >= 5 && lost == known || lost > 20 && lost * 2 > known

    /** Whether two playlists of the same name are the same one: one is empty, or half of the shorter is in the other. */
    fun sameList(one: Set<String>, other: Set<String>): Boolean {
        val shorter = minOf(one.size, other.size)
        return shorter == 0 || one.count { it in other } * 2 >= shorter
    }
}
