package dev.auden.ytmusic

import org.junit.Assert.assertEquals
import org.junit.Test

class YtMusicTest {
    @Test
    fun `kept listens come back as they were`() {
        val listens = listOf(KeptListen("a_-45678901", 31), KeptListen("bbbbbbbbbbb", 240))
        assertEquals(listens, KeptListen.decode(KeptListen.encode(listens)))
        assertEquals(emptyList<KeptListen>(), KeptListen.decode(null))
        assertEquals(emptyList<KeptListen>(), KeptListen.decode(""))
    }
}
