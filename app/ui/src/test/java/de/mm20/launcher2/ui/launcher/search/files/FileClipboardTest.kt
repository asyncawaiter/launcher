package de.mm20.launcher2.ui.launcher.search.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileClipboardTest {

    private val root = "/storage/emulated/0"
    private val screenshot = "/storage/emulated/0/Pictures/Screenshots/Screenshot_1.png"

    @Test
    fun theMediaStoresOwnPathIsUsedWhenItIsAFile() {
        val path = FileClipboard.localPath(
            data = "/storage/1234-5678/DCIM/Camera/IMG_1.jpg",
            storageRoot = root,
            relativePath = "DCIM/Camera/",
            name = "IMG_1.jpg",
            isFile = { true },
        )
        assertEquals("/storage/1234-5678/DCIM/Camera/IMG_1.jpg", path)
    }

    @Test
    fun theFolderAndNameAreUsedWhenThereIsNoPathOfItsOwn() {
        for (data in listOf(null, "", "  ")) {
            val path = FileClipboard.localPath(
                data = data,
                storageRoot = root,
                relativePath = "Pictures/Screenshots/",
                name = "Screenshot_1.png",
                isFile = { it == screenshot },
            )
            assertEquals(screenshot, path)
        }
    }

    @Test
    fun theFolderAndNameAreUsedWhenTheOwnPathIsStale() {
        val path = FileClipboard.localPath(
            data = "/storage/emulated/0/Pictures/.pending-Screenshot_1.png",
            storageRoot = root,
            relativePath = "Pictures/Screenshots",
            name = "Screenshot_1.png",
            isFile = { it == screenshot },
        )
        assertEquals(screenshot, path)
    }

    @Test
    fun aFileInTheRootOfStorageHasNoFolder() {
        val path = FileClipboard.localPath(
            data = null,
            storageRoot = root,
            relativePath = "",
            name = "notes.txt",
            isFile = { it == "/storage/emulated/0/notes.txt" },
        )
        assertEquals("/storage/emulated/0/notes.txt", path)
    }

    @Test
    fun nothingIsReturnedForWhatIsNotAFileOnDisk() {
        assertNull(
            FileClipboard.localPath(
                data = "/storage/emulated/0/Download/gone.pdf",
                storageRoot = root,
                relativePath = "Download/",
                name = "gone.pdf",
                isFile = { false },
            )
        )
        assertNull(FileClipboard.localPath(null, root, "Download/", "", isFile = { true }))
    }
}
