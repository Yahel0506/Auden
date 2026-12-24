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
}
