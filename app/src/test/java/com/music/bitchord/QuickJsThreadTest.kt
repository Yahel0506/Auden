package com.music.bitchord

import com.music.bitchord.data.sources.module.QuickJsThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** The QuickJS runtime is not thread-safe: all work must land on one thread, one task at a time. */
class QuickJsThreadTest {
    @Test
    fun `concurrent callers run on one thread and never overlap`() {
        val dispatcher = QuickJsThread.newDispatcher("quickjs-test", 1L shl 20)
        val threads = java.util.Collections.synchronizedSet(mutableSetOf<Thread>())
        val inside = AtomicInteger()
        var overlapped = false
        try {
            runBlocking {
                (1..64).map {
                    async(Dispatchers.Default) {
                        withContext(dispatcher) {
                            threads += Thread.currentThread()
                            if (inside.incrementAndGet() > 1) overlapped = true
                            Thread.sleep(1)
                            inside.decrementAndGet()
                        }
                    }
                }.awaitAll()
            }
        } finally {
            dispatcher.close()
        }
        assertEquals(1, threads.size)
        assertFalse(overlapped)
    }
}
