package de.mm20.launcher2.ui.launcher.tent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TentDeskTest {
    @Test
    fun `only a partly open phone on its side, on the cover screen, is a tent`() {
        assertTrue(isTent(60f, 0.4f, 411))
        assertFalse("shut", isTent(0f, 0.4f, 411))
        assertFalse("flat open", isTent(180f, 0.4f, 411))
        assertFalse("held upright", isTent(60f, 9.5f, 411))
        assertFalse("inner screen in use", isTent(60f, 0.4f, 700))
        assertFalse("no reading yet", isTent(null, null, 411))
    }

    @Test
    fun `finds the shortcut that starts talking`() {
        assertEquals(1, voiceShortcut(listOf("New chat", "Start voice", "Camera")))
        assertEquals(2, voiceShortcut(listOf("New chat", "Start voice", "Duet")))
        assertNull(voiceShortcut(listOf("New chat", "Camera")))
    }
}
