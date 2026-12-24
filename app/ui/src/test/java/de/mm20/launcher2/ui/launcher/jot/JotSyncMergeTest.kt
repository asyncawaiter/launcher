package de.mm20.launcher2.ui.launcher.jot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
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

    private val now = 2_000_000_000_000L
    private val wire = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    private val detailKeys =
        setOf("note", "checklist", "endAt", "allDay", "remindBeforeMinutes", "repeat", "snoozedUntil")

    private val rich = JotTask(
        id = "t",
        text = "Trip",
        createdAt = 1,
        updatedAt = now - 10_000,
        dueAt = now + 3_600_000L,
        alertTier = JotAlertTier.Nudge,
        note = "Bring tickets",
        checklist = listOf(JotChecklistItem("i", "Passport", done = true)),
        endAt = now + 7_200_000L,
        remindBeforeMinutes = 30,
        repeat = JotRepeat(JotRepeatUnit.Day),
    )

    private fun json(task: JotTask) = wire.encodeToJsonElement(JotTask.serializer(), task).jsonObject

    /** The record as a server from before these fields sends it back. */
    private fun legacyJson(task: JotTask) = JsonObject(json(task).filterKeys { it !in detailKeys })

    private fun merge(changes: List<JsonObject>, local: JotTask = rich, detailsUploaded: Boolean = true): JotSyncMergeResult {
        val (remote, legacyIds) = decodeSyncChanges(wire, changes, detailsUploaded)
        return mergeJotSyncState(listOf(local), emptyList(), emptyMap(), remote, now, legacyIds = legacyIds)
    }

    @Test
    fun richFieldsSurviveTheWire() {
        val (tasks, legacy) = decodeSyncChanges(wire, listOf(json(rich)))
        assertEquals(listOf(rich), tasks)
        assertTrue(legacy.isEmpty())
    }

    @Test
    fun aRecordFromAnOldServerKeepsLocalDetails() {
        val edited = rich.copy(text = "Trip to Goa", updatedAt = now)
        assertEquals(edited, merge(listOf(legacyJson(edited))).board.single())
    }

    @Test
    fun anOldClientMovingTheTimeTakesTheDurationAlong() {
        val moved = rich.copy(dueAt = rich.dueAt!! + 60_000L, updatedAt = now)
        val result = merge(listOf(legacyJson(moved))).board.single()
        assertEquals(rich.endAt!! + 60_000L, result.endAt)
        assertEquals(rich.note, result.note)
        assertEquals(JotRepeatUnit.Day, result.repeat?.unit)
    }

    @Test
    fun clearedDetailsFromANewServerAreCleared() {
        val cleared = rich.copy(note = null, checklist = emptyList(), repeat = null, updatedAt = now)
        assertEquals(cleared, merge(listOf(json(cleared))).board.single())
    }

    @Test
    fun emptyDetailsDoNotWipeNotesTheServerHasNeverSeen() {
        // Right after the server was upgraded, and the title was changed on another device first.
        val bare = JotTask(id = "t", text = "Renamed", createdAt = 1, updatedAt = now, dueAt = rich.dueAt, alertTier = JotAlertTier.Nudge)
        val result = merge(listOf(json(bare)), detailsUploaded = false).board.single()
        assertEquals("Renamed", result.text)
        assertEquals(rich.note, result.note)
        assertEquals(rich.checklist, result.checklist)
        assertEquals(rich.repeat, result.repeat)
    }

    @Test
    fun aRepeatingJotFinishedElsewhereMovesOnHere() {
        val finished = rich.copy(completedAt = now - 1_000L, updatedAt = now)
        listOf(json(finished), legacyJson(finished)).forEach { record ->
            val result = merge(listOf(record))
            val open = result.board.single { !it.isCompleted }
            val done = result.board.single { it.isCompleted }
            assertEquals("t", open.id)
            assertTrue(open.dueAt!! > rich.dueAt!!)
            assertEquals(rich.note, open.note)
            assertFalse(open.checklist.single().done)
            assertEquals(rich.dueAt, done.dueAt)
            assertTrue(result.advancedRepeats)
            assertEquals(listOf("t"), result.alarmsToSync.map { it.id })
            // Newer than what it came from, so the server takes it.
            assertTrue(open.updatedAt > finished.updatedAt)
        }
    }

    @Test
    fun nullsFromTheServerFallBackToDefaults() {
        val record = JsonObject(json(rich) + mapOf("allDay" to JsonNull, "remindBeforeMinutes" to JsonNull, "repeat" to JsonNull))
        val task = decodeSyncChanges(wire, listOf(record)).first.single()
        assertEquals(Triple(false, 0, null), Triple(task.allDay, task.remindBeforeMinutes, task.repeat))
    }
}
