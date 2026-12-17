package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.search.ResultScore
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.exp

/**
 * How literally a result's text matches the query. Bands never overlap once usage and recency are
 * added, except between neighbours, so the kind of evidence decides the order before anything else.
 */
enum class MatchBand(val base: Float) {
    /** The text is the query. */
    Exact(1.00f),

    /** The text starts with the query. */
    Prefix(0.90f),

    /** Every query word starts a word of the text, in order ("g pay", "gp" for "Google Pay"). */
    WordPrefix(0.84f),

    /** The query starts a later word of the text ("pay" for "Google Pay"). */
    WordBoundary(0.74f),

    /** The query appears somewhere inside the text. */
    Substring(0.60f),

    /** No literal match, but close enough to be a subsequence or a typo. */
    Fuzzy(0.45f),

    None(0f);

    /** Strong enough to outrank a bare bang such as `g pay`. */
    val isStrong: Boolean
        get() = this == Exact || this == Prefix || this == WordPrefix
}

/** How sure we are that a command-like candidate is what the user meant. */
enum class Certainty {
    /** Prefixed with `!`: always wins. */
    Explicit,

    /** A bare bang (`g pay`, `j call mum`): wins unless an app or contact matches the query strongly. */
    Bare,

    /** Inferred from the text alone (a time in the query): wins only when nothing matches strongly. */
    Implied,
}

/**
 * One thing that could be shown for a query, reduced to what ranking needs.
 *
 * @param id unique across all kinds.
 * @param keywords other text the result is known by (aliases, company, phone number). A match
 * here is worth less than the same match on [label].
 * @param usage how often the user picks this result, between 0 and 1.
 * @param timestamp when the result was last relevant: modified, posted, due or starting.
 * @param matchedByProvider the source found this by something ranking cannot see, such as file
 * contents. It is kept even if neither [label] nor [keywords] match.
 * @param certainty set for commands, tools and jot captures, which are not matched by text.
 */
data class RankCandidate(
    val id: String,
    val kind: ResultKind,
    val label: String,
    val keywords: List<String> = emptyList(),
    val usage: Double = 0.0,
    val timestamp: Long? = null,
    val matchedByProvider: Boolean = false,
    val certainty: Certainty? = null,
)

data class RankedHit(
    val candidate: RankCandidate,
    val score: Float,
    val band: MatchBand,
) {
    val id: String get() = candidate.id
    val kind: ResultKind get() = candidate.kind
}

/** Every match for a query, best first. */
class Ranking internal constructor(val hits: List<RankedHit>) {

    private val scores: Map<String, Float> = hits.associate { it.id to it.score }

    val best: RankedHit? get() = hits.firstOrNull()

    fun scoreOf(id: String): Float? = scores[id]

    /**
     * The block shown above everything else: the best few results from any source. At most
     * [perKind] come from the same source, so one prolific source cannot fill the block.
     */
    fun topHits(
        limit: Int = MaxTopHits,
        perKind: Int = MaxTopHitsPerKind,
        eligible: (RankedHit) -> Boolean = { true },
    ): List<RankedHit> {
        val picked = mutableListOf<RankedHit>()
        val perKindCount = mutableMapOf<ResultKind, Int>()
        // With anything from the phone to show, online results get one row, not three.
        val hasLocal = hits.any { it.kind != ResultKind.Web && it.kind != ResultKind.Tool && eligible(it) }
        for (hit in hits) {
            if (picked.size >= limit) break
            if (!eligible(hit)) continue
            val weak = hit.score < MinTopHitScore
            if (weak && picked.size >= MinTopHits) break
            val maxForKind = if (hit.kind == ResultKind.Web && hasLocal) MaxOnlineTopHits else perKind
            val count = perKindCount[hit.kind] ?: 0
            if (count >= maxForKind) continue
            perKindCount[hit.kind] = count + 1
            picked += hit
        }
        return picked
    }

    /** The kinds that still have results once [excluding] is taken out, best section first. */
    fun sectionOrder(excluding: Set<String> = emptySet()): List<ResultKind> {
        return hits
            .asSequence()
            .filter { it.id !in excluding }
            .map { it.kind }
            .distinct()
            .toList()
    }

    companion object {
        const val MaxTopHits = 5
        const val MinTopHits = 3
        const val MaxTopHitsPerKind = 3

        /** How many online results the block holds while it also holds anything from the phone. */
        const val MaxOnlineTopHits = 1

        /** Below this a result is only shown in the block to reach [MinTopHits]. */
        const val MinTopHitScore = 0.5f

        val Empty = Ranking(emptyList())
    }
}

