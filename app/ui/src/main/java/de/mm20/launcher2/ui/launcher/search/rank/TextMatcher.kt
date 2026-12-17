package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import java.text.Normalizer

/**
 * Text reduced to what matching compares: lower case, without accents, and with every run of
 * anything that is not a letter or a digit turned into one space. It remembers where each of its
 * characters came from, so a match can be shown on the text as it was written.
 *
 * @param text the folded text. Words are separated by single spaces, with none at either end.
 * @param wordStarts where each word starts in [text].
 * @param humpStarts where a word of a camel-case name starts inside a written word: the `T` of
 * `YouTube`.
 */
internal class Folded private constructor(
    private val source: String,
    val text: String,
    private val origin: IntArray,
    val wordStarts: IntArray,
    val humpStarts: IntArray,
) {
    val isEmpty: Boolean get() = text.isEmpty()

    /** [text] without its spaces: how much was actually typed. */
    val length: Int by lazy(LazyThreadSafetyMode.NONE) { text.count { it != ' ' } }

    val tokens: List<String> by lazy(LazyThreadSafetyMode.NONE) { if (isEmpty) emptyList() else text.split(' ') }

    /** Where the word that starts at [start] ends, exclusive. */
    fun wordEnd(start: Int): Int {
        val space = text.indexOf(' ', start)
        return if (space < 0) text.length else space
    }

    /**
     * The places an acronym of the text reads from: the first letter of every word and of every
     * camel-case hump, and every letter of a short word written in capitals, which is an acronym
     * already (`YT` in `YT Music`).
     */
    val initialStarts: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        val starts = ArrayList<Int>()
        for (start in wordStarts) {
            val end = wordEnd(start)
            val written = source.substring(origin[start], origin[end - 1] + 1)
            if (end - start in 2..MaxAcronymWord && written.all { it.isUpperCase() }) {
                for (i in start until end) starts += i
            } else {
                starts += start
                for (hump in humpStarts) if (hump in (start + 1) until end) starts += hump
            }
        }
        starts.toIntArray()
    }

    /** The stretch of the written text that `[from, until)` of [text] was folded from. */
    fun written(from: Int, until: Int): IntRange = origin[from]..origin[until - 1]

    companion object {
        private const val MaxAcronymWord = 4

        fun of(source: String): Folded {
            val text = StringBuilder(source.length)
            val origin = ArrayList<Int>(source.length)
            val words = ArrayList<Int>()
            val humps = ArrayList<Int>()
            var gap = false
            var previous = ' '
            for (i in source.indices) {
                val c = source[i]
                if (!c.isLetterOrDigit()) {
                    // An accent written as a character of its own belongs to the letter before it.
                    if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) gap = true
                    continue
                }
                val folded = if (c.code < 0x80) null else foldWide(c)
                if (folded != null && folded.isEmpty()) continue
                when {
                    text.isEmpty() -> words += 0
                    gap -> {
                        text.append(' ')
                        origin += i
                        words += text.length
                    }

                    previous.isLowerCase() && c.isUpperCase() -> humps += text.length
                }
                gap = false
                previous = c
                if (folded == null) {
                    text.append(c.lowercaseChar())
                    origin += i
                } else {
                    for (part in folded) {
                        text.append(part)
                        origin += i
                    }
                }
            }
            return Folded(source, text.toString(), origin.toIntArray(), words.toIntArray(), humps.toIntArray())
        }

        /** A character outside ASCII, lower case and without its accents. */
        private fun foldWide(c: Char): String {
            val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            val base = decomposed.filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            return base.lowercase()
        }
    }
}

/**
 * Which kinds of match a query of a given length may make. The shorter the query, the more
 * literally it has to be met: two letters name the start of something, and only a word of five or
 * more is long enough to tell a slip of the finger from a different word.
 *
 * @param length how many letters and digits were typed.
 * @param humps a query may start at a camel-case hump (`tube` in `YouTube`).
 * @param initials a query may be the acronym of the text (`ytm` for `YT Music`). Apps only: any
 * three letters are the initials of some sentence.
 * @param substring a query may sit in the middle of a word.
 * @param typo a query may be one or two slips away from a word.
 */
