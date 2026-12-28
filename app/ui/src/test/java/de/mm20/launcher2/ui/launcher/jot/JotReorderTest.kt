package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Test

class JotReorderTest {
    private val heights = mapOf("a" to 40, "b" to 60, "c" to 40)
    private val abc = listOf("a", "b", "c")

    @Test
    fun rowPassesANeighbourOnceItCoversHalfOfIt() {
        assertEquals(abc to 30f, jotReorder(abc, "a", 30f, heights))
        assertEquals(listOf("b", "a", "c") to -29f, jotReorder(abc, "a", 31f, heights))
        assertEquals(listOf("b", "c", "a") to 0f, jotReorder(abc, "a", 100f, heights))
        assertEquals(listOf("c", "a", "b") to 0f, jotReorder(abc, "c", -100f, heights))
        // Past the end, and next to a row that is off screen.
        assertEquals(abc to 500f, jotReorder(abc, "c", 500f, heights))
        assertEquals(abc to 500f, jotReorder(abc, "a", 500f, mapOf("a" to 40)))
    }

    @Test
    fun orderSticksAcrossBucketsAndNewJotsStillLandLast() {
        val tasks = listOf(
            JotTask(id = "a", createdAt = 1),
            JotTask(id = "b", createdAt = 1),
            JotTask(id = "c", createdAt = 3, bucket = JotBucket.Today),
            JotTask(id = "other", createdAt = 2, pinned = true),
        )
        val moved = tasks.reordered(listOf("c", "b", "a")) + JotTask(id = "new", createdAt = 10)

        val model = JotBoardModel.from(moved)
        assertEquals(listOf("c", "b", "a", "new"), model.today.map { it.id })
        assertEquals(null, model.pinned.single().sortAt)
    }

    @Test
    fun pinnedShowsHighestPlaceFirst() {
        val tasks = abc.mapIndexed { i, id -> JotTask(id = id, createdAt = i.toLong(), pinned = true) }
        assertEquals(listOf("c", "b", "a"), JotBoardModel.from(tasks).untimedPinned.map { it.id })
        // Dropped as b, c, a from top to bottom.
        assertEquals(
            listOf("b", "c", "a"),
            JotBoardModel.from(tasks.reordered(listOf("a", "c", "b"))).untimedPinned.map { it.id },
        )
    }

    @Test
    fun editFromAnotherDeviceKeepsThePlace() {
        val local = JotTask(id = "a", createdAt = 1, updatedAt = 1, sortAt = 7)
        val merged = mergeJotSyncState(
            localBoard = listOf(local),
            localArchive = emptyList(),
            localTombstones = emptyMap(),
            remote = listOf(local.copy(text = "Renamed", updatedAt = 2, sortAt = null)),
            nowMillis = 3,
        )
        assertEquals("Renamed" to 7L, merged.board.single().let { it.text to it.sortAt })
    }
}
