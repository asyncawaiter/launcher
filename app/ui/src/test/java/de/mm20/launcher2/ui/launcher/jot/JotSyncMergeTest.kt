package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JotSyncMergeTest {

    @Test
    fun remoteNewAlarmTaskAddsToBoardAndArmsAlarm() {
        val now = 2_000_000_000_000L
        val remote = JotTask(
            id = "r1",
            text = "Take meds",
            createdAt = now - 1_000L,
            updatedAt = now,
            dueAt = now + 3_600_000L,
            alertTier = JotAlertTier.Alarm,
        )

        val result = mergeJotSyncState(
            localBoard = emptyList(),
            localArchive = emptyList(),
            localTombstones = emptyMap(),
            remote = listOf(remote),
            nowMillis = now,
        )

        assertTrue(result.boardChanged)
        assertEquals(listOf("r1"), result.board.map { it.id })
        assertEquals(listOf("r1"), result.alarmsToSync.map { it.id })
        assertTrue(result.alarmsToCancel.isEmpty())
    }

    @Test
    fun staleRemoteUpdateDoesNotOverwriteNewerLocalEdit() {
        val now = 2_000_000_000_000L
        val local = JotTask(
            id = "t1",
            text = "Local newer edit",
            createdAt = now - 10_000L,
            updatedAt = now + 5_000L,
        )
        val staleRemote = local.copy(
            text = "Stale remote text",
            updatedAt = now,
        )

        val result = mergeJotSyncState(
            localBoard = listOf(local),
            localArchive = emptyList(),
            localTombstones = emptyMap(),
            remote = listOf(staleRemote),
            nowMillis = now,
        )

        assertFalse(result.boardChanged)
        assertEquals("Local newer edit", result.board.single().text)
    }

    @Test
    fun remoteArchiveMovesTaskOutOfBoardAndCancelsAlarm() {
        val now = 2_000_000_000_000L
        val local = JotTask(
            id = "t1",
            text = "Call bank",
            createdAt = now - 10_000L,
            updatedAt = now - 5_000L,
            pinned = true,
            dueAt = now + 3_600_000L,
            alertTier = JotAlertTier.Alarm,
        )
        val remoteArchived = local.copy(
            archivedAt = now,
            updatedAt = now,
        )

        val result = mergeJotSyncState(
            localBoard = listOf(local),
            localArchive = emptyList(),
            localTombstones = emptyMap(),
            remote = listOf(remoteArchived),
            nowMillis = now,
        )

        assertTrue(result.boardChanged)
        assertTrue(result.archiveChanged)
        assertTrue(result.board.isEmpty())
        assertEquals(listOf("t1"), result.archive.map { it.id })
        assertFalse(result.archive.single().pinned)
        assertEquals(listOf("t1"), result.alarmsToCancel)
    }

    @Test
    fun remoteDeleteTombstoneRemovesFromBoardAndArchiveAndCancelsAlarm() {
        val now = 2_000_000_000_000L
        val local = JotTask(
            id = "t1",
            text = "Delete me",
            createdAt = now - 10_000L,
            updatedAt = now - 5_000L,
            dueAt = now + 600_000L,
            alertTier = JotAlertTier.Nudge,
        )
        val remoteDeleted = local.copy(
            deletedAt = now,
            updatedAt = now,
        )

        val result = mergeJotSyncState(
            localBoard = listOf(local),
            localArchive = emptyList(),
            localTombstones = emptyMap(),
            remote = listOf(remoteDeleted),
            nowMillis = now,
        )

        assertTrue(result.boardChanged)
        assertTrue(result.tombstonesChanged)
        assertTrue(result.board.isEmpty())
        assertEquals(now, result.tombstones["t1"])
        assertEquals(listOf("t1"), result.alarmsToCancel)
    }

    @Test
    fun remoteUnarchiveMovesBackToBoardAndReArmsAlarm() {
        val now = 2_000_000_000_000L
        val archived = JotTask(
            id = "t1",
            text = "Renew passport",
            createdAt = now - 50_000L,
            updatedAt = now - 10_000L,
            archivedAt = now - 10_000L,
        )
        val restored = archived.copy(
            archivedAt = null,
            dueAt = now + 7_200_000L,
            alertTier = JotAlertTier.Alarm,
            updatedAt = now,
        )

        val result = mergeJotSyncState(
            localBoard = emptyList(),
            localArchive = listOf(archived),
            localTombstones = emptyMap(),
            remote = listOf(restored),
            nowMillis = now,
        )

        assertTrue(result.boardChanged)
        assertTrue(result.archiveChanged)
        assertTrue(result.archive.isEmpty())
        assertEquals(listOf("t1"), result.board.map { it.id })
        assertEquals(listOf("t1"), result.alarmsToSync.map { it.id })
    }
}
