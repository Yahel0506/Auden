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

    /**
     * Set while another device may be the one playing: it is asked first with the choice (null, the plain radio), and
     * answers true when that device takes it. The queue is then that device's to change.
     */
    var elsewhere: ((String?) -> Boolean)? = null

    /** This device's own chips and choice, kept aside while the ones shown are another device's. */
    private class Own(val chips: List<MoodChip>, val selected: String?)
    private var own: Own? = null

    /** Shows another device's chips, choice and loading in place of this one's, until [endMirror]. */
    fun mirror(chips: List<MoodChip>, selected: String?, loading: Boolean) {
        if (own == null) own = Own(_chips.value, _selected.value)
        _chips.value = chips
        _selected.value = selected
        _loading.value = loading
    }

    /** Back to this device's own chips. The kind that was chosen stays chosen when they have it too. */
    fun endMirror() {
        val kept = own ?: return
        own = null
        _loading.value = false
        if (kept.chips.isNotEmpty()) setChips(kept.chips)
    }

    fun setChips(chips: List<MoodChip>) {
        own?.let {
            own = Own(chips, it.selected)
            return
        }
        _chips.value = chips
        // A genre the listener no longer has is no longer chosen.
        val chosen = _selected.value
        if (chosen != null && chips.none { it.id == chosen }) _selected.value = null
    }

    /** Chooses [id]; choosing the chosen one again puts it back to the plain radio. */
    fun toggle(id: String) = choose(if (_selected.value == id) null else id)

    /** Chooses the chip [id], or the plain radio with null. */
    fun choose(id: String?) {
        if (id == _selected.value || elsewhere?.invoke(id) == true) return
        // The queue is emptied of the old kind at once: its room is held from this very frame.
        _loading.value = true
        _selected.value = id
    }
}
