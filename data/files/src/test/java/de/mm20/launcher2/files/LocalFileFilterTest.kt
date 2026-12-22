package de.mm20.launcher2.files

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileFilterTest {

    private fun junk(name: String, path: String = "Download/") = LocalFileFilter.isJunkFile(name, path)

    @Test
    fun `encrypted backups of any version are junk`() {
        assertTrue(junk("YRFz1FCVywrmzkeGWDrKCEcrwME6kz.crypt14"))
        assertTrue(junk("backup.crypt12"))
        assertTrue(junk("backup.crypt15"))
        assertTrue(junk("msgstore-2026-12-17.1.db.crypt14"))
        assertTrue(junk("MSGSTORE.DB.CRYPT14"))
    }

    @Test
    fun `databases, journals, temporary and partial files are junk`() {
        listOf(
            "contacts.db", "contacts.db-wal", "contacts.db-shm", "contacts.db-journal",
            "wa.db", "wa.db-wal", "notes.tmp", "notes.temp", "notes.bak", "video.exo", "crash.log",
            "page.cache", "movie.mkv.part", "report.pdf.crdownload", "x.thumbdata3", "x.thumbdata5",
        ).forEach { assertTrue(it, junk(it)) }
    }

    @Test
    fun `hidden and trashed files are junk`() {
        assertTrue(junk(".nomedia"))
        assertTrue(junk("album.nomedia"))
        assertTrue(junk(".trashed-123.jpg"))
        assertTrue(junk(".trashed-1790000000-Screenshot_2026.png", "Pictures/Screenshots/"))
        assertTrue(junk(".hidden.pdf"))
        assertTrue(junk(""))
    }

    @Test
    fun `files inside backup, private and cache folders are junk whatever they are called`() {
        assertTrue(junk("photo.jpg", "Android/media/com.whatsapp/WhatsApp/Databases/"))
        assertTrue(junk("photo.jpg", "WhatsApp/Databases"))
        assertTrue(junk("chat.zip", "/storage/emulated/0/WhatsApp/Backups/chat.zip"))
        assertTrue(junk("data.txt", "/storage/emulated/0/Android/data/com.example/files/data.txt"))
        assertTrue(junk("main.obb", "Android/obb/com.example/"))
        assertTrue(junk("1.jpg", "DCIM/.thumbnails/"))
        assertTrue(junk("tile.png", "/sdcard/Maps/cache/tile.png"))
        assertTrue(junk("photo.jpg", "Android\\data\\com.example"))
        // Samsung SmartCapture / Gallery recycle bin keeps deleted screenshots under Android/.Trash/.../.!%#@$/
        assertTrue(
            junk(
                "Screenshot_20261219_131927_T3 Code Preview.jpg",
                "Android/.Trash/com.samsung.android.app.smartcapture/uuid/1797667185775/storage/emulated/0/DCIM/Screenshots/.!%#@$/",
            )
        )
        assertTrue(
            junk(
                "Screenshot_20261219_131927.jpg",
                "/storage/emulated/0/Android/.Trash/com.samsung.android.app.smartcapture/uuid/123/DCIM/Screenshots/.!%#@$/Screenshot_20261219_131927.jpg",
            )
        )
        assertTrue(junk("status.jpg", "Android/media/com.whatsapp/WhatsApp/Media/.Statuses/"))
    }

    @Test
    fun `foreign user emulated storage paths (Dual Messenger) are rejected`() {
        val root = "/storage/emulated/0"
        assertTrue(
            LocalFileFilter.isForeignUserStorage(
                "/storage/emulated/95/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20261221-WA0010.jpg",
                root,
            )
        )
        assertFalse(
            LocalFileFilter.isForeignUserStorage(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20261222-WA0022.jpeg",
                root,
            )
        )
        assertFalse(LocalFileFilter.isForeignUserStorage(null, root))
    }

    @Test
    fun `real files are kept`() {
        assertFalse(junk("Screenshot_20261217_085300.png", "Pictures/Screenshots/"))
        assertFalse(junk("IMG_4411.jpg", "DCIM/Camera/"))
        assertFalse(junk("Boarding pass.pdf"))
        assertFalse(junk("Q3 Invoice.docx", "Documents/"))
        assertFalse(junk("backup.zip"))
        assertFalse(junk("app-release.apk"))
        // A name that only contains a junk word is not junk.
        assertFalse(junk("database design.pdf"))
        assertFalse(junk("cache notes.txt", "Documents/"))
        assertFalse(junk("photo.jpg", "Pictures/WhatsApp/"))
    }

    @Test
    fun `the recent strip leaves out installers and junk, and keeps screenshots and documents`() {
        fun recent(name: String, mime: String?, path: String = "Download/") =
            LocalFileFilter.isRecentFile(name, mime, path)

        assertFalse(recent("app-default-release.apk", "application/vnd.android.package-archive"))
        assertFalse(recent("T3-Code-Fork.apk", "application/octet-stream"))
        assertFalse(recent("T3-Code-Fork.APK", null))
        assertFalse(recent("msgstore.db.crypt14", "application/octet-stream", "WhatsApp/Databases/"))
        assertFalse(recent(".trashed-123.jpg", "image/jpeg", "DCIM/Camera/"))

        assertTrue(recent("Screenshot_20261217_085300.png", "image/png", "Pictures/Screenshots/"))
        assertTrue(recent("IMG_4411.jpg", "image/jpeg", "DCIM/Camera/"))
        assertTrue(recent("Boarding pass.pdf", "application/pdf"))
        assertTrue(recent("Q3 Invoice.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertTrue(recent("backup.zip", "application/zip"))
    }
}
