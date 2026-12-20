package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.data.sortedForLibrary
import org.junit.Assert.assertEquals
import org.junit.Test

/** A device folder's date sorts run either way, and an undated file goes last in both. */
class FolderSortDirectionTest {

    private fun song(id: String, added: Long?, modified: Long? = null) = Song(
        videoId = id, title = id, artist = "x", albumName = null, thumbnailUrl = null,
        localDateAddedSeconds = added, localDateModifiedSeconds = modified,
    )

    private val songs = listOf(song("old", 100, 5), song("none", null, null), song("new", 300, 9), song("mid", 200, 7))

    @Test
    fun `date added runs newest first or oldest first`() {
        assertEquals(listOf("new", "mid", "old", "none"), songs.sortedForLibrary(LocalMusicSort.DATE_ADDED).map { it.videoId })
        assertEquals(listOf("old", "mid", "new", "none"), songs.sortedForLibrary(LocalMusicSort.DATE_ADDED_OLDEST).map { it.videoId })
    }

    @Test
    fun `date modified runs newest first or oldest first`() {
        assertEquals(listOf("new", "mid", "old", "none"), songs.sortedForLibrary(LocalMusicSort.DATE_MODIFIED).map { it.videoId })
        assertEquals(listOf("old", "mid", "new", "none"), songs.sortedForLibrary(LocalMusicSort.DATE_MODIFIED_OLDEST).map { it.videoId })
    }
}
