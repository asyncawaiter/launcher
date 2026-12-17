package de.mm20.launcher2.files.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileQueryTest {

    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    private fun query(text: String) = LocalFileQuery.parse(text)!!

    @Test
    fun `queries shorter than two characters are not searched`() {
        assertNull(LocalFileQuery.parse(""))
        assertNull(LocalFileQuery.parse(" a "))
        assertEquals(listOf("ss"), query("ss").words)
    }

    @Test
    fun `a short query matches anywhere in the name`() {
        val q = query("inv")
        assertTrue(q.matches("Q3 Invoice.pdf", "application/pdf", "/sdcard/Download/Q3 Invoice.pdf"))
        assertFalse(q.matches("Receipt.pdf", "application/pdf", "/sdcard/Download/Receipt.pdf"))
    }

    @Test
    fun `every word must be in the name, in any order`() {
        val q = query("tax 2025")
        assertTrue(q.matches("2025 income tax.pdf", "application/pdf", "/sdcard/2025 income tax.pdf"))
        assertFalse(q.matches("tax 2024.pdf", "application/pdf", "/sdcard/tax 2024.pdf"))
    }

    @Test
    fun `a type keyword alone means files of that type`() {
        val pdf = query("pdf")
        assertEquals(FileType.Pdf, pdf.type)
        assertTrue(pdf.typeWords.isEmpty())
        assertTrue(pdf.matches("Boarding pass", "application/pdf", "/sdcard/Download/Boarding pass"))
        assertFalse(pdf.matches("notes.txt", "text/plain", "/sdcard/notes.txt"))

        val ss = query("ss")
        assertTrue(ss.matches("IMG_1.png", "image/png", "/sdcard/DCIM/Screenshots/IMG_1.png"))
        assertFalse(ss.matches("IMG_2.jpg", "image/jpeg", "/sdcard/DCIM/Camera/IMG_2.jpg"))
    }

    @Test
    fun `a type keyword narrows the other words`() {
        val q = query("pdf invoice")
        assertTrue(q.matches("Invoice March", "application/pdf", "/sdcard/Invoice March"))
        assertFalse(q.matches("Invoice March.docx", "application/msword", "/sdcard/Invoice March.docx"))
        // The keyword may also simply be part of the name.
        assertTrue(q.matches("invoice pdf export.txt", "text/plain", "/sdcard/invoice pdf export.txt"))
    }

    @Test
    fun `each type keyword finds its files`() {
        fun matches(text: String, mime: String?, path: String) =
            query(text).matches(path.substringAfterLast('/'), mime, path)

        assertTrue(matches("photo", "image/jpeg", "/sdcard/DCIM/Camera/a.jpg"))
        assertTrue(matches("img", "image/webp", "/sdcard/Pictures/b.webp"))
        assertTrue(matches("screenshot", "image/png", "/sdcard/Pictures/Screenshots/c.png"))
        assertTrue(matches("doc", null, "/sdcard/Documents/letter.docx"))
        assertTrue(matches("doc", "text/plain", "/sdcard/Documents/todo.txt"))
        assertFalse(matches("doc", "application/zip", "/sdcard/Download/x.zip"))
        assertTrue(matches("apk", null, "/sdcard/Download/app-release.apk"))
        assertTrue(matches("zip", "application/zip", "/sdcard/Download/backup.zip"))
        assertTrue(matches("zip", null, "/sdcard/Download/backup.tar.gz"))
        assertFalse(matches("zip", "application/pdf", "/sdcard/Download/a.pdf"))
    }

    @Test
    fun `a better name match outranks a newer file`() {
        val q = query("invoice")
        val exact = q.score("invoice.pdf", now - 300 * day, now)
        val prefix = q.score("invoice march.pdf", now, now)
        val word = q.score("march invoice.pdf", now, now)
        val inside = q.score("reinvoiced.pdf", now, now)
        assertTrue(exact > prefix)
        assertTrue(prefix > word)
        assertTrue(word > inside)
    }

    @Test
    fun `between equal matches the newer file wins`() {
        val q = query("invoice")
        assertTrue(q.score("invoice.pdf", now - day, now) > q.score("invoice.pdf", now - 90 * day, now))
    }

    @Test
    fun `files found by type alone are ordered by recency`() {
        val q = query("pdf")
        assertTrue(q.score("b", now - day, now) > q.score("a", now - 10 * day, now))
    }

    @Test
    fun `encrypted backups, databases, trashed and cache files never match a search`() {
        val q = query("yr")
        assertFalse(q.matches("YRFz1FCVywrmzkeGWDrKCEcrwME6kz.crypt14", "application/octet-stream", "/sdcard/WhatsApp/Databases/YRFz1FCVywrmzkeGWDrKCEcrwME6kz.crypt14"))
        assertFalse(q.matches("yr-backup.crypt15", null, "/sdcard/Download/yr-backup.crypt15"))
        assertFalse(q.matches("msgstore-yr.db", null, "/sdcard/Download/msgstore-yr.db"))
        assertFalse(q.matches(".trashed-123-yr.jpg", "image/jpeg", "/sdcard/DCIM/.trashed-123-yr.jpg"))
        assertFalse(q.matches("yr.nomedia", null, "/sdcard/Pictures/yr.nomedia"))
        assertFalse(q.matches("yr-data.txt", "text/plain", "/sdcard/Android/data/com.example/files/yr-data.txt"))
        assertTrue(q.matches("yr-report.pdf", "application/pdf", "/sdcard/Download/yr-report.pdf"))
    }

    @Test
    fun `an apk is still found by searching for it`() {
        val q = query("launcher")
        assertTrue(q.matches("launcher-release.apk", "application/vnd.android.package-archive", "/sdcard/Download/launcher-release.apk"))
    }
}
