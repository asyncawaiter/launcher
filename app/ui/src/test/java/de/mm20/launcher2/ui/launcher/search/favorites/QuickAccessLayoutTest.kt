package de.mm20.launcher2.ui.launcher.search.favorites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class QuickAccessLayoutTest {

    private fun assertClose(expected: Float, actual: Float) =
        assertTrue("expected $expected but was $actual", abs(expected - actual) < 0.01f)

    @Test
    fun aFewItemsKeepTheWidestSlotAndStayTogether() {
        // Three apps on a 328dp strip do not spread out to fill it.
        assertClose(MaxSlotWidth, quickAccessSlotWidth(available = 328f, count = 3))
        assertClose(MaxSlotWidth, quickAccessSlotWidth(available = 328f, count = 1))
    }

    @Test
    fun itemsThatJustFitShareTheWholeWidth() {
        // Six 56dp slots fit in 379dp, so six apps fill the row edge to edge.
        assertClose(379f / 6, quickAccessSlotWidth(available = 379f, count = 6))
        assertClose(300f / 5, quickAccessSlotWidth(available = 300f, count = 5))
        // Up to the widest slot: five on 328dp would be 65.6dp each, and stop at 64.
        assertClose(MaxSlotWidth, quickAccessSlotWidth(available = 328f, count = 5))
    }

    @Test
    fun moreItemsThanFitEndHalfWayThroughOne() {
        // 328dp holds five and a half slots: the sixth icon is cut in half, which says "scroll".
        val narrow = quickAccessSlotWidth(available = 328f, count = 12)
        assertClose(5.5f, 328f / narrow)

        val wide = quickAccessSlotWidth(available = 379f, count = 12)
        assertClose(6.5f, 379f / wide)
    }

    @Test
    fun aSlotIsNeverNarrowerThanAnIconAndItsLabelNeed() {
        for (available in listOf(200f, 264f, 300f, 328f, 344f, 379f, 395f, 412f, 520f, 700f)) {
            for (count in 1..24) {
                val slot = quickAccessSlotWidth(available, count)
                assertTrue("$available wide, $count items: $slot", slot >= MinSlotWidth)
            }
        }
    }

    @Test
    fun theHeightOfTheStripNeverDependsOnHowManyItemsThereAre() {
        // One row, always: every count gets a positive slot, and so a place in the same row.
        val slots = (1..40).map { quickAccessSlotWidth(available = 344f, count = it) }
        assertTrue(slots.all { it > 0f })
        // Past the point of fitting, the slot no longer changes with the count.
        assertEquals(slots[10], slots[39])
    }

    @Test
    fun nothingToShowOrNoRoomFallsBackToTheNarrowestSlot() {
        assertClose(MinSlotWidth, quickAccessSlotWidth(available = 328f, count = 0))
        assertClose(MinSlotWidth, quickAccessSlotWidth(available = 40f, count = 6))
        assertClose(MinSlotWidth, quickAccessSlotWidth(available = 0f, count = 6))
    }
}
