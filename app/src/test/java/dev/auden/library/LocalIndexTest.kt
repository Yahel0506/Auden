package dev.auden.library

import dev.auden.library.db.LocalRef
import dev.auden.library.db.TrackEntity
import dev.auden.library.db.TrackOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalIndexTest {
    private fun ref(uri: String, title: String = "t", origin: String = TrackOrigin.LOCAL) =
        LocalRef(id = uri.hashCode().toLong(), localUri = uri, modifiedAt = 1, sizeBytes = 1, videoId = null, path = "/p", title = title, artist = "a", origin = origin)

    @Test
    fun aFileLeftOutIsNotTakenForDeleted() {
        val known = listOf(ref("content://shown"), ref("content://left"), ref("content://deleted"))
        val gone = LibraryIndexer.unlisted(known, listed = setOf("content://shown"), leftOut = setOf("content://left"))
        assertEquals(listOf("content://deleted"), gone.map { it.localUri })
    }

    @Test
    fun aFileReadUnderNewRulesIsStoredAgainButADownloadKeepsItsCatalogueNames() {
        val scanned = TrackEntity(localUri = "content://a", title = "Title", artist = "a", origin = TrackOrigin.LOCAL)
        assertTrue(LibraryIndexer.readDifferently(ref("content://a", "Artist - Title"), scanned))
        assertFalse(LibraryIndexer.readDifferently(ref("content://a", "Title"), scanned))
        assertFalse(LibraryIndexer.readDifferently(ref("content://a", "Other", TrackOrigin.DOWNLOAD), scanned))
    }
}
