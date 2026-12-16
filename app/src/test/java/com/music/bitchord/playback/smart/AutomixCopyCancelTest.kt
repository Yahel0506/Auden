package com.music.bitchord.playback.smart

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream

class AutomixCopyCancelTest {
    @Test
    fun copiesEverythingWhenNotCancelled() = runBlocking {
        val data = ByteArray(200_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        var seen = 0L
        val copied = copyChecked(data.inputStream(), out) { _, n -> seen += n }
        assertEquals(data.size.toLong(), copied)
        assertEquals(data.size.toLong(), seen)
        assertTrue(data.contentEquals(out.toByteArray()))
    }

    @Test
    fun theCallIsCancelledEvenWhenTheJobIsCancelledBeforeItStarts() = runBlocking {
        var cancelled = 0
        var ran = false
        val job = launch(Dispatchers.IO) {
            currentCoroutineContext().job.cancel()
            cancellingWith({ cancelled++ }) { ran = true }
        }
        job.join()
        assertEquals(1, cancelled)
        assertTrue(!ran)
    }

    @Test
    fun stopsAtTheNextChunkOnceCancelledAndKeepsWhatWasWritten() = runBlocking {
        val firstChunk = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val endless = object : InputStream() {
            override fun read() = 1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                java.util.Arrays.fill(b, off, off + len, 1)
                return len
            }
        }
        val out = ByteArrayOutputStream()
        val job = async(Dispatchers.IO) {
            copyChecked(endless, out) { _, _ ->
                if (!firstChunk.isCompleted) {
                    firstChunk.complete(Unit)
                    // Blocks like a slow read until the test has cancelled.
                    runBlocking { release.await() }
                }
            }
        }
        firstChunk.await()
        job.cancel()
        release.complete(Unit)
        var cancelled = false
        try { job.await() } catch (e: CancellationException) { cancelled = true }
        job.cancelAndJoin()
        assertTrue(cancelled)
        // The chunk in hand was written, and nothing after the cancel: the .part file is left as it is.
        assertEquals(64 * 1024, out.size())
    }
}
