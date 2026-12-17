package de.mm20.launcher2.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {

    @Test
    fun `ids and hashes are names a program made`() {
        assertTrue(FileNames.isMachineGenerated("dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf"))
        assertTrue(FileNames.isMachineGenerated("f0c9f9a7-dade-4c1b-8a0e-5d5f1a2b3c4d.jpg"))
        assertTrue(FileNames.isMachineGenerated("DAD2167B-D1FE-4494-9A57-0D1CBD3D4F10"))
        assertTrue(FileNames.isMachineGenerated("9e107d9d372bb6826bd81d3542a419d6.png"))
        assertTrue(FileNames.isMachineGenerated("document_5f2a9c0e1b7d4a3f.pdf"))
        assertTrue(FileNames.isMachineGenerated("AbCdEf12GhIjKl34MnOpQr56.webp"))
    }

    @Test
    fun `camera, screenshot and chat stamps are names a program made`() {
        assertTrue(FileNames.isMachineGenerated("IMG_20261217_085300.jpg"))
        assertTrue(FileNames.isMachineGenerated("IMG-20261217-WA0003.jpg"))
        assertTrue(FileNames.isMachineGenerated("PXL_20261217_085300123.MP.jpg"))
        assertTrue(FileNames.isMachineGenerated("VID_20261217_085300.mp4"))
        assertTrue(FileNames.isMachineGenerated("Screenshot_20261217-085300.png"))
        assertTrue(FileNames.isMachineGenerated("Screenshot 2026-12-17 at 08.53.00.png"))
        assertTrue(FileNames.isMachineGenerated("WhatsApp Image 2026-12-17 at 08.53.00.jpeg"))
        assertTrue(FileNames.isMachineGenerated("DSC00412.JPG"))
        assertTrue(FileNames.isMachineGenerated("20261217_085300.jpg"))
        assertTrue(FileNames.isMachineGenerated("1702803180123.jpg"))
        assertTrue(FileNames.isMachineGenerated("signal-2026-12-17-085300.jpg"))
    }

    @Test
    fun `a name with words of its own is a person's`() {
        assertFalse(FileNames.isMachineGenerated("Invoice March.pdf"))
        assertFalse(FileNames.isMachineGenerated("invoice_20261217.pdf"))
        assertFalse(FileNames.isMachineGenerated("Boarding pass.pdf"))
        assertFalse(FileNames.isMachineGenerated("2025 income tax.pdf"))
        assertFalse(FileNames.isMachineGenerated("dad.jpg"))
        assertFalse(FileNames.isMachineGenerated("launcher-release.apk"))
        assertFalse(FileNames.isMachineGenerated("Q3 Invoice.pdf"))
        assertFalse(FileNames.isMachineGenerated("image of the lake.png"))
        assertFalse(FileNames.isMachineGenerated("resume-v2.docx"))
        assertFalse(FileNames.isMachineGenerated(""))
    }

    @Test
    fun `chat media is told by its folder`() {
        assertTrue(FileNames.isChatMedia("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20261217-WA0003.jpg"))
        assertTrue(FileNames.isChatMedia("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Private/a.jpg"))
        assertTrue(FileNames.isChatMedia("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/AUD-1.opus"))
        assertTrue(FileNames.isChatMedia("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/Sent/VID-1.mp4"))
        assertTrue(FileNames.isChatMedia("/sdcard/Pictures/Telegram/photo.jpg"))
        assertTrue(FileNames.isChatMedia("/sdcard/Download/Telegram Images/photo.jpg"))
        assertTrue(FileNames.isChatMedia("WhatsApp/Media/WhatsApp Images"))

        assertFalse(FileNames.isChatMedia("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/Lease.pdf"))
        assertFalse(FileNames.isChatMedia("/sdcard/Download/Invoice.pdf"))
        assertFalse(FileNames.isChatMedia("/sdcard/DCIM/Camera/IMG_1.jpg"))
        // Only whole folder names count.
        assertFalse(FileNames.isChatMedia("/sdcard/Documents/Private notes/plan.txt"))
        assertFalse(FileNames.isChatMedia("/sdcard/Download/telegram.pdf"))
    }

    @Test
    fun `a name splits into words at punctuation, capitals and numbers`() {
        assertEquals(listOf("q", "3", "invoice", "pdf"), FileNames.tokens("Q3 Invoice.pdf"))
        assertEquals(listOf("boarding", "pass", "goa", "pdf"), FileNames.tokens("BoardingPass_Goa.pdf"))
        assertEquals(listOf("résumé", "v", "2"), FileNames.tokens("Résumé-v2"))
    }

    @Test
    fun `words match where the words of a name start`() {
        assertTrue(FileNames.matchesTokenStarts("Q3 Invoice.pdf", listOf("inv")))
        assertTrue(FileNames.matchesTokenStarts("Q3 Invoice.pdf", listOf("q3", "inv")))
        assertTrue(FileNames.matchesTokenStarts("Q3 Invoice.pdf", listOf("invoice.pdf")))
        assertTrue(FileNames.matchesTokenStarts("BoardingPass_Goa.pdf", listOf("goa", "pass")))
        assertFalse(FileNames.matchesTokenStarts("Q3 Invoice.pdf", listOf("voice")))
        assertFalse(FileNames.matchesTokenStarts("Q3 Invoice.pdf", listOf("inv", "march")))
        assertFalse(FileNames.matchesTokenStarts("Mail a photo.png", listOf("map")))
        assertTrue(FileNames.matchesTokenStarts("anything.txt", emptyList()))
    }

    @Test
    fun `the stem and extension of a name`() {
        assertEquals("Invoice March", FileNames.stem("Invoice March.pdf"))
        assertEquals("pdf", FileNames.extension("Invoice March.PDF"))
        assertEquals("archive.tar", FileNames.stem("archive.tar.gz"))
        assertEquals("", FileNames.extension("Boarding pass"))
        assertEquals(".nomedia", FileNames.stem(".nomedia"))
    }

    @Test
    fun `where a file is from, in a word`() {
        assertEquals("WhatsApp", FileNames.sourceLabel("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Private/a.jpg"))
        assertEquals("Telegram", FileNames.sourceLabel("/sdcard/Pictures/Telegram/photo.jpg"))
        assertEquals("Screenshots", FileNames.sourceLabel("/sdcard/Pictures/Screenshots/Screenshot_1.png"))
        assertEquals("Camera", FileNames.sourceLabel("/sdcard/DCIM/Camera/IMG_1.jpg"))
        assertEquals("Downloads", FileNames.sourceLabel("/sdcard/Download/Invoice.pdf"))
        assertEquals("Taxes", FileNames.sourceLabel("/sdcard/Documents/Taxes/2025.pdf"))
        assertNull(FileNames.sourceLabel("Invoice.pdf"))
        assertNull(FileNames.sourceLabel(null))
    }
}
