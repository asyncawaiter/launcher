package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class DockPageLayoutTest {
    // 5 slots of 10 with gaps of 2 fill the width of 58, two rows fill the height of 22
    private fun layout(count: Int) = DockPageLayout(count, perRow = 5, slot = 10f, gap = 2f, width = 58f, height = 22f)

    @Test
    fun rowsAreBalancedAndCentred() {
        assertEquals(Offset(0f, 0f), layout(10).offsetOf(0))
        assertEquals(Offset(48f, 12f), layout(10).offsetOf(9))
        // 7 icons: 4 + 3
        assertEquals(Offset(6f, 0f), layout(7).offsetOf(0))
        assertEquals(Offset(12f, 12f), layout(7).offsetOf(4))
        // A single row sits in the middle of a two row page
        assertEquals(Offset(24f, 6f), layout(1).offsetOf(0))
    }

    @Test
    fun theSlotUnderTheFingerIsFoundAgain() {
        for (count in 1..10) for (index in 0 until count) {
            val center = layout(count).offsetOf(index) + Offset(5f, 5f)
            assertEquals(index, layout(count).indexAt(center))
        }
    }

    @Test
    fun aFingerOutsideTheDockPicksTheNearestSlot() {
        assertEquals(0, layout(7).indexAt(Offset(-500f, -500f)))
        assertEquals(6, layout(7).indexAt(Offset(500f, 500f)))
    }

    @Test
    fun aNewOrderKeepsAppsThatAreNotShownInPlace() {
        assertEquals(
            listOf("c", "gone", "a", "b"),
            mergeDockOrder(listOf("a", "gone", "b", "c"), listOf("c", "a", "b")),
        )
    }
}
