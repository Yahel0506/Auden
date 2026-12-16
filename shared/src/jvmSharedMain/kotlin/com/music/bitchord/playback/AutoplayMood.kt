package com.music.bitchord.playback

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.WatchChip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Which kind of songs AutoPlay is asked for: YouTube Music's chips over the radio — known songs, popular ones,
 * discoveries, deep cuts, one genre. Nothing selected is the plain radio, songs related to the one playing.
 *
 * One state for the whole process: the queue draws the chips and writes the choice, and the playback service reads
 * it when it tops the queue up and starts over when it changes.
 */
object AutoplayMood {
    private val _chips = MutableStateFlow<List<WatchChip>>(emptyList())
    val chips: StateFlow<List<WatchChip>> = _chips

    private val _selected = MutableStateFlow<String?>(null)

    /** The chosen chip's label, or null for the plain radio. */
    val selected: StateFlow<String?> = _selected

    /** Chooses [label]; choosing the chosen one again puts it back to the plain radio. */
    fun toggle(label: String) {
        _selected.value = if (_selected.value.equals(label, ignoreCase = true)) null else label
    }

    fun clear() {
        _selected.value = null
    }

    private var chipsFor: String? = null

    /** Loads the chips on offer over [videoId]'s radio, once for each song. */
    suspend fun refresh(videoId: String) {
        if (chipsFor == videoId) return
        chipsFor = videoId
        val loaded = YtMusicRepository.radioChips(videoId).getOrNull()
        if (loaded == null) {
            chipsFor = null
            return
        }
        if (loaded.isNotEmpty()) _chips.value = loaded
    }
}
