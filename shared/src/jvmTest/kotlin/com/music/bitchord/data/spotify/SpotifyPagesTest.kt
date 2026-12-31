package com.music.bitchord.data.spotify

import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class SpotifyPagesTest {
    private val all = (0 until 1234).toList()

    private fun page(offset: Int, size: Int) = all.drop(offset).take(size).let { Triple(it, all.size, it.size) }

    @Test
    fun aListReadSeveralPagesAtOnceKeepsItsOrder() = runBlocking {
        val grown = mutableListOf<Int>()
        // The later the page, the sooner it answers.
        val read = SpotifyLibrary.readPages(onPage = { grown += it.size }) { offset ->
            Thread.sleep((1300L - offset) / 100)
            page(offset, 100)
        }
        assertEquals(all, read)
        assertEquals(grown.sorted(), grown)
        assertEquals(all.size, grown.last())
    }

    @Test
    fun aPageThatComesShortIsReadOnFromWhereItStopped() = runBlocking {
        val read = SpotifyLibrary.readPages { offset -> page(offset, if (offset == 300) 40 else 100) }
        assertEquals(all, read)
    }

    @Test
    fun anEmptyListIsAskedForOnce() = runBlocking {
        val asked = AtomicInteger()
        val read = SpotifyLibrary.readPages<Int> { asked.incrementAndGet(); Triple(emptyList(), 0, 0) }
        assertEquals(emptyList(), read)
        assertEquals(1, asked.get())
    }
}
