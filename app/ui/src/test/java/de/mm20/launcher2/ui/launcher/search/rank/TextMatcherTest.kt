package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMatcherTest {

    private fun band(query: String, text: String, kind: ResultKind = ResultKind.App) =
        SearchRanker.matchBand(query, text, kind)

    // region How literally a query has to be met, by its length

    @Test
    fun `one or two letters match the start of the text or of a word, and nothing else`() {
        assertEquals(MatchBand.Prefix, band("ca", "Calendar"))
        assertEquals(MatchBand.Exact, band("pa", "PA"))
        assertEquals(MatchBand.WordBoundary, band("pa", "Google Pay"))
        assertEquals(MatchBand.WordPrefix, band("g p", "Google Pay"))

        // Not initials, not a camel-case hump, not the middle of a word.
        assertEquals(MatchBand.None, band("gp", "Google Pay"))
        assertEquals(MatchBand.None, band("yt", "YouTube"))
        assertEquals(MatchBand.None, band("tu", "YouTube"))
        assertEquals(MatchBand.None, band("ou", "YouTube"))
        assertEquals(MatchBand.None, band("yr", "Your Phone"))
    }

    @Test
    fun `three and four letters add camel-case words, acronyms of apps, and the middle of a word`() {
        assertEquals(MatchBand.WordBoundary, band("tube", "YouTube"))
        assertEquals(MatchBand.WordPrefix, band("ytm", "YT Music"))
        assertEquals(MatchBand.WordPrefix, band("gpa", "Google Pay App"))
        assertEquals(MatchBand.Substring, band("pay", "Spayce"))

        // Still no typos: four letters are too few to tell a slip from another word.
        assertEquals(MatchBand.None, band("cmra", "Camera"))
        assertEquals(MatchBand.None, band("mpas", "Maps"))
    }

    @Test
    fun `five letters and more forgive a slip`() {
        assertEquals(MatchBand.Typo, band("calculater", "Calculator"))
        assertEquals(MatchBand.Typo, band("wahtsapp", "WhatsApp"))
        assertEquals(MatchBand.Typo, band("camra", "Camera"))
        assertEquals(MatchBand.Typo, band("youtueb", "YouTube"))
        // Still being typed, with one slip so far.
        assertEquals(MatchBand.Typo, band("calxul", "Calculator"))
        // Two slips need a long word.
        assertEquals(MatchBand.Typo, band("calcluater", "Calculator"))
        assertEquals(MatchBand.None, band("caxmxra", "Camera"))
        // A slip never changes the first letter.
        assertEquals(MatchBand.None, band("xalculator", "Calculator"))
        assertEquals(MatchBand.None, band("vamera", "Camera"))
    }

    @Test
    fun `letters that merely appear in order are not a match at any length`() {
        assertEquals(MatchBand.None, band("dad", "Vodafone Idea", ResultKind.Contact))
        assertEquals(MatchBand.None, band("cam", "Calculator & Maths"))
        assertEquals(MatchBand.None, band("cam", "Crunchyroll Anime"))
        assertEquals(MatchBand.None, band("set", "Screen timeout", ResultKind.Setting))
        assertEquals(MatchBand.None, band("set", "System update", ResultKind.Setting))
        assertEquals(MatchBand.None, band("set", "Sound & haptics", ResultKind.Setting))
        assertEquals(MatchBand.None, band("cltr", "Calculator"))
        assertEquals(MatchBand.None, band("clcltr", "Calculator"))
        assertEquals(MatchBand.None, band("whtsp", "WhatsApp"))
        assertEquals(MatchBand.None, band("gglmps", "Google Maps"))
    }

    @Test
    fun `only an app is found by its initials`() {
        assertEquals(MatchBand.WordPrefix, band("ytm", "YT Music", ResultKind.App))
        assertEquals(MatchBand.WordPrefix, band("map", "Mail a photo", ResultKind.App))

        assertEquals(MatchBand.None, band("map", "Mail a photo", ResultKind.Shortcut))
        assertEquals(MatchBand.None, band("map", "Mail a photo", ResultKind.File))
        assertEquals(MatchBand.None, band("map", "Mail a photo", ResultKind.Setting))
        assertEquals(MatchBand.None, band("jsm", "John Stuart Mill", ResultKind.Contact))
    }

    @Test
    fun `an acronym is the first letters in order, from the first word on`() {
        // Every letter of a short word in capitals is an initial: it is an acronym already.
        assertEquals(MatchBand.WordPrefix, band("ytm", "YT Music"))
        assertEquals(MatchBand.WordPrefix, band("ytk", "YouTube Kids"))
        // Not the first letters of some of the words, nor more than one letter of a word.
        assertEquals(MatchBand.None, band("tmu", "YT Music"))
        assertEquals(MatchBand.None, band("cam", "Calculator & Maths"))
        assertEquals(MatchBand.None, band("gom", "Google Maps"))
    }

    @Test
    fun `a file is found by the start of a word of its name and nothing looser`() {
        assertEquals(MatchBand.Prefix, band("invoice", "invoice.pdf", ResultKind.File))
        assertEquals(MatchBand.WordBoundary, band("invoice", "Q3 Invoice.pdf", ResultKind.File))
        assertEquals(MatchBand.WordBoundary, band("pass", "BoardingPass.pdf", ResultKind.File))
        assertEquals(MatchBand.None, band("voice", "Q3 Invoice.pdf", ResultKind.File))
        assertEquals(MatchBand.None, band("invoise", "Q3 Invoice.pdf", ResultKind.File))
        assertEquals(MatchBand.None, band("dad", "Granddad letter.pdf", ResultKind.File))
    }

    @Test
    fun `several words each start a word of the text, in order`() {
        assertEquals(MatchBand.WordPrefix, band("g pay", "Google Pay"))
        assertEquals(MatchBand.WordPrefix, band("go ma", "Google Maps"))
        assertEquals(MatchBand.None, band("pay g", "Google Pay"))
        assertEquals(MatchBand.None, band("g pay", "Spayce G"))
    }

    @Test
    fun `case, accents and punctuation do not matter`() {
        assertEquals(MatchBand.Exact, band("  Café ", "cafe"))
        assertEquals(MatchBand.Exact, band("cafe", "Café"))
        assertEquals(MatchBand.Prefix, band("resume", "Résumé 2026"))
        assertEquals(MatchBand.WordBoundary, band("maths", "Calculator & Maths"))
        assertEquals(MatchBand.Exact, band("wi-fi", "Wi‑Fi"))
        assertEquals(MatchBand.None, band("", "Clock"))
        assertEquals(MatchBand.None, band("   ", "Clock"))
    }

    // endregion

    // region Bands and policies

    @Test
    fun `bands order from the most literal match down`() {
        val bases = MatchBand.entries.map { it.base }
        assertEquals(bases.sortedDescending(), bases)
        assertTrue(MatchBand.WordBoundary.isWordStart)
        assertFalse(MatchBand.Substring.isWordStart)
        assertFalse(MatchBand.Typo.isWordStart)
        assertFalse(MatchBand.Hidden.isWordStart)
        assertTrue(MatchBand.WordPrefix.isStrong)
        assertFalse(MatchBand.WordBoundary.isStrong)
    }

    @Test
    fun `the policy for a query follows its length and what is matched`() {
        val two = MatchPolicy.of(2, ResultKind.App)
        assertFalse(two.humps || two.initials || two.substring || two.typo)

        val three = MatchPolicy.of(3, ResultKind.App)
        assertTrue(three.humps && three.initials && three.substring)
        assertFalse(three.typo)
        assertFalse(MatchPolicy.of(3, ResultKind.Contact).initials)

        val five = MatchPolicy.of(5, ResultKind.Contact)
        assertTrue(five.typo)
        assertEquals(1, five.maxEdits)
        assertEquals(2, MatchPolicy.of(8, ResultKind.Contact).maxEdits)

        val file = MatchPolicy.of(9, ResultKind.File)
        assertFalse(file.substring || file.typo || file.initials)
        assertTrue(file.humps)
        assertFalse(three.withoutSubstring().substring)
    }

    @Test
    fun `edit distance counts a swap as one slip and gives up past its limit`() {
        fun distance(a: String, b: String, limit: Int) = TextMatcher.editDistance(a, b, 0, b.length, limit)
        assertEquals(0, distance("camera", "camera", 2))
        assertEquals(1, distance("camra", "camera", 2))
        assertEquals(1, distance("cmaera", "camera", 2))
        assertEquals(1, distance("cameera", "camera", 2))
        assertEquals(2, distance("cmaeta", "camera", 2))
        assertTrue(distance("xyzzyx", "camera", 2) > 2)
        assertTrue(distance("ca", "camera", 2) > 2)
    }

    // endregion

    // region Where a title matches

    @Test
    fun `the matched part of a title is marked`() {
        assertEquals(listOf(0..2), MatchSpans.of("pay", "Paytm"))
        assertEquals(listOf(7..9), MatchSpans.of("pay", "Google Pay"))
        assertEquals(listOf(3..6), MatchSpans.of("tube", "YouTube"))
        assertEquals(listOf(1..3), MatchSpans.of("pay", "Spayce"))
        assertEquals(listOf(0..9), MatchSpans.of("Google Pay", "Google Pay"))
    }

    @Test
    fun `every word of the query is marked where it starts a word`() {
        assertEquals(listOf(0..0, 7..9), MatchSpans.of("g pay", "Google Pay"))
        assertEquals(listOf(0..1, 7..8), MatchSpans.of("go ma", "Google Maps"))
        // Two matches that touch are one stretch.
        assertEquals(listOf(0..1, 3..3), MatchSpans.of("ytm", "YT Music", ResultKind.App))
    }

    @Test
    fun `marks are placed on the title as it is written`() {
        // The accent and the punctuation are not in what was typed, but they are in the title.
        assertEquals(listOf(0..3), MatchSpans.of("cafe", "Café Noir"))
        assertEquals(listOf(13..17), MatchSpans.of("maths", "Calculator & Maths"))
        assertEquals(listOf(3..9), MatchSpans.of("invoice", "Q3 Invoice.pdf", ResultKind.File))
    }

    @Test
    fun `a slip marks the whole word it is a slip of`() {
        assertEquals(listOf(0..9), MatchSpans.of("calculater", "Calculator"))
        assertEquals(listOf(7..12), MatchSpans.of("camra", "Google Camera"))
    }

    @Test
    fun `a title that is not what matched is not marked`() {
        assertEquals(emptyList<IntRange>(), MatchSpans.of("xyz", "Google Pay"))
        assertEquals(emptyList<IntRange>(), MatchSpans.of("", "Google Pay"))
        assertEquals(emptyList<IntRange>(), MatchSpans.of("dad", "Vodafone Idea", ResultKind.Contact))
        // Found by its initials as an app; as anything else the title did not match.
        assertEquals(emptyList<IntRange>(), MatchSpans.of("map", "Mail a photo", ResultKind.Shortcut))
    }

    // endregion

    // region Text ranking does not see as a name

    @Test
    fun `a message mentions the query when every word of it starts a word of the message`() {
        assertTrue(HiddenText.mentions("otp", "Your OTP is 482913"))
        assertTrue(HiddenText.mentions("flight del", "Your flight to Delhi is delayed"))
        assertFalse(HiddenText.mentions("tp", "Your OTP is 482913"))
        assertFalse(HiddenText.mentions("dad", "Vodafone Idea: your plan is addressed"))
        assertFalse(HiddenText.mentions("otp", null))
        assertFalse(HiddenText.mentions("otp", "  "))
        assertFalse(HiddenText.mentions("  ", "Your OTP is 482913"))
    }

    @Test
    fun `a number is dialled by its digits, wherever they are in it`() {
        val numbers = listOf("+91 98765 43210")
        assertTrue(HiddenText.dials("98765", numbers))
        assertTrue(HiddenText.dials("765 43", numbers))
        assertTrue(HiddenText.dials("43210", numbers))
        assertFalse(HiddenText.dials("98", numbers))
        assertFalse(HiddenText.dials("99999", numbers))
        assertFalse(HiddenText.dials("dad 987", numbers))
        assertFalse(HiddenText.dials("98765", emptyList()))
    }

    @Test
    fun `a phone number is a keyword as written, as digits and without its country code`() {
        assertEquals(
            listOf("+91 98765 43210", "919876543210", "9876543210"),
            Keywords.phone("+91 98765 43210"),
        )
        assertEquals(listOf("98765 43210", "9876543210"), Keywords.phone("98765 43210"))
        assertEquals(listOf("1234"), Keywords.phone("1234"))
        assertEquals(emptyList<String>(), Keywords.phone("unknown"))
        // What that buys: typing the number as it is dialled finds it, however it was saved.
        assertEquals(MatchBand.Prefix, band("98765", Keywords.phone("+91 98765 43210").last(), ResultKind.Contact))
    }

    @Test
    fun `an email address is a keyword by its name, never by where it is hosted`() {
        assertEquals("john.smith", Keywords.email("john.smith@gmail.com"))
        assertNull(Keywords.email("@gmail.com"))
        assertEquals(MatchBand.None, band("gmail", Keywords.email("john.smith@gmail.com")!!, ResultKind.Contact))
        assertEquals(MatchBand.WordBoundary, band("smith", Keywords.email("john.smith@gmail.com")!!, ResultKind.Contact))
    }

    @Test
    fun `a link is a keyword by its site`() {
        assertEquals("github.com", Keywords.host("https://www.github.com/mm20/launcher?tab=readme"))
        assertEquals("example.org", Keywords.host("example.org/path"))
        assertNull(Keywords.host(""))
    }

    // endregion
}
