package dev.auden.connect.ui

import dev.auden.connect.link.LinkFailure
import dev.auden.connect.link.LinkResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSessionTest {
    private val tried = mutableListOf<String>()
    private var answer = CompletableDeferred<LinkResult>()
    private val session = LinkSession(CoroutineScope(Dispatchers.Unconfined)) {
        tried += it
        answer.await()
    }

    @Test
    fun aLinkFromOutsideOnlyAsks() {
        session.open("ABCD2345")
        assertEquals(LinkStep.Confirm("ABCD2345"), session.state?.step)
        assertTrue(tried.isEmpty())
        session.confirm()
        assertEquals(listOf("ABCD2345"), tried)
    }

    @Test
    fun oneAttemptAtATimeAndARefusedQrIsNotTriedAgain() {
        session.open()
        session.scanned("auden://link/ABCD2345")
        session.scanned("auden://link/WXYZ2345")
        assertEquals(listOf("ABCD2345"), tried)
        answer.complete(LinkResult.Failed(LinkFailure.NOT_FOUND))
        session.retry()
        session.scanned("auden://link/ABCD2345")
        assertEquals(listOf("ABCD2345"), tried)
        assertEquals(LinkStep.Entry, session.state?.step)
    }

    @Test
    fun aLostConnectionTriesTheSameCodeAgain() {
        session.open("ABCD2345")
        session.confirm()
        answer.complete(LinkResult.Failed(LinkFailure.OFFLINE))
        answer = CompletableDeferred()
        session.retry()
        assertEquals(listOf("ABCD2345", "ABCD2345"), tried)
    }

    @Test
    fun leavingDropsTheAttempt() {
        session.open()
        session.scanned("auden://link/ABCD2345")
        session.close()
        answer.complete(LinkResult.Linked("Desk"))
        assertNull(session.state)
    }

    @Test
    fun showingACode_andGoingToScanInstead() {
        var tell: (String?) -> Unit = {}
        val read = CompletableDeferred<LinkResult>()
        val session = LinkSession(CoroutineScope(Dispatchers.Unconfined), { tell = it; read.await() }) { LinkResult.Linked("no") }
        session.open()
        session.showHere()
        assertNull(session.state?.shownCode)
        tell("ABCD2345")
        assertEquals("ABCD2345", session.state?.shownCode)
        // The camera is not on, whatever is said it read.
        session.scanned("auden://link/WXYZ2345")
        assertEquals(LinkStep.Entry, session.state?.step)
        session.scanInstead()
        tell("WXYZ2345")
        assertEquals(false, session.state?.showing)
        assertNull(session.state?.shownCode?.takeIf { it == "WXYZ2345" })
        session.showHere()
        read.complete(LinkResult.Linked("Tab"))
        assertEquals(LinkStep.Linked("Tab"), session.state?.step)
    }

    @Test
    fun theQrShownIsReadBack() {
        val modules = qrOf(linkAddress("ABCD2345"))
        val scale = 6
        val side = (modules.width + 8) * scale
        val pixels = IntArray(side * side) { i ->
            val x = i % side / scale - 4
            val y = i / side / scale - 4
            val dark = x in 0 until modules.width && y in 0 until modules.height && modules.get(x, y)
            if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val image = com.google.zxing.BinaryBitmap(
            com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(side, side, pixels)),
        )
        assertEquals("auden://link/ABCD2345", com.google.zxing.qrcode.QRCodeReader().decode(image).text)
    }
}
