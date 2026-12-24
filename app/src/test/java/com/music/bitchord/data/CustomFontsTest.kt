package com.music.bitchord.data

import com.music.bitchord.data.settings.CustomFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CustomFontsTest {

    private fun file(vararg bytes: Int) = File.createTempFile("font", null).apply {
        deleteOnExit()
        writeBytes(ByteArray(bytes.size) { bytes[it].toByte() })
    }

    @Test
    fun aFontIsKnownByItsFirstBytes() {
        assertEquals("ttf", CustomFonts.extensionOf(file(0, 1, 0, 0)))
        assertEquals("otf", CustomFonts.extensionOf(file(0x4F, 0x54, 0x54, 0x4F)))
        assertEquals(null, CustomFonts.extensionOf(file(0x89, 0x50, 0x4E, 0x47)))
        assertEquals(null, CustomFonts.extensionOf(file()))
    }

    @Test
    fun aVariableFontIsTheOneWithAnFvarTable() {
        assertTrue(CustomFonts.isVariable(File("src/main/res/font/outfit.ttf")))
        assertFalse(CustomFonts.isVariable(File("src/main/res/font/inter_regular.ttf")))
    }

    @Test
    fun aShownNameBecomesASafeFileName() {
        assertEquals("Mi fuente_2", CustomFonts.fileName("../Mi fuente_2!"))
        assertEquals("Font", CustomFonts.fileName("///"))
    }
}
