package dev.auden.metadata

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverSearchTest {
    @Test
    fun `each cover is offered once, in the order found, and video stills are not covers`() {
        val found = listOf(
            "https://lh3.googleusercontent.com/a=w60-h60-l90-rj",
            null,
            "https://i.ytimg.com/vi/abc/hqdefault.jpg",
            "",
            "https://lh3.googleusercontent.com/b=w60-h60-l90-rj",
            "https://lh3.googleusercontent.com/a=w120-h120-l90-rj",
        )
        assertEquals(listOf(found[0], found[4]), distinctCovers(found))
    }
}
