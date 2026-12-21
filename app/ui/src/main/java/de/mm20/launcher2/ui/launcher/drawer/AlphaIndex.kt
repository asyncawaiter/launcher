package de.mm20.launcher2.ui.launcher.drawer

import java.text.Normalizer
import java.util.Locale

/** The section of everything that does not start with a letter: digits, symbols, emoji. */
const val OtherSection = "#"

/**
 * One letter of the index: the [count] items from [start] on all file under [label].
 */
data class AlphaSection(
    val label: String,
    val start: Int,
    val count: Int,
)

/**
 * A list laid out for the app drawer: [items] in the order they are drawn, and the [sections]
 * that the fast-scroll rail jumps between. Every item belongs to exactly one section, and the
 * sections follow each other without gaps.
 */
data class AlphaIndex<T>(
    val items: List<T>,
    val sections: List<AlphaSection>,
) {
    /** The position in [sections] of the section that holds the item at [position], or -1. */
    fun sectionIndexAt(position: Int): Int {
        if (position < 0 || position >= items.size) return -1
        var low = 0
        var high = sections.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (sections[mid].start <= position) low = mid else high = mid - 1
        }
        return low
    }

    companion object {
        fun <T> empty(): AlphaIndex<T> = AlphaIndex(emptyList(), emptyList())
    }
}

/**
 * The index letter of [label]: its first letter in upper case and without accents, so "élan",
 * "Edge" and "eBay" are all under E. Anything that does not start with a letter is under
 * [OtherSection].
 */
fun sectionLabel(label: String): String {
    val trimmed = label.trimStart()
    if (trimmed.isEmpty()) return OtherSection
    val first = trimmed.codePointAt(0)
    if (!Character.isLetter(first)) return OtherSection
    val base = Normalizer.normalize(String(Character.toChars(first)), Normalizer.Form.NFD)
        .uppercase(Locale.ROOT)
    val letter = base.codePointAt(0)
    if (!Character.isLetter(letter)) return OtherSection
    return String(Character.toChars(letter))
}

/**
 * Groups [items] by the first letter of [label].
 *
 * The items are expected in the order they should be read, which is alphabetical. That order is
 * kept inside each section, and the sections come in the order their first item did, except that
 * [OtherSection] always leads. An item that is out of place in the input (a label that sorts by
 * a symbol in front of its letter, say) therefore joins the rest of its letter instead of
 * splitting the index in two.
 */
fun <T> buildAlphaIndex(items: List<T>, label: (T) -> String): AlphaIndex<T> {
    if (items.isEmpty()) return AlphaIndex.empty()

    val groups = LinkedHashMap<String, MutableList<T>>()
    for (item in items) {
        groups.getOrPut(sectionLabel(label(item))) { mutableListOf() }.add(item)
    }

    val ordered = ArrayList<T>(items.size)
    val sections = ArrayList<AlphaSection>(groups.size)
    fun append(letter: String, group: List<T>) {
        sections += AlphaSection(label = letter, start = ordered.size, count = group.size)
        ordered += group
    }
    groups[OtherSection]?.let { append(OtherSection, it) }
    for ((letter, group) in groups) {
        if (letter != OtherSection) append(letter, group)
    }
    return AlphaIndex(items = ordered, sections = sections)
}

/**
 * The section under a finger that is [fraction] of the way down a rail of [count] sections, where
 * 0 is the rail's top and 1 its bottom. A finger that has run past either end stays on the first
 * or last section. -1 when there are no sections.
 */
fun railSectionAt(fraction: Float, count: Int): Int {
    if (count <= 0) return -1
    if (fraction.isNaN()) return 0
    return (fraction * count).toInt().coerceIn(0, count - 1)
}

/**
 * Which of [count] labels a rail with room for only [capacity] of them draws: evenly spread, and
 * always the first and the last. With room for all of them, all of them.
 */
fun railLabelIndices(count: Int, capacity: Int): List<Int> {
    if (count <= 0 || capacity <= 0) return emptyList()
    if (capacity >= count) return List(count) { it }
    if (capacity == 1) return listOf(0)
    val step = (count - 1).toFloat() / (capacity - 1)
    return List(capacity) { Math.round(it * step) }.distinct()
}

/**
 * Vertical top offset that anchors a rail of [railHeight] to the bottom thumb zone of a viewport
 * of [availableHeight], keeping [bottomMargin] clear above the bottom deck. Never negative.
 */
fun railBottomAnchoredTop(
    availableHeight: Float,
    railHeight: Float,
    bottomMargin: Float = 0f,
): Float = (availableHeight - railHeight - bottomMargin).coerceAtLeast(0f)

/**
 * Ergonomic wave factor (`0f..1f`) for a rail label at [labelIndex] while the user scrubs over
 * [scrubbedIndex], gently lifting the active letter and its immediate neighbors away from the thumb.
 */
fun railWaveFactor(labelIndex: Int, scrubbedIndex: Int): Float {
    if (scrubbedIndex < 0) return 0f
    return when (kotlin.math.abs(labelIndex - scrubbedIndex)) {
        0 -> 1f
        1 -> 0.55f
        2 -> 0.22f
        else -> 0f
    }
}