internal class MatchPolicy(
    val length: Int,
    val humps: Boolean,
    val initials: Boolean,
    val substring: Boolean,
    val typo: Boolean,
) {
    /** How many slips a typo may have. */
    val maxEdits: Int get() = if (length >= LongQueryLength) 2 else 1

    fun withoutSubstring(): MatchPolicy = MatchPolicy(length, humps, initials, substring = false, typo)

    companion object {
        /** Up to this length a query matches at the start of the text or of one of its words only. */
        const val ShortQueryLength = 2

        /** From this length a query may be a typo. */
        const val TypoQueryLength = 5

        /** From this length a typo may have two slips. */
        const val LongQueryLength = 8

        /**
         * @param kind what is being matched. Files are found by the start of a word of their name
         * and nothing looser; only apps are found by their initials.
         */
        fun of(length: Int, kind: ResultKind?): MatchPolicy {
            val beyondShort = length > ShortQueryLength
            val named = kind != ResultKind.File
            return MatchPolicy(
                length = length,
                humps = beyondShort,
                initials = beyondShort && kind == ResultKind.App,
                substring = beyondShort && named,
                typo = length >= TypoQueryLength && named,
            )
        }
    }
}

/**
 * How a query matches a text.
 *
 * @param spans the stretches of the text, as it was written, that the query accounts for.
 */
class TextMatch internal constructor(val band: MatchBand, val spans: List<IntRange>)

/** Finds the best way a query matches a text, within what a [MatchPolicy] allows. */
internal object TextMatcher {

    fun match(query: Folded, text: Folded, policy: MatchPolicy): TextMatch? {
        if (query.isEmpty || text.isEmpty) return null
        val q = query.text
        val t = text.text

        if (t == q) return TextMatch(MatchBand.Exact, listOf(text.written(0, t.length)))
        if (t.startsWith(q)) return TextMatch(MatchBand.Prefix, listOf(text.written(0, q.length)))

        val tokens = query.tokens
        if (tokens.size > 1) wordPrefixes(tokens, text, policy)?.let { return TextMatch(MatchBand.WordPrefix, it) }
        if (policy.initials && tokens.size == 1) initials(q, text)?.let { return TextMatch(MatchBand.WordPrefix, it) }

        // The whole query, starting a later word.
        for (start in text.wordStarts) {
            if (start > 0 && t.startsWith(q, start)) {
                return TextMatch(MatchBand.WordBoundary, listOf(text.written(start, start + q.length)))
            }
        }
        if (policy.humps) {
            for (start in text.humpStarts) {
                if (t.startsWith(q, start)) {
                    return TextMatch(MatchBand.WordBoundary, listOf(text.written(start, start + q.length)))
                }
            }
        }

        if (policy.substring) {
            val at = t.indexOf(q)
            if (at >= 0) return TextMatch(MatchBand.Substring, listOf(text.written(at, at + q.length)))
        }
        if (policy.typo) typo(tokens, text, policy.maxEdits)?.let { return TextMatch(MatchBand.Typo, it) }
        return null
    }

    /** Every query word starts a word of the text, in the order they were typed. */
    private fun wordPrefixes(tokens: List<String>, text: Folded, policy: MatchPolicy): List<IntRange>? {
        val starts = if (policy.humps) (text.wordStarts + text.humpStarts).sortedArray() else text.wordStarts
        if (starts.size < tokens.size) return null
        val spans = ArrayList<IntRange>(tokens.size)
        var next = 0
        for (token in tokens) {
            var found = -1
            for (i in next until starts.size) {
                if (text.text.startsWith(token, starts[i])) {
                    found = i
                    break
                }
            }
            if (found < 0) return null
            spans += text.written(starts[found], starts[found] + token.length)
            next = found + 1
        }
        return spans
    }

    /** The query spells the first letters of the text's words, from the first word on. */
    private fun initials(q: String, text: Folded): List<IntRange>? {
        val starts = text.initialStarts
        if (q.length < 2 || starts.size < q.length) return null
        for (i in q.indices) if (text.text[starts[i]] != q[i]) return null
        return q.indices.map { text.written(starts[it], starts[it] + 1) }
    }

    /**
     * Every query word starts a word of the text or is a slip away from one, in order, and at
     * least one of them is a slip. A slip never changes a word's first letter, and is measured
     * against a whole word or against as much of it as was typed, so `calcul` and `calculater`
     * both find `Calculator` and neither finds a word that merely shares their letters.
     */
    private fun typo(tokens: List<String>, text: Folded, maxEdits: Int): List<IntRange>? {
        val starts = text.wordStarts
        val spans = ArrayList<IntRange>(tokens.size)
        var next = 0
        var slipped = false
        for (token in tokens) {
            var found = -1
            var asTypo = false
            for (i in next until starts.size) {
                val start = starts[i]
                val end = text.wordEnd(start)
                if (text.text.startsWith(token, start)) {
                    found = i
                    asTypo = false
                    break
                }
                if (found < 0 && isSlip(token, text.text, start, end, maxEdits)) {
                    // Keeps looking: a later word the token starts outright is a better reading.
                    found = i
                    asTypo = true
                }
            }
            if (found < 0) return null
            slipped = slipped || asTypo
            val start = starts[found]
            spans += if (asTypo) text.written(start, text.wordEnd(start)) else text.written(start, start + token.length)
            next = found + 1
        }
        return spans.takeIf { slipped }
    }

