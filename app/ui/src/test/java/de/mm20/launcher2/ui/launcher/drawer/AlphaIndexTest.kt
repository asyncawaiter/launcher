package de.mm20.launcher2.ui.launcher.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlphaIndexTest {

    private fun index(vararg labels: String) = buildAlphaIndex(labels.toList()) { it }

    @Test
    fun aLabelFilesUnderItsFirstLetterInUpperCase() {
        assertEquals("C", sectionLabel("Calendar"))
        assertEquals("C", sectionLabel("chrome"))
        assertEquals("E", sectionLabel("eBay"))
        assertEquals("Z", sectionLabel("zoom"))
    }

    @Test
    fun accentsAreDroppedSoALetterIsNotSplitInTwo() {
        assertEquals("E", sectionLabel("Élan"))
        assertEquals("E", sectionLabel("école"))
        assertEquals("A", sectionLabel("Ärzte"))
        assertEquals("O", sectionLabel("Öl"))
        assertEquals("N", sectionLabel("ñandú"))
    }

    @Test
    fun digitsSymbolsAndEmojiFileUnderOther() {
        assertEquals(OtherSection, sectionLabel("1Password"))
        assertEquals(OtherSection, sectionLabel("9GAG"))
        assertEquals(OtherSection, sectionLabel("@Work"))
        assertEquals(OtherSection, sectionLabel("\uD83D\uDE80 Rocket"))
        assertEquals(OtherSection, sectionLabel(""))
        assertEquals(OtherSection, sectionLabel("   "))
    }

    @Test
    fun leadingSpaceIsIgnored() {
        assertEquals("M", sectionLabel("  Maps"))
    }

    @Test
    fun lettersOfOtherScriptsGetSectionsOfTheirOwn() {
        assertEquals("Я", sectionLabel("яндекс"))
        assertEquals("Ω", sectionLabel("ωmega"))
    }

    @Test
    fun anEmptyListHasNoSections() {
        val empty = buildAlphaIndex(emptyList<String>()) { it }

        assertTrue(empty.items.isEmpty())
        assertTrue(empty.sections.isEmpty())
        assertEquals(-1, empty.sectionIndexAt(0))
    }

    @Test
    fun sectionsFollowTheListAndCoverItWithoutGaps() {
        val built = index("Calculator", "Calendar", "Camera", "Chrome", "Drive", "Gmail", "Google", "Maps")

        assertEquals(
            listOf(
                AlphaSection("C", start = 0, count = 4),
                AlphaSection("D", start = 4, count = 1),
                AlphaSection("G", start = 5, count = 2),
                AlphaSection("M", start = 7, count = 1),
            ),
            built.sections,
        )
        assertEquals(
            listOf("Calculator", "Calendar", "Camera", "Chrome", "Drive", "Gmail", "Google", "Maps"),
            built.items,
        )
        // Each section starts where the one before it ended, and together they are the list.
        var next = 0
        for (section in built.sections) {
            assertEquals(next, section.start)
            next += section.count
        }
        assertEquals(built.items.size, next)
    }

    @Test
    fun otherAlwaysLeadsWhereverItsItemsWereInTheList() {
        val built = index("Amazon", "Brave", "1Password", "Zoom", "2048")

        assertEquals(listOf(OtherSection, "A", "B", "Z"), built.sections.map { it.label })
        assertEquals(listOf("1Password", "2048", "Amazon", "Brave", "Zoom"), built.items)
        assertEquals(AlphaSection(OtherSection, start = 0, count = 2), built.sections.first())
    }

    @Test
    fun aStrayItemJoinsItsLetterInsteadOfSplittingTheIndex() {
        // "eBay" sorted after "Files" by something that compared case first.
        val built = index("Edge", "Files", "eBay", "Firefox")

        assertEquals(listOf("E", "F"), built.sections.map { it.label })
        assertEquals(listOf("Edge", "eBay", "Files", "Firefox"), built.items)
        assertEquals(listOf(2, 2), built.sections.map { it.count })
    }

    @Test
    fun theOrderInsideASectionIsTheOrderGiven() {
        val built = index("Slack", "Signal", "Spotify", "Settings")

        assertEquals(listOf("Slack", "Signal", "Spotify", "Settings"), built.items)
        assertEquals(listOf(AlphaSection("S", start = 0, count = 4)), built.sections)
    }

    @Test
    fun itemsAreGroupedByTheLabelTheyAreShownWith() {
        data class App(val packageName: String, val label: String)

        val apps = listOf(App("com.b", "Alpha"), App("com.a", "Beta"))
        val built = buildAlphaIndex(apps) { it.label }

        assertEquals(listOf("A", "B"), built.sections.map { it.label })
        assertEquals(apps, built.items)
    }

    @Test
    fun anItemIsFoundInTheSectionThatHoldsIt() {
        val built = index("1Password", "Amazon", "Audible", "Brave", "Zoom")
        // # = [0], A = [1, 2], B = [3], Z = [4]

        assertEquals(0, built.sectionIndexAt(0))
        assertEquals(1, built.sectionIndexAt(1))
        assertEquals(1, built.sectionIndexAt(2))
        assertEquals(2, built.sectionIndexAt(3))
        assertEquals(3, built.sectionIndexAt(4))
        assertEquals(-1, built.sectionIndexAt(-1))
        assertEquals(-1, built.sectionIndexAt(5))
    }

    @Test
    fun everyItemOfALongListMapsBackToItsOwnSection() {
        val labels = ('A'..'Z').flatMap { letter -> List(1 + (letter - 'A') % 4) { "$letter app $it" } }
        val built = buildAlphaIndex(labels) { it }

        assertEquals(26, built.sections.size)
        built.items.forEachIndexed { position, label ->
            val section = built.sections[built.sectionIndexAt(position)]
            assertEquals(label.take(1), section.label)
            assertTrue(position >= section.start && position < section.start + section.count)
        }
    }

    @Test
    fun aFingerOnTheRailLandsOnTheSectionUnderIt() {
        // Four sections share the rail equally.
        assertEquals(0, railSectionAt(0f, 4))
        assertEquals(0, railSectionAt(0.24f, 4))
        assertEquals(1, railSectionAt(0.25f, 4))
        assertEquals(2, railSectionAt(0.6f, 4))
        assertEquals(3, railSectionAt(0.99f, 4))
    }

    @Test
    fun aFingerPastEitherEndOfTheRailStaysOnTheNearestSection() {
        assertEquals(0, railSectionAt(-0.4f, 27))
        assertEquals(26, railSectionAt(1f, 27))
        assertEquals(26, railSectionAt(3.5f, 27))
        assertEquals(0, railSectionAt(Float.NaN, 27))
        assertEquals(-1, railSectionAt(0.5f, 0))
    }

    @Test
    fun aRailWithRoomShowsEveryLetter() {
        assertEquals(List(27) { it }, railLabelIndices(count = 27, capacity = 40))
        assertEquals(List(27) { it }, railLabelIndices(count = 27, capacity = 27))
    }

    @Test
    fun aCrampedRailKeepsTheFirstAndLastLetterAndSpreadsTheRest() {
        val shown = railLabelIndices(count = 27, capacity = 10)

        assertEquals(10, shown.size)
        assertEquals(0, shown.first())
        assertEquals(26, shown.last())
        assertEquals(shown.sorted(), shown)
        assertEquals(shown.distinct(), shown)
        // Evenly spread: no two neighbours are further apart than the next whole step.
        assertTrue(shown.zipWithNext { a, b -> b - a }.all { it in 2..3 })
    }

    @Test
    fun aRailWithNoRoomShowsNothingRatherThanCrashing() {
        assertTrue(railLabelIndices(count = 27, capacity = 0).isEmpty())
        assertTrue(railLabelIndices(count = 0, capacity = 10).isEmpty())
        assertEquals(listOf(0), railLabelIndices(count = 27, capacity = 1))
    }

    @Test
    fun railBottomAnchoredTopPlacesRailInLowerThumbZone() {
        assertEquals(280f, railBottomAnchoredTop(availableHeight = 680f, railHeight = 400f), 0.01f)
        assertEquals(268f, railBottomAnchoredTop(availableHeight = 680f, railHeight = 400f, bottomMargin = 12f), 0.01f)
        assertEquals(0f, railBottomAnchoredTop(availableHeight = 350f, railHeight = 400f), 0.01f)
    }

    @Test
    fun railWaveFactorPeaksAtScrubbedLetterAndFadesSmoothly() {
        assertEquals(0f, railWaveFactor(labelIndex = 5, scrubbedIndex = -1), 0.001f)
        assertEquals(1f, railWaveFactor(labelIndex = 5, scrubbedIndex = 5), 0.001f)
        assertEquals(0.55f, railWaveFactor(labelIndex = 4, scrubbedIndex = 5), 0.001f)
        assertEquals(0.55f, railWaveFactor(labelIndex = 6, scrubbedIndex = 5), 0.001f)
        assertEquals(0.22f, railWaveFactor(labelIndex = 3, scrubbedIndex = 5), 0.001f)
        assertEquals(0.22f, railWaveFactor(labelIndex = 7, scrubbedIndex = 5), 0.001f)
        assertEquals(0f, railWaveFactor(labelIndex = 2, scrubbedIndex = 5), 0.001f)
        assertEquals(0f, railWaveFactor(labelIndex = 8, scrubbedIndex = 5), 0.001f)
    }
}
