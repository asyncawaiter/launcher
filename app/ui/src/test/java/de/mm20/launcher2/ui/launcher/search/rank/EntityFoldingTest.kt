package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.rank.EntityFolding.Conversation
import de.mm20.launcher2.ui.launcher.search.rank.EntityFolding.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EntityFoldingTest {

    // region A contact and its conversations

    @Test
    fun `a conversation named like a contact is folded into the contact`() {
        val folds = EntityFolding.foldConversations(
            people = listOf(Person("contact:dad", "Dad", listOf("+91 98765 43210"))),
            conversations = listOf(Conversation("shortcut:messages-dad", "Dad")),
        )
        assertEquals(mapOf("contact:dad" to listOf("shortcut:messages-dad")), folds)
    }

    @Test
    fun `names are compared without case, accents or stray spaces`() {
        val folds = EntityFolding.foldConversations(
            people = listOf(Person("contact:renee", "Renée  Dubois")),
            conversations = listOf(Conversation("shortcut:1", " renee dubois ")),
        )
        assertEquals(mapOf("contact:renee" to listOf("shortcut:1")), folds)
    }

    @Test
    fun `every conversation with the contact is folded, in the order given`() {
        val folds = EntityFolding.foldConversations(
            people = listOf(Person("contact:dad", "Dad")),
            conversations = listOf(
                Conversation("shortcut:whatsapp-dad", "Dad"),
                Conversation("shortcut:messages-dad", "Dad"),
                Conversation("shortcut:maps-home", "Home"),
            ),
        )
        assertEquals(mapOf("contact:dad" to listOf("shortcut:whatsapp-dad", "shortcut:messages-dad")), folds)
    }

    @Test
    fun `a conversation that is only similar to a contact keeps its own row`() {
        val folds = EntityFolding.foldConversations(
            people = listOf(Person("contact:dad", "Dad"), Person("contact:daddy", "Daddy's Bakery")),
            conversations = listOf(Conversation("shortcut:1", "Dad's group"), Conversation("shortcut:2", "Daddy")),
        )
        assertTrue(folds.isEmpty())
    }

    @Test
    fun `two different people with one name are both kept, and the conversation is not guessed at`() {
        val folds = EntityFolding.foldConversations(
            people = listOf(
                Person("contact:rahul-1", "Rahul", listOf("+91 98765 43210")),
                Person("contact:rahul-2", "Rahul", listOf("+91 91234 56789")),
            ),
            conversations = listOf(Conversation("shortcut:rahul", "Rahul")),
        )
        // Whose conversation it is cannot be told, so it stays a row of its own.
        assertTrue(folds.isEmpty())
    }

    @Test
    fun `one person saved twice gets the conversation on the better of the two`() {
        val folds = EntityFolding.foldConversations(
            // Best first. The same number, written two ways.
            people = listOf(
                Person("contact:dad-google", "Dad", listOf("+91 98765 43210")),
                Person("contact:dad-sim", "Dad", listOf("098765 43210", "011 2345 6789")),
            ),
            conversations = listOf(Conversation("shortcut:dad", "Dad")),
        )
        assertEquals(mapOf("contact:dad-google" to listOf("shortcut:dad")), folds)
    }

    @Test
    fun `namesakes without a number in common are different people`() {
        val noNumbers = EntityFolding.foldConversations(
            people = listOf(Person("contact:a", "Priya"), Person("contact:b", "Priya")),
            conversations = listOf(Conversation("shortcut:priya", "Priya")),
        )
        assertTrue(noNumbers.isEmpty())

        val threeWithOneStranger = EntityFolding.foldConversations(
            people = listOf(
                Person("contact:a", "Priya", listOf("98765 43210")),
                Person("contact:b", "Priya", listOf("+91 98765 43210")),
                Person("contact:c", "Priya", listOf("91234 56789")),
            ),
            conversations = listOf(Conversation("shortcut:priya", "Priya")),
        )
        assertTrue(threeWithOneStranger.isEmpty())
    }

    @Test
    fun `nothing is folded without contacts or without conversations`() {
        assertTrue(EntityFolding.foldConversations(emptyList(), listOf(Conversation("s", "Dad"))).isEmpty())
        assertTrue(EntityFolding.foldConversations(listOf(Person("c", "Dad")), emptyList()).isEmpty())
        assertTrue(
            EntityFolding.foldConversations(listOf(Person("c", "…")), listOf(Conversation("s", "!!"))).isEmpty()
        )
    }

    // endregion

    // region An app and its shortcuts

    @Test
    fun `an app's chips are the shortcuts the query found, then its own, none twice`() {
        val chips = EntityFolding.appChips(
            found = listOf("camera", "new-chat"),
            favourites = listOf("new-chat", "status", "calls", "settings"),
        ) { it }
        assertEquals(listOf("camera", "new-chat", "status", "calls"), chips)
    }

    @Test
    fun `an app offers no more chips than its card has room for`() {
        val chips = EntityFolding.appChips(found = (1..9).map { "s$it" }, favourites = emptyList()) { it }
        assertEquals(EntityFolding.MaxAppChips, chips.size)
        assertEquals(listOf("a", "b"), EntityFolding.appChips(listOf("a"), listOf("b", "c"), limit = 2) { it })
        assertTrue(EntityFolding.appChips(emptyList<String>(), emptyList()) { it }.isEmpty())
    }

    // endregion

    // region Bursts of files

    private data class Shot(val name: String, val folder: String?, val modified: Long?, val machine: Boolean = true)

    private val utc = ZoneId.of("UTC")
    private fun at(day: String, hour: Int) =
        LocalDate.parse(day).atStartOfDay(utc).toInstant().toEpochMilli() + hour * 60 * 60 * 1000L

    private fun rows(files: List<Shot>, zone: ZoneId = utc) = EntityFolding.groupBursts(
        files = files,
        id = { it.name },
        isMachineNamed = { it.machine },
        folder = { it.folder },
        modified = { it.modified },
        zone = zone,
    )

    @Test
    fun `files a program named, from one folder and one day, become one row`() {
        val shots = (1..5).map { Shot("Screenshot_$it.png", "/sdcard/Pictures/Screenshots", at("2026-12-17", 8 + it)) }
        val rows = rows(shots)
        assertEquals(1, rows.size)
        val burst = rows.single() as FileRow.Burst
        assertEquals(shots, burst.files)
        assertEquals("/sdcard/Pictures/Screenshots", burst.folder)
        assertEquals(LocalDate.parse("2026-12-17").toEpochDay(), burst.day)
    }

    @Test
    fun `two files are not a burst`() {
        val shots = (1..2).map { Shot("IMG_$it.jpg", "/sdcard/DCIM/Camera", at("2026-12-17", 9)) }
        assertEquals(shots.map { it.name }, rows(shots).map { (it as FileRow.Single).file.name })
        assertEquals(EntityFolding.MinBurstSize, 3)
    }

    @Test
    fun `a file a person named is never part of a burst`() {
        val day = at("2026-12-17", 9)
        val files = listOf(
            Shot("IMG_1.jpg", "/sdcard/DCIM/Camera", day),
            Shot("Passport scan.jpg", "/sdcard/DCIM/Camera", day, machine = false),
            Shot("IMG_2.jpg", "/sdcard/DCIM/Camera", day),
            Shot("IMG_3.jpg", "/sdcard/DCIM/Camera", day),
        )
        val rows = rows(files)
        // The burst stands where its first file was, and the named file keeps its place after it.
        assertEquals(2, rows.size)
        assertEquals(listOf("IMG_1.jpg", "IMG_2.jpg", "IMG_3.jpg"), (rows[0] as FileRow.Burst).files.map { it.name })
        assertEquals("Passport scan.jpg", (rows[1] as FileRow.Single).file.name)
    }

    @Test
    fun `another folder or another day is another burst`() {
        val files = buildList {
            repeat(3) { add(Shot("IMG_a$it.jpg", "/sdcard/DCIM/Camera", at("2026-12-17", 9))) }
            repeat(3) { add(Shot("IMG_b$it.jpg", "/sdcard/DCIM/Camera", at("2026-12-16", 9))) }
            repeat(3) { add(Shot("IMG_c$it.jpg", "/sdcard/Pictures/Screenshots", at("2026-12-17", 9))) }
        }
        val rows = rows(files)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it is FileRow.Burst && it.files.size == 3 })
        assertEquals(3, rows.map { it.key }.distinct().size)
    }

    @Test
    fun `the day is the user's own, not a day in UTC`() {
        // 22:00, 23:00 and 01:00 UTC are one evening in New York and two days in Kolkata.
        val files = listOf(
            Shot("IMG_1.jpg", "/dcim", at("2026-12-17", 22)),
            Shot("IMG_2.jpg", "/dcim", at("2026-12-17", 23)),
            Shot("IMG_3.jpg", "/dcim", at("2026-12-18", 1)),
        )
        assertEquals(1, rows(files, ZoneId.of("America/New_York")).size)
        assertEquals(3, rows(files, utc).size)
    }

    @Test
    fun `a file whose folder or date is not known stands alone`() {
        val day = at("2026-12-17", 9)
        val files = listOf(
            Shot("IMG_1.jpg", null, day),
            Shot("IMG_2.jpg", "", day),
            Shot("IMG_3.jpg", "/dcim", null),
            Shot("IMG_4.jpg", "/dcim", 0L),
        )
        assertEquals(4, rows(files).size)
        assertTrue(rows(files).all { it is FileRow.Single })
        assertTrue(rows(emptyList()).isEmpty())
    }

    @Test
    fun `the order of the list is kept around a burst`() {
        val day = at("2026-12-17", 9)
        val files = listOf(
            Shot("Lease.pdf", "/sdcard/Download", day, machine = false),
            Shot("IMG_1.jpg", "/dcim", day),
            Shot("Notes.txt", "/sdcard/Documents", day, machine = false),
            Shot("IMG_2.jpg", "/dcim", day),
            Shot("IMG_3.jpg", "/dcim", day),
            Shot("VID_9.mp4", "/sdcard/Movies", day),
        )
        val rows = rows(files)
        assertEquals(
            listOf("Lease.pdf", "burst", "Notes.txt", "VID_9.mp4"),
            rows.map { if (it is FileRow.Single) it.file.name else "burst" },
        )
        assertEquals(rows.size, rows.map { it.key }.distinct().size)
    }

    // endregion
}
