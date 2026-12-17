package de.mm20.launcher2.ui.launcher.search.rank

import java.time.Instant
import java.time.ZoneId

/**
 * A row in a list of files: one file, or a run of files a program named, from the same folder and
 * the same day, shown as one row until it is opened.
 */
sealed interface FileRow<out T> {
    val key: String

    data class Single<T>(override val key: String, val file: T) : FileRow<T>

    /**
     * @param folder the folder every file of the burst is in.
     * @param day the day they are from, as days since 1970 in the user's time zone.
     * @param files the files, in the order they were given.
     */
    data class Burst<T>(
        override val key: String,
        val folder: String,
        val day: Long,
        val files: List<T>,
    ) : FileRow<T>
}

/**
 * Puts results that are the same thing to the user in one place, before they are laid out:
 * a conversation with a contact belongs to the contact, an app's shortcuts belong to the app, and
 * forty photos from one afternoon are one row.
 */
object EntityFolding {

    /** A contact a conversation could belong to. */
    data class Person(val id: String, val name: String, val phoneNumbers: List<String> = emptyList())

    /** A shortcut that could be a conversation. */
    data class Conversation(val id: String, val label: String)

    /** A burst is at least this many files. Two photos are two photos. */
    const val MinBurstSize = 3

    /** An app's hero card offers this many of its shortcuts. */
    const val MaxAppChips = 4

    /** The digits of a number that say whose it is, whatever country code is written before them. */
    private const val SignificantDigits = 9

    /**
     * Decides which conversation shortcuts are folded into which contact, by contact id.
     *
     * A shortcut named exactly like a contact that matched is that contact's conversation: it is
     * offered on the contact instead of taking a row of its own. When several contacts share the
     * name, it goes to the best of them if they are plainly one person saved more than once (they
     * share a number). If they are different people there is no telling whose conversation it is,
     * so the shortcut keeps its own row. A contact is never removed, whatever is folded.
     *
     * @param people the contacts that matched, best first.
     */
    fun foldConversations(
        people: List<Person>,
        conversations: List<Conversation>,
    ): Map<String, List<String>> {
        if (people.isEmpty() || conversations.isEmpty()) return emptyMap()
        val byName = people.groupBy { nameKey(it.name) }
        val folded = LinkedHashMap<String, MutableList<String>>()
        for (conversation in conversations) {
            val key = nameKey(conversation.label)
            if (key.isEmpty()) continue
            val namesakes = byName[key] ?: continue
            val owner = when {
                namesakes.size == 1 -> namesakes.first()
                isOnePerson(namesakes) -> namesakes.first()
                else -> null
            } ?: continue
            folded.getOrPut(owner.id) { mutableListOf() } += conversation.id
        }
        return folded
    }

    private fun nameKey(name: String): String = Folded.of(name).text

    /** True if every one of [people] shares a phone number with the first. */
    private fun isOnePerson(people: List<Person>): Boolean {
        val numbers = people.first().phoneNumbers.mapNotNullTo(HashSet()) { numberKey(it) }
        if (numbers.isEmpty()) return false
        return people.drop(1).all { person -> person.phoneNumbers.any { numberKey(it) in numbers } }
    }

    private fun numberKey(number: String): String? {
        val digits = number.filter { it.isDigit() }
        return digits.takeLast(SignificantDigits).takeIf { it.length >= MinNumberDigits }
    }

    private const val MinNumberDigits = 5

    /**
     * The shortcuts an app's hero card offers: the ones the query found first, then the app's
     * own favourites, [limit] at most and none twice.
     *
     * @param found the app's shortcuts among the results, best first.
     * @param favourites the shortcuts the app itself puts first.
     * @param key what makes two shortcuts the same one.
     */
    fun <T> appChips(found: List<T>, favourites: List<T>, limit: Int = MaxAppChips, key: (T) -> String): List<T> {
        val seen = HashSet<String>()
        val chips = ArrayList<T>(limit)
        for (shortcut in found + favourites) {
            if (chips.size >= limit) break
            if (seen.add(key(shortcut))) chips += shortcut
        }
        return chips
    }

    /**
     * Turns a list of files into rows. Files a program named ([isMachineNamed]) that are from the
     * same folder and the same calendar day become one [FileRow.Burst], placed where the first of
     * them was, when there are at least [minSize]. Every other file keeps a row of its own, and
     * the order of the list is kept.
     *
     * @param id unique per file.
     * @param folder the folder a file is in, or null if it is not known.
     * @param modified when a file was last changed, in milliseconds, or null if it is not known.
     */
    fun <T> groupBursts(
        files: List<T>,
        id: (T) -> String,
        isMachineNamed: (T) -> Boolean,
        folder: (T) -> String?,
        modified: (T) -> Long?,
        zone: ZoneId = ZoneId.systemDefault(),
        minSize: Int = MinBurstSize,
    ): List<FileRow<T>> {
        data class BurstKey(val folder: String, val day: Long)

        fun burstKey(file: T): BurstKey? {
            if (!isMachineNamed(file)) return null
            val path = folder(file)?.takeIf { it.isNotBlank() } ?: return null
            val time = modified(file)?.takeIf { it > 0L } ?: return null
            return BurstKey(path, Instant.ofEpochMilli(time).atZone(zone).toLocalDate().toEpochDay())
        }

        val keys = files.map { burstKey(it) }
        val bursts = LinkedHashMap<BurstKey, MutableList<T>>()
        for ((index, file) in files.withIndex()) {
            val key = keys[index] ?: continue
            bursts.getOrPut(key) { mutableListOf() } += file
        }

        val rows = ArrayList<FileRow<T>>(files.size)
        val placed = HashSet<BurstKey>()
        for ((index, file) in files.withIndex()) {
            val key = keys[index]
            val members = key?.let { bursts[it] }
            if (key == null || members == null || members.size < minSize) {
                rows += FileRow.Single(id(file), file)
            } else if (placed.add(key)) {
                rows += FileRow.Burst("burst:${key.folder}:${key.day}", key.folder, key.day, members)
            }
        }
        return rows
    }
}
