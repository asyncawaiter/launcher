package de.mm20.launcher2.ui.launcher.search.files

import android.view.View
import de.mm20.launcher2.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileDragAndDropTest {

    @Test
    fun dragFlagsGrantGlobalReadOnly() {
        val flags = FileDragAndDrop.DRAG_FLAGS
        assertNotEquals(0, flags and View.DRAG_FLAG_GLOBAL)
        assertNotEquals(0, flags and View.DRAG_FLAG_GLOBAL_URI_READ)
        assertEquals(0, flags and View.DRAG_FLAG_GLOBAL_URI_WRITE)
    }

    @Test
    fun resolveMimeTypePrefersSpecificProviderMime() {
        assertEquals(
            "image/png",
            FileDragAndDrop.resolveMimeType(
                providerMime = "image/png",
                knownMime = "image/*",
                fileName = "screenshot.png",
            ),
        )
    }

    @Test
    fun resolveMimeTypeSkipsGenericProviderMimeAndUsesKnownMime() {
        assertEquals(
            "application/pdf",
            FileDragAndDrop.resolveMimeType(
                providerMime = "application/octet-stream",
                knownMime = "application/pdf",
                fileName = "invoice",
            ),
        )
        assertEquals(
            "image/jpeg",
            FileDragAndDrop.resolveMimeType(
                providerMime = "*/*",
                knownMime = "image/jpeg",
                fileName = "photo",
            ),
        )
    }

    @Test
    fun resolveMimeTypeFallsBackToExtensionTable() {
        assertEquals(
            "application/pdf",
            FileDragAndDrop.resolveMimeType(null, "", "Q4-Report.PDF"),
        )
        assertEquals(
            "image/webp",
            FileDragAndDrop.resolveMimeType("application/octet-stream", "*/*", "sticker.webp"),
        )
        assertEquals(
            "application/zip",
            FileDragAndDrop.resolveMimeType(null, "application/octet-stream", "logs.zip"),
        )
        assertEquals(
            "application/octet-stream",
            FileDragAndDrop.resolveMimeType(null, "", "README"),
        )
    }

    @Test
    fun canDragLocalFileRejectsDirectoriesAndCloudItems() {
        assertTrue(FileDragAndDrop.canDragLocalFile("/storage/emulated/0/Download/a.pdf", isDirectory = false))
        assertFalse(FileDragAndDrop.canDragLocalFile("/storage/emulated/0/Download", isDirectory = true))
        assertFalse(FileDragAndDrop.canDragLocalFile(null, isDirectory = false))
        assertFalse(FileDragAndDrop.canDragLocalFile("   ", isDirectory = false))
    }

    @Test
    fun iconForMimeMatchesFileCategory() {
        assertEquals(R.drawable.photo_24px, FileDragAndDrop.iconForMime("image/png"))
        assertEquals(R.drawable.docs_24px, FileDragAndDrop.iconForMime("application/pdf"))
        assertEquals(R.drawable.android_24px, FileDragAndDrop.iconForMime("application/vnd.android.package-archive"))
        assertEquals(R.drawable.folder_zip_24px, FileDragAndDrop.iconForMime("application/zip"))
        assertEquals(R.drawable.description_24px, FileDragAndDrop.iconForMime("text/plain"))
    }
}
