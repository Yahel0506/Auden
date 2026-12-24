package dev.auden.connect.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkTextTest {
    @Test
    fun aLinkAddressGivesItsCode() {
        assertEquals("ABCD2345", codeFromAddress("auden://link/ABCD2345"))
        assertEquals("ABCD2345", codeFromAddress("AUDEN://LINK/abcd2345"))
    }

    @Test
    fun anythingElseIsNotOne() {
        assertNull(codeFromAddress("ABCD2345"))
        assertNull(codeFromAddress("https://example.com/link/ABCD2345"))
        assertNull(codeFromAddress("bitchord://party/ABCD2345"))
        assertNull(codeFromAddress("auden://link/"))
    }

    @Test
    fun typingKeepsWhatCanBeInACode() {
        assertEquals("AB01", typedCode("ab-o l"))
        assertEquals("ABCD2345", typedCode("abcd 2345"))
        assertEquals("", typedCode("u!"))
    }
}
