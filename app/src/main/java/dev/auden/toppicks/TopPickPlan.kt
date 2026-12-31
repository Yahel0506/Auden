package dev.auden.toppicks

/**
 * What keeping a downloaded Top pick up to date asks of the device. Pure, because a wrong answer here deletes the
 * listener's music: everything it decides from is handed in.
 *
 * A downloaded file stays while anything holds it. Only what the sync itself brought ([brought]) can ever be removed;
 * a download the listener asked for, by any route, is taken out of [brought] when they ask (see [TopPickStore.claim]).
 */
data class TopPickPlan(
    /** The songs the pick is made of from now on, in order. */
    val edition: List<String>,
    /** The songs of the edition to fetch. */
    val download: List<String>,
    /** The files to delete, one id each. */
    val remove: List<String>,
    /** The songs of the edition that have been on the device for it: one deleted since is not fetched again. */
    val got: Set<String>,
)

/**
 * The plan for one pick.
 *
 * [previous] is the edition downloaded now and [fresh] today's; null or empty means today's is not known (the build
 * failed, or the list does not exist today), and then nothing is removed. [otherLists] are the songs of every other
 * downloaded list, the other Top picks among them; [liked] the keys (id or file) of the favourites; [saved] every
 * download, id to file. [playing] are songs on the player now, which wait for a later run. With [connected] false
 * (offline, or the Local profile) nothing is fetched or removed and the edition stands.
 */
fun planTopPickSync(
    previous: List<String>,
    fresh: List<String>?,
    otherLists: Collection<Collection<String>>,
    liked: Set<String>,
    brought: Set<String>,
    saved: Map<String, String>,
    got: Set<String> = emptySet(),
    playing: Set<String> = emptySet(),
    connected: Boolean = true,
): TopPickPlan {
    if (!connected) return TopPickPlan(previous, emptyList(), emptyList(), got)
    val known = !fresh.isNullOrEmpty()
    val edition = if (known) fresh.distinct() else previous
    val had = edition.filterTo(HashSet()) { it in got || it in saved }
    val remove = if (known) unneededDownloads(brought, saved, otherLists + listOf(edition), liked, playing) else emptyList()
    return TopPickPlan(edition, edition.filter { it !in saved && it !in had }, remove, had)
}

/**
 * The files the sync brought that nothing holds any more: in no list of [lists], not liked and not playing. One file
 * can answer to two ids (a music video and its catalogue track), so it is held if either name of it is.
 */
fun unneededDownloads(
    brought: Set<String>,
    saved: Map<String, String>,
    lists: Collection<Collection<String>>,
    liked: Set<String>,
    playing: Set<String>,
): List<String> {
    val held = HashSet<String>()
    lists.forEach { held.addAll(it) }
    held.addAll(liked)
    held.addAll(playing)
    // Favourites and the player may name a song by its file rather than by its id.
    val heldFiles = held.mapNotNullTo(HashSet()) { saved[it] }.apply { addAll(held) }
    val seen = HashSet<String>()
    return brought.filter { id ->
        val file = saved[id] ?: return@filter false
        id !in held && file !in heldFiles && seen.add(file)
    }
}
