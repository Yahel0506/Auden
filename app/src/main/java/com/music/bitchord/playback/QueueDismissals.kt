package com.music.bitchord.playback

import com.music.bitchord.data.model.Song

/**
 * The songs the listener took out of the queue that is playing, which AutoPlay does not suggest back into it.
 *
 * Without this a removal shortens AutoPlay's tail, the tail is topped up at once, and the station hands back the
 * song that was just removed. The list lasts as long as the queue does: starting another one clears it, and it is
 * written down because the queue itself outlives the process.
 */
object QueueDismissals {

    private const val LIMIT = 300
    private const val FIELD = '\u001F'
    private const val ROW = '\u001E'

    private val songs = mutableListOf<Song>()
    private var save: (String) -> Unit = {}

    /** [saved] is what the last [save] wrote, or null for none. */
    fun attach(saved: String?, save: (String) -> Unit) {
        this.save = save
        songs.clear()
        saved?.split(ROW)?.forEach { row ->
            val fields = row.split(FIELD)
            if (fields.size == 3) songs += Song(fields[0], fields[1], fields[2], null)
        }
    }

    fun add(removed: List<Song>) {
        if (removed.isEmpty()) return
        songs += removed
        while (songs.size > LIMIT) songs.removeAt(0)
        write()
    }

    /** An undone removal: these are wanted after all. */
    fun restore(undone: List<Song>) {
        val ids = undone.mapTo(HashSet()) { it.videoId }
        if (songs.removeAll { it.videoId in ids }) write()
    }

    fun clear() {
        if (songs.isEmpty()) return
        songs.clear()
        write()
    }

    fun all(): List<Song> = songs.toList()

    /** [candidates] without any recording that was taken out, under this id or another cut's. */
    fun without(candidates: List<Song>): List<Song> =
        candidates.filterNot { song -> songs.any { QueueBuilder.isSameRecording(it, song) } }

    private fun write() = save(
        songs.joinToString(ROW.toString()) { "${it.videoId}$FIELD${it.title}$FIELD${it.artist}" },
    )
}
