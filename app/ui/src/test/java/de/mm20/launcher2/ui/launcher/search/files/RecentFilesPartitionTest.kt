package de.mm20.launcher2.ui.launcher.search.files

import de.mm20.launcher2.ui.launcher.search.command.RecentMediaKind
import de.mm20.launcher2.ui.launcher.search.command.classifyRecentMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentFilesPartitionTest {

    private data class StubMedia(
        val id: Long,
        val name: String,
        val mime: String,
        val folder: String = "Files",
        val filePath: String? = null,
    ) {
        val kind: RecentMediaKind get() = classifyRecentMedia(mime, name, folder, filePath)
    }

    @Test
    fun partitionsIntoScreenshotsImagesAndFiles() {
        val items = listOf(
            StubMedia(1, "Screenshot_20261219.jpg", "image/jpeg", folder = "Screenshots"),
            StubMedia(2, "IMG_20261219.jpg", "image/jpeg", folder = "Camera"),
            StubMedia(3, "invoice.pdf", "application/pdf", folder = "Download"),
            StubMedia(
                4,
                "20261219_crop.png",
                "image/png",
                folder = "Custom",
                filePath = "/storage/emulated/0/DCIM/Screenshots/20261219_crop.png",
            ),
            StubMedia(5, "notes.txt", "text/plain", folder = "Documents"),
            StubMedia(6, "photo.webp", "image/webp", folder = "WhatsApp Images"),
        )

        val buckets = partitionRecentByKind(items, maxPerBucket = 8) { it.kind }

        assertEquals(listOf(1L, 4L), buckets.screenshots.map { it.id })
        assertEquals(listOf(2L, 6L), buckets.images.map { it.id })
        assertEquals(listOf(3L, 5L), buckets.files.map { it.id })
        assertFalse(buckets.isEmpty)
    }

    @Test
    fun enforcesPerBucketCapIndependently() {
        val items = buildList {
            for (i in 1L..12L) add(StubMedia(i, "Screenshot_$i.png", "image/png", folder = "Screenshots"))
            add(StubMedia(100L, "report.pdf", "application/pdf", folder = "Download"))
        }

        val buckets = partitionRecentByKind(items, maxPerBucket = 4) { it.kind }

        assertEquals(4, buckets.screenshots.size)
        assertTrue(buckets.images.isEmpty())
        assertEquals(listOf(100L), buckets.files.map { it.id })
    }
}