/**
 * Puts results from every source on one scale: match quality first, then how often and how
 * recently the result was used, with a small prior per kind to break ties.
 */
object SearchRanker {

    private const val UsageWeight = 0.09f
    private const val RecencyWeight = 0.07f

    /** A match on a keyword is worth this much of the same match on the label. */
    private const val KeywordFactor = 0.88f

    private const val ExplicitScore = 3f
    private const val ToolScore = 2f
    private const val BareScore = 1.6f

    /** An implied candidate that cannot be the top hit sits just under the strong matches. */
    private const val ImpliedScore = 0.80f

    private const val Epsilon = 0.001f

    /** Up to this many characters, a query is taken to name something on the phone. */
    private const val ShortQueryLength = 3

    private const val DayMillis = 24 * 60 * 60 * 1000.0

    private val combiningMarks = Regex("\\p{Mn}+")
    private val whitespace = Regex("\\s+")
    private val wordBreaks = Regex("(?<=\\p{Ll})(?=\\p{Lu})|[^\\p{L}\\p{N}]+")

    fun rank(
        query: String,
        candidates: List<RankCandidate>,
        now: Long = System.currentTimeMillis(),
    ): Ranking {
        val q = normalize(query)
        if (q.isEmpty()) return Ranking.Empty
        val tokens = q.split(' ')

        val matched = mutableListOf<RankedHit>()
        val certain = mutableListOf<RankCandidate>()
        for (candidate in candidates) {
            if (candidate.certainty != null || candidate.kind == ResultKind.Tool) {
                certain += candidate
                continue
            }
            score(candidate, q, tokens, now)?.let { matched += it }
        }

        // Only apps and contacts can take a bang's place: they are what a bare `g pay` or
        // `j walter` is most likely to be a mistyped search for.
        val contender = matched
            .filter { it.kind == ResultKind.App || it.kind == ResultKind.Contact }
            .filter { it.band.isStrong }
            .maxByOrNull { it.score }
        val anyStrong = matched.any { it.band.isStrong }
        val hasCommand = certain.any {
            it.kind == ResultKind.Tool || it.certainty == Certainty.Explicit || it.certainty == Certainty.Bare
        }
        capOnlineBelowLocal(q, matched)
        val bestMatched = matched.maxOfOrNull { it.score } ?: 0f

        for (candidate in certain) {
            val score = when {
                candidate.kind == ResultKind.Tool -> ToolScore
                candidate.certainty == Certainty.Explicit -> ExplicitScore
                candidate.certainty == Certainty.Bare ->
                    if (contender != null) contender.score - Epsilon else BareScore

                anyStrong || hasCommand -> ImpliedScore
                else -> maxOf(ImpliedScore, bestMatched + Epsilon)
            }
            matched += RankedHit(candidate, score, MatchBand.None)
        }

        return Ranking(matched.sortedWith(compareByDescending<RankedHit> { it.score }.thenBy { it.id }))
    }

    /**
     * Keeps online results (Wikipedia, websites, places) under the apps and contacts the query
     * names, however literally the online result matches and however often it was opened.
     *
     * An app or contact counts when it matches at a word boundary or better. On a query of up to
     * [ShortQueryLength] characters every matching app or contact counts, loose matches included:
     * that is someone launching something, not looking something up.
     *
     * Online results keep their order among themselves, and are only ever moved down.
     */
    private fun capOnlineBelowLocal(q: String, matched: MutableList<RankedHit>) {
        val short = q.length <= ShortQueryLength
        val local = matched
            .asSequence()
            .filter { it.kind == ResultKind.App || it.kind == ResultKind.Contact }
            .filter { short || it.band.base >= MatchBand.WordBoundary.base }
            .minByOrNull { it.score }
            ?: return

        var ceiling = local.score - Epsilon
        val online = matched.withIndex()
            .filter { it.value.kind == ResultKind.Web }
            .sortedByDescending { it.value.score }
        for ((index, hit) in online) {
            val capped = minOf(hit.score, ceiling)
            if (capped != hit.score) matched[index] = hit.copy(score = capped)
            ceiling = capped - Epsilon
        }
    }

