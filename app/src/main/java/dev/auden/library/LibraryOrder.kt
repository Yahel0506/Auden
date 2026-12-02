package dev.auden.library

import com.music.bitchord.data.model.ShelfItem

/**
 * The order of the Library: every section runs from the newest to the oldest, by when a list was added or last
 * changed ([ShelfItem.addedAt]), and "Recents" mixes what was played with what was saved, by the date of whichever
 * happened last. Pure, so the rules are tested without a phone.
 */
object LibraryOrder {
    /**
     * For a system list that always stands first in its section (the likes, "Mis favoritas"): it changes with every
     * tap on a heart, so no one date would be right for it.
     */
    const val ALWAYS_FIRST = Long.MAX_VALUE

    /**
     * [items] newest first. Items with no date ([ShelfItem.addedAt] 0) keep their relative order after every dated
     * one, and so do items with the same date.
     */
    fun newestFirst(items: List<ShelfItem>): List<ShelfItem> = items.sortedByDescending { it.addedAt }

    /**
     * The "Recents" row: the [played] sources (most recent first, as the player keeps them; [ShelfItem.addedAt] is
     * when each was last played, 0 for one remembered before dates were kept) and the [saved] lists and artists
     * (dated by when they were saved), merged newest first. A list that is both is shown once, under the later date
     * and with its played entry's cover. Entries with no date stay after every dated one, in the player's order.
     */
    fun recents(played: List<ShelfItem>, saved: List<ShelfItem>, limit: Int): List<ShelfItem> {
        val byId = LinkedHashMap<String, ShelfItem>()
        fun key(item: ShelfItem) = item.browseId ?: item.videoId ?: item.title
        (played + saved).forEach { item ->
            val key = key(item)
            val have = byId[key]
            byId[key] = when {
                have == null -> item
                item.addedAt > have.addedAt -> item.copy(thumbnailUrl = item.thumbnailUrl ?: have.thumbnailUrl)
                else -> have.copy(thumbnailUrl = have.thumbnailUrl ?: item.thumbnailUrl)
            }
        }
        // Stable: undated plays keep the order the player gave them.
        return byId.values.sortedByDescending { it.addedAt }.take(limit)
    }
}
