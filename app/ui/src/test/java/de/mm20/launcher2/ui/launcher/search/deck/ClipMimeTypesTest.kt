package de.mm20.launcher2.ui.launcher.search.deck

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipMimeTypesTest {

    @Test
    fun plainAndStyledTextCanBePasted() {
        assertTrue(hasPasteableText(listOf("text/plain")))
        assertTrue(hasPasteableText(listOf("text/html", "text/plain")))
        assertTrue(hasPasteableText(listOf("TEXT/PLAIN")))
    }

    @Test
    fun aCopiedPictureIsNotText() {
        // What ClipData.newUri builds for a screenshot: its own type, plus text/uri-list.
        assertFalse(hasPasteableText(listOf("image/png", "text/uri-list")))
        assertFalse(hasPasteableText(listOf("text/uri-list")))
        assertFalse(hasPasteableText(listOf("application/pdf", "Text/URI-List")))
    }

    @Test
    fun aCopiedIntentIsNotText() {
        assertFalse(hasPasteableText(listOf("text/vnd.android.intent")))
    }

    @Test
    fun aLinkCopiedAsBothUriAndTextCanBePasted() {
        assertTrue(hasPasteableText(listOf("text/uri-list", "text/plain")))
    }

    @Test
    fun clipsWithoutAnyTextTypeCannotBePasted() {
        assertFalse(hasPasteableText(emptyList()))
        assertFalse(hasPasteableText(listOf("image/jpeg", "application/octet-stream")))
    }
}
