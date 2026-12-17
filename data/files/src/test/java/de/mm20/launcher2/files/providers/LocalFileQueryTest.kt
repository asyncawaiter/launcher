package de.mm20.launcher2.files.providers

import de.mm20.launcher2.files.FileReach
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
    fun `a query matches where the words of a name start`() {
        val q = query("inv")
        assertTrue(q.matches("Q3 Invoice.pdf", "application/pdf", "/sdcard/Download/Q3 Invoice.pdf"))
        assertFalse(q.matches("Receipt.pdf", "application/pdf", "/sdcard/Download/Receipt.pdf"))
        // Not from the middle of a word.
        assertFalse(query("voice").matches("Q3 Invoice.pdf", "application/pdf", "/sdcard/Download/Q3 Invoice.pdf"))
        assertFalse(query("dad").matches("Granddad letter.pdf", "application/pdf", "/sdcard/Download/Granddad letter.pdf"))
        assertTrue(query("q3").matches("Q3 Invoice.pdf", "application/pdf", "/sdcard/Download/Q3 Invoice.pdf"))
        assertTrue(query("pass").matches("BoardingPass_Goa.pdf", "application/pdf", "/sdcard/Download/BoardingPass_Goa.pdf"))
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

    private fun verdict(text: String, path: String, mime: String?) =
        query(text).verdict(path.substringAfterLast('/'), mime, path)

    @Test
    fun `a person's file is a result in every search`() {
        val found = verdict("invoice", "/sdcard/Download/Invoice March.pdf", "application/pdf")
        assertEquals(FileReach.Everywhere, found.reach)
        assertTrue(found.byName)
        assertFalse(found.byType)
    }

    @Test
    fun `a name a program made is found only when files are searched`() {
        val uuid = verdict("dad", "/sdcard/Download/dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf", "application/pdf")
        assertEquals(FileReach.FilesOnly, uuid.reach)
        assertFalse(uuid.byName)

        val inside = verdict("dade", "/sdcard/Download/f0c9f9a7-dade-4c1b-8a0e-5d5f1a2b3c4d.jpg", "image/jpeg")
        assertEquals(FileReach.FilesOnly, inside.reach)

        val camera = verdict("img", "/sdcard/DCIM/Camera/IMG_20261217_085300.jpg", null)
        // No mime type, so "img" is not read as a type: only the letters of the name are left.
        assertEquals(FileReach.FilesOnly, camera.reach)

        assertEquals(FileReach.None, verdict("cat", "/sdcard/DCIM/Camera/IMG_20261217_085300.jpg", "image/jpeg").reach)
    }

    @Test
    fun `asking for a kind of file finds program-named files everywhere`() {
        val shot = verdict("screenshot", "/sdcard/Pictures/Screenshots/Screenshot_20261217-085300.png", "image/png")
        assertEquals(FileReach.Everywhere, shot.reach)
        assertTrue(shot.byType)
        assertFalse(shot.byName)

        val pdf = verdict("pdf", "/sdcard/Download/dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf", "application/pdf")
        assertEquals(FileReach.Everywhere, pdf.reach)
        assertTrue(pdf.byType)

        val byExtension = verdict("mp4", "/sdcard/DCIM/Camera/VID_20261217_085300.mp4", "video/mp4")
        assertEquals(FileReach.Everywhere, byExtension.reach)
        assertTrue(byExtension.byType)

        val video = verdict("video", "/sdcard/DCIM/Camera/PXL_20261217_085300123.mp4", "video/mp4")
        assertEquals(FileReach.Everywhere, video.reach)
    }

    @Test
    fun `words typed beside a kind of file do not read a name a program made`() {
        val uuid = "/sdcard/Download/dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf"
        // "dad" is in the name by accident, whatever kind of file is asked for with it.
        for (text in listOf("dad pdf", "pdf dad", "dad2167b pdf")) {
            val found = verdict(text, uuid, "application/pdf")
            assertEquals(text, FileReach.FilesOnly, found.reach)
            assertFalse(text, found.byType)
            assertFalse(text, found.byName)
        }
        val camera = verdict("img 2026", "/sdcard/DCIM/Camera/IMG_20261217_085300.jpg", "image/jpeg")
        assertEquals(FileReach.FilesOnly, camera.reach)
        assertFalse(camera.byType)

        // A file a person named is still narrowed by its kind.
        val named = verdict("dad pdf", "/sdcard/Download/Dad passport.pdf", "application/pdf")
        assertEquals(FileReach.Everywhere, named.reach)
        assertTrue(named.byType)
        assertTrue(named.byName)
        assertEquals(FileReach.None, verdict("mum pdf", "/sdcard/Download/Dad passport.pdf", "application/pdf").reach)
    }

    @Test
    fun `what a chat app saved is found only when files are searched`() {
        val named = verdict("birthday", "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/birthday cake.jpg", "image/jpeg")
        assertEquals(FileReach.FilesOnly, named.reach)
        assertTrue(named.byName)

        val typed = verdict("image", "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20261217-WA0003.jpg", "image/jpeg")
        assertEquals(FileReach.FilesOnly, typed.reach)
        assertTrue(typed.byType)

        val audio = verdict("audio", "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/AUD-20261217-WA0001.opus", "audio/ogg")
        assertEquals(FileReach.FilesOnly, audio.reach)

        val telegram = verdict("menu", "/sdcard/Pictures/Telegram/menu card.jpg", "image/jpeg")
        assertEquals(FileReach.FilesOnly, telegram.reach)

        // A document someone sent is a document like any other.
        val document = verdict("lease", "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/Lease agreement.pdf", "application/pdf")
        assertEquals(FileReach.Everywhere, document.reach)
    }

    @Test
    fun `a file found by an accident of its name comes after every file found by its words`() {
        val q = query("dad")
        val person = q.score("letter for dad.pdf", now - 300 * day, now)
        val machine = q.score("dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf", now, now)
        assertTrue(person > machine)
    }
}
