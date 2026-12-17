package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Files on the device, from the file search's verdict to where they are shown. */
class FileStandingTest {

    private val whatsApp = "/sdcard/Android/media/com.whatsapp/WhatsApp/Media"

    private val uuidPdf = "/sdcard/Download/dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf"
    private val uuidPhoto = "/sdcard/Download/f0c9f9a7-dade-4c1b-8a0e-5d5f1a2b3c4d.jpg"
    private val cameraPhoto = "/sdcard/DCIM/Camera/IMG_20261217_101500.jpg"
    private val screenshot = "/sdcard/Pictures/Screenshots/Screenshot_20261217-101500.png"
    private val passport = "/sdcard/Documents/Dad passport.pdf"
    private val chatPhoto = "$whatsApp/WhatsApp Images/IMG-20261217-WA0003.jpg"
    private val chatNamed = "$whatsApp/WhatsApp Images/dad birthday.jpg"
    private val chatAudio = "$whatsApp/WhatsApp Audio/AUD-20261217-WA0001.opus"

    private val device = listOf(uuidPdf, uuidPhoto, cameraPhoto, screenshot, passport, chatPhoto, chatNamed, chatAudio)

    private fun mime(path: String) = when (path.substringAfterLast('.')) {
        "pdf" -> "application/pdf"
        "jpg" -> "image/jpeg"
        "png" -> "image/png"
        "opus" -> "audio/ogg"
        else -> null
    }

    private class Found(val ranking: Ranking, val filesOnly: Set<String>) {
        /** What a search of everything shows. */
        val inAll: List<RankedHit> get() = ranking.hits.filter { it.id !in filesOnly }
        val topHits: List<String> get() = ranking.topHits { it.id !in filesOnly }.map { it.id }

        /** What the Files lens shows. */
        val inFiles: List<String> get() = ranking.hits.map { it.id }
        val filesCount: Int? get() = LensCounts.of(ranking.hits, listOf(SearchLens.Files))[SearchLens.Files]
        fun hit(path: String) = ranking.hits.first { it.id == path }
    }

    private fun search(query: String, paths: List<String> = device): Found {
        val filesOnly = mutableSetOf<String>()
        val candidates = paths.map { path ->
            val name = path.substringAfterLast('/')
            val standing = FileStanding.of(query, name, path, mime(path))
            if (standing.filesOnly) filesOnly += path
            standing.candidate(id = path, label = name, keywords = emptyList(), usage = 0.0, modified = null)
        }
        return Found(SearchRanker.rank(query, candidates, now = 0L), filesOnly)
    }

    @Test
    fun `dad finds the file named for him and no name a program made`() {
        val found = search("dad")
        assertEquals(listOf(passport), found.inAll.map { it.id })
        assertEquals(listOf(passport), found.topHits)
        assertEquals(Confidence.Strong, found.hit(passport).confidence)
    }

    @Test
    fun `in the files lens the same search also lists the files left out of All`() {
        val found = search("dad")
        assertEquals(setOf(passport, chatNamed, uuidPdf, uuidPhoto), found.inFiles.toSet())
        // The two a person named come first; the two that merely hold the letters are guesses.
        assertEquals(setOf(passport, chatNamed), found.inFiles.take(2).toSet())
        assertEquals(MatchBand.Hidden, found.hit(uuidPdf).band)
        assertEquals(MatchBand.Hidden, found.hit(uuidPhoto).band)
        assertEquals(Confidence.Weak, found.hit(uuidPdf).confidence)
        assertEquals(2, found.filesCount)
    }

    @Test
    fun `the letters of a name a program made are never read as a name`() {
        // "dad2167b…" starts with the query, and "PXL_…" with this one: both by accident.
        val standing = FileStanding.of("dad", uuidPdf.substringAfterLast('/'), uuidPdf, "application/pdf")
        assertEquals(FileStanding(named = false, vouched = false, guessed = true, filesOnly = true), standing)
        assertEquals("", standing.candidate(uuidPdf, "dad2167b-d1fe-4494-9a57-0d1cbd3d4f10.pdf", emptyList(), 0.0, null).label)

        val pixel = "/sdcard/DCIM/Camera/PXL_20261217_085300123.mp4"
        val found = search("pxl", listOf(pixel))
        assertEquals(MatchBand.Hidden, found.hit(pixel).band)
        assertTrue(found.inAll.isEmpty())
        assertTrue(found.topHits.isEmpty())
        assertFalse(SearchLens.Files in LensCounts.of(found.ranking.hits, listOf(SearchLens.Files)))
    }

    @Test
    fun `a file that does not match is not a result anywhere`() {
        val found = search("dad")
        for (path in listOf(cameraPhoto, screenshot, chatPhoto, chatAudio)) assertFalse(path, path in found.inFiles)
        assertEquals(
            FileStanding(named = false, vouched = false, guessed = false, filesOnly = false),
            FileStanding.of("dad", "IMG_20261217_101500.jpg", cameraPhoto, "image/jpeg"),
        )
        assertTrue(search("zebra").inFiles.isEmpty())
    }

    @Test
    fun `asking for a kind of file finds the ones a program named, in every search`() {
        val pdf = search("pdf")
        assertEquals(setOf(uuidPdf, passport), pdf.inAll.map { it.id }.toSet())
        assertTrue(pdf.inAll.all { it.confidence == Confidence.Strong })
        assertEquals(2, pdf.filesCount)

        val shots = search("screenshot")
        assertEquals(listOf(screenshot), shots.inAll.map { it.id })
        assertEquals(listOf(screenshot), shots.topHits)
    }

    @Test
    fun `what a chat app saved is found in the files lens only, even by its kind`() {
        val images = search("image")
        assertEquals(setOf(uuidPhoto, cameraPhoto, screenshot), images.inAll.map { it.id }.toSet())
        assertEquals(setOf(uuidPhoto, cameraPhoto, screenshot, chatPhoto, chatNamed), images.inFiles.toSet())
        assertEquals(5, images.filesCount)

        val audio = search("audio")
        assertTrue(audio.inAll.isEmpty())
        assertEquals(listOf(chatAudio), audio.inFiles)
        assertEquals(Confidence.Strong, audio.hit(chatAudio).confidence)

        val named = search("birthday")
        assertTrue(named.inAll.isEmpty())
        assertEquals(listOf(chatNamed), named.inFiles)
        assertEquals(1, named.filesCount)
    }

    @Test
    fun `words typed beside a kind of file are a search of names`() {
        val found = search("dad pdf")
        assertEquals(listOf(passport), found.inAll.map { it.id })
        assertEquals(setOf(passport, uuidPdf), found.inFiles.toSet())
        assertEquals(1, found.filesCount)
    }

    @Test
    fun `a file a person named is found where its words start`() {
        assertEquals(listOf(passport), search("pass").inAll.map { it.id })
        assertEquals(listOf(passport), search("dad pass").inAll.map { it.id })
        assertTrue(search("port").inFiles.isEmpty())
        assertTrue(search("assport").inFiles.isEmpty())
    }
}