    private fun score(candidate: RankCandidate, q: String, tokens: List<String>, now: Long): RankedHit? {
        val labelBand = matchBand(q, tokens, candidate.label)
        var band = labelBand
        var base = labelBand.base

        for (keyword in candidate.keywords) {
            val keywordBand = matchBand(q, tokens, keyword)
            val keywordBase = keywordBand.base * KeywordFactor
            if (keywordBase > base) {
                base = keywordBase
                // A keyword never makes a result a strong match: only its name does.
                if (labelBand == MatchBand.None) {
                    band = if (keywordBand.isStrong) MatchBand.WordBoundary else keywordBand
                }
            }
        }

        if (band == MatchBand.None) {
            val fuzzy = fuzzyScore(q, candidate)
            when {
                fuzzy > 0f -> {
                    band = MatchBand.Fuzzy
                    base = MatchBand.Fuzzy.base + (fuzzy - FuzzyThreshold) * 0.5f
                }

                candidate.matchedByProvider -> {
                    band = MatchBand.Fuzzy
                    base = MatchBand.Fuzzy.base - 0.05f
                }

                else -> return null
            }
        }

        val score = base +
                UsageWeight * candidate.usage.toFloat().coerceIn(0f, 1f) +
                RecencyWeight * recency(candidate, now) +
                kindPrior(candidate.kind)
        return RankedHit(candidate, score, band)
    }

    internal fun matchBand(q: String, tokens: List<String>, text: String): MatchBand {
        val norm = normalize(text)
        if (norm.isEmpty()) return MatchBand.None
        if (norm == q) return MatchBand.Exact
        if (norm.startsWith(q)) return MatchBand.Prefix

        val words = words(text)
        if (matchesWordPrefixes(tokens, words) || matchesInitials(q, words)) return MatchBand.WordPrefix
        if (words.drop(1).any { it.startsWith(q) } || norm.contains(" $q")) return MatchBand.WordBoundary
        if (norm.contains(q)) return MatchBand.Substring
        return MatchBand.None
    }

    /** Convenience for callers that only have the raw query. */
    fun matchBand(query: String, text: String): MatchBand {
        val q = normalize(query)
        if (q.isEmpty()) return MatchBand.None
        return matchBand(q, q.split(' '), text)
    }

    private fun matchesWordPrefixes(tokens: List<String>, words: List<String>): Boolean {
        if (tokens.size < 2 || words.size < tokens.size) return false
        var next = 0
        for (token in tokens) {
            var found = -1
            for (i in next until words.size) {
                if (words[i].startsWith(token)) {
                    found = i
                    break
                }
            }
            if (found < 0) return false
            next = found + 1
        }
        return true
    }

    private fun matchesInitials(q: String, words: List<String>): Boolean {
        if (q.length < 2 || words.size < 2 || q.contains(' ')) return false
        val initials = buildString { words.forEach { append(it.first()) } }
        return initials.startsWith(q)
    }

    private const val FuzzyThreshold = 0.8f
    private const val ScatteredLiteralThreshold = 0.9f
    private const val TightLiteralThreshold = 0.95f

    private fun fuzzyScore(q: String, candidate: RankCandidate): Float {
        val score = ResultScore.from(
            query = q,
            primaryFields = listOf(normalize(candidate.label)),
            secondaryFields = candidate.keywords.map { normalize(it) },
        ).score
        // A scattered subsequence ("ytm" somewhere in a sentence) matches almost any long text,
        // so only tight literal matches and whole-word typos count.
        val tightLiteral = score >= TightLiteralThreshold
        val typo = score >= FuzzyThreshold && score < ScatteredLiteralThreshold
        return if (tightLiteral || typo) score else 0f
    }

    /** Between 0 and 1: how close [RankCandidate.timestamp] is to now. Upcoming events beat past ones. */
    private fun recency(candidate: RankCandidate, now: Long): Float {
        val timestamp = candidate.timestamp ?: return 0f
        val days = (timestamp - now) / DayMillis
        return when {
            candidate.kind == ResultKind.Event && days < 0 -> 0.5 * exp(days / 14.0)
            else -> exp(-abs(days) / 7.0)
        }.toFloat()
    }

    private fun kindPrior(kind: ResultKind): Float = when (kind) {
        ResultKind.Command, ResultKind.Tool, ResultKind.JotCapture -> 0f
        ResultKind.App -> 0.045f
        ResultKind.Contact -> 0.032f
        ResultKind.Setting -> 0.022f
        ResultKind.Shortcut -> 0.018f
        ResultKind.Jot -> 0.020f
        ResultKind.Event -> 0.014f
        ResultKind.File -> 0.008f
        ResultKind.Alert -> 0.012f
        // Online web/Wikipedia hits stay below local apps, contacts and strong local matches.
        ResultKind.Web -> -0.22f
    }

    internal fun normalize(text: String): String {
        val stripped = Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "")
        return stripped.lowercase().trim().replace(whitespace, " ")
    }

    private fun words(text: String): List<String> {
        val stripped = Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "")
        return stripped.split(wordBreaks).filter { it.isNotEmpty() }.map { it.lowercase() }
    }
}
