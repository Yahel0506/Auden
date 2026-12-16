package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One kind of songs AutoPlay can be asked for: a stable [id] and the [label] the listener reads. */
data class MoodChip(val id: String, val label: String)

/**
 * Which kind of songs AutoPlay brings, chosen from the chips over the queue. Nothing chosen is the plain radio:
 * songs related to the one playing.
 *
 * One state for the process: the queue draws the chips and writes the choice; the playback service reads it
 * when it tops the queue up and starts over when it changes. The chips and the songs behind them come from
 * Auden's own engine (the app registers [provider] and fills [chips]) out of the listener's local data.
 */
object AutoplayMood {
    private val _chips = MutableStateFlow<List<MoodChip>>(emptyList())
    val chips: StateFlow<List<MoodChip>> = _chips

    private val _selected = MutableStateFlow<String?>(null)

    /** The chosen chip's id, or null for the plain radio. */
    val selected: StateFlow<String?> = _selected

    private val _loading = MutableStateFlow(false)

    /** True while AutoPlay's songs are being fetched: the queue holds their room with placeholders. */
    val loading: StateFlow<Boolean> = _loading

    fun setLoading(on: Boolean) {
        _loading.value = on
    }

    /** Songs for the chip [chipId], around the song [seed], leaving out [exclude]. */
    var provider: (suspend (chipId: String, seed: Song, exclude: List<Song>, limit: Int) -> List<Song>)? = null

    fun setChips(chips: List<MoodChip>) {
        _chips.value = chips
        // A genre the listener no longer has is no longer chosen.
        val chosen = _selected.value
        if (chosen != null && chips.none { it.id == chosen }) _selected.value = null
    }

    /** Chooses [id]; choosing the chosen one again puts it back to the plain radio. */
    fun toggle(id: String) {
        // The queue is emptied of the old kind at once: its room is held from this very frame.
        _loading.value = true
        _selected.value = if (_selected.value == id) null else id
    }
}
