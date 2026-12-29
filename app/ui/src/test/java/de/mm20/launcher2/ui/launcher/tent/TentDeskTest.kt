package de.mm20.launcher2.ui.launcher.tent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TentDeskTest {
    @Test
    fun `only a partly open phone on its side is a tent`() {
        val standing = floatArrayOf(-6.4f, 1.9f, -7.2f)
        assertTrue(isTent(60f, floatArrayOf(-6f, 0.4f, 7f), 411))
        assertFalse("shut", isTent(0f, standing, 411))
        assertFalse("flat open", isTent(180f, standing, 411))
        assertFalse("held upright", isTent(60f, floatArrayOf(0f, 9.5f, 0f), 411))
        assertFalse("no reading yet", isTent(null, null, 411))
    }

    @Test
    fun `with the big screen in use, only the hinge on top makes a tent`() {
        assertTrue(isTent(90f, floatArrayOf(-6.4f, 1.9f, -7.2f), 859))
        assertFalse("a laptop", isTent(90f, floatArrayOf(0f, 0f, 9.8f), 859))
        assertFalse("a laptop held in the hands", isTent(90f, floatArrayOf(-6.9f, 0f, 6.9f), 859))
        assertFalse("read lying down", isTent(90f, floatArrayOf(-3.4f, 0.5f, -9.2f), 859))
    }

    @Test
    fun `finds the shortcut that starts talking`() {
        assertEquals(1, voiceShortcut(listOf("New chat", "Start voice", "Camera")))
        assertEquals(2, voiceShortcut(listOf("New chat", "Start voice", "Duet")))
        assertNull(voiceShortcut(listOf("New chat", "Camera")))
    }
}
