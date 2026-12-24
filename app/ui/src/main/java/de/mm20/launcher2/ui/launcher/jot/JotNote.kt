package de.mm20.launcher2.ui.launcher.jot

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class JotChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val done: Boolean = false,
)

/** Everything Search can find in a jot besides its title. */
internal val JotTask.detailLines: List<String>
    get() = note.orEmpty().lines().filter { it.isNotBlank() } + checklist.map { it.text }

internal fun JotTask.matches(query: String): Boolean =
    text.contains(query, ignoreCase = true) || detailLines.any { it.contains(query, ignoreCase = true) }

/**
 * The words around the first mention of [query] in the note or checklist, to show why a jot was
 * found. Null when its title already shows that.
 */
internal fun JotTask.excerpt(query: String): String? {
    val words = query.trim().split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty() || words.all { text.contains(it, ignoreCase = true) }) return null
    val wanted = listOf(query.trim()) + words.filterNot { text.contains(it, ignoreCase = true) }
    return wanted.firstNotNullOfOrNull { word ->
        val line = detailLines.firstOrNull { it.contains(word, ignoreCase = true) } ?: return@firstNotNullOfOrNull null
        val around = line.trim().split(Regex("\\s+"))
        val at = around.indexOfFirst { it.contains(word.substringBefore(' '), ignoreCase = true) }.coerceAtLeast(0)
        around.subList((at - 4).coerceAtLeast(0), (at + 8).coerceAtMost(around.size)).joinToString(" ")
    }
}

internal object JotNotes {
    data class Link(val start: Int, val end: Int, val url: String)

    private val linkRegex = Regex("""(?i)(?<![\w@])(?:https?://|www\.)[^\s<>"]+""")
    private val bulletRegex = Regex("""^\s*(?:[-*•]\s+)?(?:\[([ xX])]\s*)?(.*)$""")

    /** Web addresses in [text], without the punctuation of the sentence around them. */
    fun links(text: String): List<Link> = linkRegex.findAll(text).mapNotNull { match ->
        val address = trimTrailing(match.value)
        if (address.substringAfter("://").removePrefix("www.").none { it.isLetterOrDigit() }) return@mapNotNull null
        Link(
            start = match.range.first,
            end = match.range.first + address.length,
            url = if (address.startsWith("www.", ignoreCase = true)) "https://$address" else address,
        )
    }.toList()

    private fun trimTrailing(raw: String): String {
        var address = raw
        while (address.isNotEmpty()) {
            val last = address.last()
            val stray = when (last) {
                '.', ',', ';', ':', '!', '?', '\'', '*' -> true
                // Part of the address when it closes a bracket inside it, as on Wikipedia.
                ')' -> address.count { it == ')' } > address.count { it == '(' }
                ']' -> address.count { it == ']' } > address.count { it == '[' }
                else -> false
            }
            if (!stray) break
            address = address.dropLast(1)
        }
        return address
    }

    /** One item per line. Bullets and `[x]` boxes are read, so [toNote] and back loses nothing. */
    fun toChecklist(note: String): List<JotChecklistItem> = note.lines().mapNotNull { line ->
        val (box, text) = bulletRegex.matchEntire(line)?.destructured ?: return@mapNotNull null
        if (text.isBlank()) null else JotChecklistItem(text = text.trim(), done = box.equals("x", ignoreCase = true))
    }

    fun toNote(items: List<JotChecklistItem>): String =
        items.joinToString("\n") { "- [${if (it.done) "x" else " "}] ${it.text}" }

    /** Drops empty items and gives every line of a pasted list an item of its own. */
    fun tidy(items: List<JotChecklistItem>): List<JotChecklistItem> = items.flatMap { item ->
        item.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { index, line ->
            if (index == 0) item.copy(text = line) else JotChecklistItem(text = line, done = item.done)
        }
    }
}

/**
 * Puts what changed between [base] and [edited] onto [current]. An editor can stay open while the
 * jot is ticked off, snoozed or synced, and none of that may be undone by saving the note.
 */
internal fun mergeJotEdit(base: JotTask, edited: JotTask, current: JotTask): JotTask {
    val scheduled = if (edited.schedule == base.schedule) current else current.withSchedule(edited.schedule)
    return scheduled.copy(
        text = if (edited.text == base.text) current.text else edited.text,
        note = if (edited.note == base.note) current.note else edited.note,
        checklist = if (edited.checklist == base.checklist) current.checklist else edited.checklist,
        bucket = if (edited.bucket == base.bucket) current.bucket else edited.bucket,
        pinned = if (edited.pinned == base.pinned) current.pinned else edited.pinned,
        alertTier = if (edited.alertTier == base.alertTier) scheduled.alertTier else edited.alertTier,
    )
}