    private fun isSlip(token: String, text: String, start: Int, end: Int, maxEdits: Int): Boolean {
        if (token.length < MatchPolicy.TypoQueryLength || text[start] != token[0]) return false
        val length = end - start
        if (length - token.length in -maxEdits..maxEdits && editDistance(token, text, start, end, maxEdits) <= maxEdits) {
            return true
        }
        // Still being typed: one slip in as much of the word as there is so far.
        return length > token.length && editDistance(token, text, start, start + token.length, 1) <= 1
    }

    /**
     * How many single-character slips (one missed, one extra, one wrong, or two swapped) turn [a]
     * into `b[from, until)`. Gives up and returns more than [limit] as soon as that is certain.
     */
    internal fun editDistance(a: String, b: String, from: Int, until: Int, limit: Int): Int {
        val n = a.length
        val m = until - from
        if (kotlin.math.abs(n - m) > limit) return limit + 1
        var beforeLast = IntArray(m + 1)
        var last = IntArray(m + 1) { it }
        var current = IntArray(m + 1)
        for (i in 1..n) {
            current[0] = i
            var rowBest = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[from + j - 1]) 0 else 1
                var best = minOf(last[j] + 1, current[j - 1] + 1, last[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[from + j - 2] && a[i - 2] == b[from + j - 1]) {
                    best = minOf(best, beforeLast[j - 2] + 1)
                }
                current[j] = best
                if (best < rowBest) rowBest = best
            }
            if (rowBest > limit) return limit + 1
            val spare = beforeLast
            beforeLast = last
            last = current
            current = spare
        }
        return last[m]
    }
}

/**
 * Whether text that ranking never sees as a name (the body of a message, the notes of an event)
 * mentions the query: every word of the query starts a word of it.
 */
object HiddenText {
    fun mentions(query: String, text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val tokens = Folded.of(query).tokens
        if (tokens.isEmpty()) return false
        val folded = Folded.of(text)
        return tokens.all { token ->
            folded.wordStarts.any { folded.text.startsWith(token, it) }
        }
    }

    /** Whether one of [numbers] holds the digits of [query], which has to be a number itself. */
    fun dials(query: String, numbers: List<String>): Boolean {
        val digits = query.filter { it.isDigit() }
        if (digits.length < MinPhoneDigits || query.any { it.isLetter() }) return false
        return numbers.any { number -> number.filter { it.isDigit() }.contains(digits) }
    }

    private const val MinPhoneDigits = 3
}

/**
 * The other text a result is known by, written the way a query for it is typed. A keyword is
 * matched like a name, so it only holds what a person would type to find the result.
 */
object Keywords {
    /** Without a country code a number is rarely longer than this. */
    private const val NationalDigits = 10

    /**
     * A phone number as it is written, as digits alone, and without its country code, so `98765`
     * finds `+91 98765 43210` however it was saved.
     */
    fun phone(number: String): List<String> {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return emptyList()
        return listOfNotNull(
            number.trim(),
            digits,
            digits.takeLast(NationalDigits).takeIf { digits.length > NationalDigits },
        ).distinct()
    }

    /**
     * The name in an e-mail address. The part after the `@` is left out: everyone has an address
     * at the same few places, and typing `gmail` is not a search for all of them.
     */
    fun email(address: String): String? = address.substringBefore('@').trim().takeIf { it.isNotEmpty() }

    /** The site a link points to, without its scheme and `www.`: `github.com`. */
    fun host(url: String): String? = url
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .removePrefix("www.")
        .trim()
        .takeIf { it.isNotEmpty() }
}

/** Where a title matches what was typed, so a row can show why it is there. */
object MatchSpans {
    /**
     * The stretches of [title] that [query] accounts for, in order and never overlapping, or none
     * if the title is not what matched.
     *
     * @param kind what the title is the name of. Decides how loosely it may match, the same way
     * ranking does.
     */
    fun of(query: String, title: String, kind: ResultKind? = null): List<IntRange> {
        val q = Folded.of(query)
        if (q.isEmpty) return emptyList()
        val match = TextMatcher.match(q, Folded.of(title), MatchPolicy.of(q.length, kind)) ?: return emptyList()
        return merge(match.spans)
    }

    private fun merge(spans: List<IntRange>): List<IntRange> {
        if (spans.size < 2) return spans
        val merged = ArrayList<IntRange>(spans.size)
        for (span in spans.sortedBy { it.first }) {
            val last = merged.lastOrNull()
            if (last != null && span.first <= last.last + 1) {
                merged[merged.lastIndex] = last.first..maxOf(last.last, span.last)
            } else {
                merged += span
            }
        }
        return merged
    }
}
