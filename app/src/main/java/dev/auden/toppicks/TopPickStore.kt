package dev.auden.toppicks

import android.content.Context
import com.music.bitchord.data.model.TopPickKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What is remembered about the downloaded Top picks beyond their download records: which files the sync brought, and
 * how each pick's edition looked. A pick is downloaded while it has a record in `Downloads.collections`.
 *
 * Losing this file only ever makes the sync delete less: with nothing [brought], nothing is removed.
 */
object TopPickStore {
    @Serializable
    data class Pick(
        val kind: TopPickKind,
        val title: String = "",
        val subtitle: String = "",
        val images: List<String> = emptyList(),
        /** The day of the edition downloaded, `2026-11-20`. */
        val day: String = "",
        val got: Set<String> = emptySet(),
    )

    @Serializable
    data class State(val brought: Set<String> = emptySet(), val picks: Map<String, Pick> = emptyMap())

    private val json = Json { ignoreUnknownKeys = true }
    private var file: File? = null

    @Volatile
    var state = State()
        private set

    fun init(context: Context) = load(File(context.filesDir, "top_pick_downloads.json"))

    @Synchronized
    internal fun load(from: File) {
        file = from
        state = runCatching { json.decodeFromString<State>(from.readText()) }.getOrDefault(State())
    }

    @Synchronized
    private fun change(edit: (State) -> State) {
        val next = edit(state)
        if (next == state) return
        state = next
        val target = file ?: return
        runCatching {
            val temp = File(target.path + ".tmp")
            temp.writeText(json.encodeToString(next))
            if (!temp.renameTo(target)) target.writeText(json.encodeToString(next))
        }
    }

    /** The sync is about to fetch [ids]: said before the fetch, so that one cut short leaves no file unaccounted for. */
    fun bring(ids: Collection<String>) = change { it.copy(brought = it.brought + ids) }

    /**
     * The listener asked for [ids] by some other route, or their files are gone: they stop being the sync's. [saved]
     * names every download's file, so the other id of the same file goes with them.
     */
    fun claim(ids: Collection<String>, saved: Map<String, String> = emptyMap()) {
        if (state.brought.isEmpty()) return
        val asked = ids.toHashSet()
        val files = asked.mapNotNullTo(HashSet()) { saved[it] }
        change { s -> s.copy(brought = s.brought.filterTo(HashSet()) { it !in asked && saved[it] !in files }) }
    }

    fun put(id: String, pick: Pick) = change { it.copy(picks = it.picks + (id to pick)) }

    fun update(id: String, edit: (Pick) -> Pick) = change { s ->
        val pick = s.picks[id] ?: return@change s
        s.copy(picks = s.picks + (id to edit(pick)))
    }

    fun drop(id: String) = change { it.copy(picks = it.picks - id) }

    fun clear() = change { State() }
}
