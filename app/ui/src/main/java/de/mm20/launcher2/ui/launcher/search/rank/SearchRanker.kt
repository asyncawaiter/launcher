package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import kotlin.math.abs
import kotlin.math.exp

/**
 * How literally a result's text matches the query. Bands never overlap once usage and recency are
 * added, except between neighbours, so the kind of evidence decides the order before anything else.
 *
 * Which bands a query can reach at all depends on its length: see [MatchPolicy].
 */
enum class MatchBand(val base: Float) {
    /** The text is the query. */
    Exact(1.00f),

    /** The text starts with the query. */
    Prefix(0.90f),

    /**
     * Every query word starts a word of the text, in order (`g pay` for "Google Pay"), or the
     * query is the acronym of an app (`ytm` for "YT Music").
     */
    WordPrefix(0.84f),

    /** The query starts a later word of the text (`pay` for "Google Pay", `tube` for "YouTube"). */
    WordBoundary(0.74f),

    /** The query sits inside a word of the text. */
    Substring(0.60f),

    /** The query is a slip or two away from a word of the text. */
    Typo(0.45f),

    /** Nothing ranking can see matches: the source found it in text of its own. */
    Hidden(0.40f),

    None(0f);

    /** Strong enough to outrank a bare bang such as `g pay`. */
    val isStrong: Boolean
        get() = this == Exact || this == Prefix || this == WordPrefix

    /** The query names the result at the start of the text or of one of its words. */
    val isWordStart: Boolean
        get() = base >= WordBoundary.base
}

/**
 * How much a result deserves to be put in front of the user.
 *
 * [Weak] results are guesses: the query sits in the middle of a word, is a typo, or was only found
 * in text that is not shown. They are listed, never promoted. [Strong] results are named by the
 * query and are what the top hits are made of. [Decisive] is the one strong result that stands
 * clear of everything else: see [Ranking.decisive].
 */
enum class Confidence { Weak, Strong, Decisive }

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
 * Ranking is the only judge of whether a candidate matches. A source may hand over everything it
 * has; what the query does not name is dropped here.
 *
 * @param id unique across all kinds.
 * @param keywords other text the result is known by (aliases, company, phone number). A match
 * here is worth less than the same match on [label].
 * @param usage how often the user picks this result, between 0 and 1.
 * @param timestamp when the result was last relevant: modified, posted, due or starting.
 * @param matchedByProvider the source found this in text ranking cannot see: the body of a
 * message, the contents of a file, a page on the web. It is kept as a [Confidence.Weak] result
 * even if neither [label] nor [keywords] match. Never set it just because a source returned the
 * result.
 * @param vouched the source knows the query asks for this result outright, in a way its label
 * does not show to ranking: by its kind (`pdf`, `screenshot`), or by the words of a name as the
 * source reads them. It is then a [Confidence.Strong] result whatever it is called.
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
    val vouched: Boolean = false,
    val certainty: Certainty? = null,
)

data class RankedHit(
    val candidate: RankCandidate,
    val score: Float,
    val band: MatchBand,
) {
    val id: String get() = candidate.id
    val kind: ResultKind get() = candidate.kind

    /** [Confidence.Strong] or [Confidence.Weak]. Whether a hit is decisive depends on the others. */
    val confidence: Confidence
        get() = when {
            // Commands, tools and captures are read from the query, not guessed from a name.
            candidate.certainty != null || kind == ResultKind.Tool -> Confidence.Strong
            band.isWordStart -> Confidence.Strong
            else -> Confidence.Weak
        }

    val isStrong: Boolean get() = confidence != Confidence.Weak

    /** Found by its text, as opposed to a command, tool or capture read from the query. */
    val isMatched: Boolean get() = candidate.certainty == null && kind != ResultKind.Tool
}

/** A lens that holds results left out of All, and how many. */
data class MoreChip(val lens: SearchLens, val count: Int)

/**
 * What All shows under the top hits.
 *
 * @param expanded the sources listed as cards, best first.
 * @param more everything else, as one count per lens.
 */
data class SectionPlan(
    val expanded: List<ResultKind>,
    val more: List<MoreChip>,
) {
    companion object {
        val Empty = SectionPlan(emptyList(), emptyList())
    }
}

/** Every match for a query, best first. */
class Ranking internal constructor(val hits: List<RankedHit>) {

    private val scores: Map<String, Float> = hits.associate { it.id to it.score }

    val best: RankedHit? get() = hits.firstOrNull()

    fun scoreOf(id: String): Float? = scores[id]

    /**
     * The block shown above everything else: the strong results the query most likely means.
     *
     * Only [Confidence.Strong] results are taken, so the block is as short as the evidence: it is
     * never padded with guesses, and it is empty when nothing is strong. It stops at the first
     * [SharpGap] in score between two matches, where the results stop being rivals of the best
     * one. At most [perKind] come from the same source, and at most one is a file, one a shortcut
     * and one from the web, so no prolific source can fill it.
     */
    fun topHits(
        limit: Int = MaxTopHits,
        perKind: Int = MaxTopHitsPerKind,
        eligible: (RankedHit) -> Boolean = { true },
    ): List<RankedHit> {
        val picked = mutableListOf<RankedHit>()
        val perKindCount = mutableMapOf<ResultKind, Int>()
        var previous: RankedHit? = null
        for (hit in hits) {
            if (picked.size >= limit) break
            if (!hit.isStrong || !eligible(hit)) continue
            // A command is scored by what it is, not by how well it matches: the gap is measured
            // between matches only.
            if (hit.isMatched) {
                if (previous != null && previous.score - hit.score >= SharpGap) break
                previous = hit
            }
            val maxForKind = if (hit.kind in SingleTopHitKinds) 1 else perKind
            val count = perKindCount[hit.kind] ?: 0
            if (count >= maxForKind) continue
            perKindCount[hit.kind] = count + 1
            picked += hit
        }
        return picked
    }

    /**
     * The one result the query plainly means, if there is one: the best strong result, when it
     * leads everything else that could be shown by [DecisiveGap] or stands alone.
     */
    fun decisive(eligible: (RankedHit) -> Boolean = { true }): RankedHit? {
        var first: RankedHit? = null
        var rival: RankedHit? = null
        for (hit in hits) {
            if (!eligible(hit)) continue
            if (first == null && hit.isStrong) {
                first = hit
            } else if (rival == null) {
                rival = hit
            }
            if (first != null && rival != null) break
        }
        if (first == null) return null
        if (rival == null) return first
        return first.takeIf { first.score - rival.score >= DecisiveGap }
    }

    /** [Confidence.Decisive] for [decisive], and the hit's own confidence for any other. */
    fun confidenceOf(hit: RankedHit, eligible: (RankedHit) -> Boolean = { true }): Confidence =
        if (decisive(eligible)?.id == hit.id) Confidence.Decisive else hit.confidence

    /** How many strong results [kinds] hold: what a lens can honestly promise. */
    fun strongCount(kinds: Set<ResultKind>, eligible: (RankedHit) -> Boolean = { true }): Int =
        hits.count { it.kind in kinds && it.isStrong && eligible(it) }

    /**
     * Decides what is listed under the top hits. Sources that still hold a strong result come
     * first, then the ones that only hold guesses, best first, [maxExpanded] at most. Everything
     * else becomes a count on its lens.
     *
     * @param top the hits already shown in the top block.
     * @param decisive true if the first of [top] is [Confidence.Decisive]. The query has been
     * answered then, so no source that only holds guesses is listed: they are all counted.
     */
    fun sections(
        top: List<RankedHit>,
        decisive: Boolean = false,
        maxExpanded: Int = MaxExpandedSections,
        eligible: (RankedHit) -> Boolean = { true },
    ): SectionPlan {
        val topIds = top.mapTo(HashSet()) { it.id }
        val left = hits.filter { it.id !in topIds && it.kind in SectionKinds && eligible(it) }
        if (left.isEmpty()) return SectionPlan.Empty

        val order = left.map { it.kind }.distinct()
        val (strong, weak) = order.partition { kind -> left.any { it.kind == kind && it.isStrong } }
        val expanded = (if (decisive) strong else strong + weak).take(maxExpanded)
        val more = left
            .filter { it.kind !in expanded }
            .groupingBy { it.kind.lens }
            .eachCount()
            .map { (lens, count) -> MoreChip(lens, count) }
        return SectionPlan(expanded, more)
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
        const val MaxTopHitsPerKind = 3

        /** How many sources All lists as cards under the top hits. */
        const val MaxExpandedSections = 2

        /** A drop in score this large ends the top hits: about a band and a half. */
        const val SharpGap = 0.13f

        /** The lead the best result needs over the next one to be [Confidence.Decisive]. */
        const val DecisiveGap = 0.05f

        /** Sources that take one row of the top hits and no more. */
        private val SingleTopHitKinds = setOf(ResultKind.File, ResultKind.Shortcut, ResultKind.Web)

        /** Sources that have a section of their own. The rest only ever appear in the top hits. */
        private val SectionKinds = ResultKind.entries.toSet() -
                setOf(ResultKind.Command, ResultKind.Tool, ResultKind.JotCapture)

        val Empty = Ranking(emptyList())
    }
}

/**
 * Puts results from every source on one scale: match quality first, then how often and how
 * recently the result was used, with a small prior per kind to break ties.
 *
 * It is also the gatekeeper: a candidate the query does not name, within what [MatchPolicy] allows
 * for a query of that length, is not a result. There is no "the letters appear in this order
 * somewhere" match at any length.
 */
object SearchRanker {

    private const val UsageWeight = 0.09f
    private const val RecencyWeight = 0.07f

    /** A match on a keyword is worth this much of the same match on the label. */
    private const val KeywordFactor = 0.88f

    /** What a result its source vouches for is worth: just under one named at a word boundary. */
    private const val VouchedBase = 0.70f

    private const val ExplicitScore = 3f
    private const val ToolScore = 2f
    private const val BareScore = 1.6f

    /** An implied candidate that cannot be the top hit sits just under the strong matches. */
    private const val ImpliedScore = 0.80f

    private const val Epsilon = 0.001f

    /**
     * Up to this length a match in the middle of a word is a last resort: it only counts when no
     * candidate is named at the start of a word.
     */
    private const val SubstringFallbackLength = 4

    private const val DayMillis = 24 * 60 * 60 * 1000.0

    fun rank(
        query: String,
        candidates: List<RankCandidate>,
        now: Long = System.currentTimeMillis(),
    ): Ranking {
        val q = Folded.of(query)
        if (q.isEmpty) return Ranking.Empty

        val matched = mutableListOf<RankedHit>()
        val certain = mutableListOf<RankCandidate>()
        for (candidate in candidates) {
            if (candidate.certainty != null || candidate.kind == ResultKind.Tool) {
                certain += candidate
                continue
            }
            score(candidate, q, substring = true, now)?.let { matched += it }
        }

        if (q.length <= SubstringFallbackLength && matched.any { it.band.isWordStart }) {
            val scattered = matched.filter { it.band == MatchBand.Substring }
            matched.removeAll(scattered)
            // What is left of them without the substring: a keyword, or text of the source's own.
            scattered.mapNotNullTo(matched) { score(it.candidate, q, substring = false, now) }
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
        capOnlineBelowLocal(matched)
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
     * An app or contact only counts when the query names it at the start of a word or better, on
     * a query of any length: a guess never holds an article down.
     *
     * Online results keep their order among themselves, and are only ever moved down.
     */
    private fun capOnlineBelowLocal(matched: MutableList<RankedHit>) {
        val local = matched
            .asSequence()
            .filter { it.kind == ResultKind.App || it.kind == ResultKind.Contact }
            .filter { it.band.isWordStart }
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

    private fun score(candidate: RankCandidate, q: Folded, substring: Boolean, now: Long): RankedHit? {
        val policy = MatchPolicy.of(q.length, candidate.kind).let { if (substring) it else it.withoutSubstring() }
        val labelBand = TextMatcher.match(q, Folded.of(candidate.label), policy)?.band ?: MatchBand.None
        var band = labelBand
        var base = labelBand.base

        // Settings aliases/summaries must match at a word boundary so "scale" does not pull up
        // "VPN" via "tailscale". Labels keep the full policy.
        val keywordPolicy = if (candidate.kind == ResultKind.Setting) policy.withoutSubstring() else policy
        for (keyword in candidate.keywords) {
            val keywordBand = TextMatcher.match(q, Folded.of(keyword), keywordPolicy)?.band ?: continue
            val keywordBase = keywordBand.base * KeywordFactor
            if (keywordBase > base) {
                base = keywordBase
                // A keyword never makes a result a strong match: only its name does. It does
                // count for more than a name that holds the query in the middle of a word.
                val asKeyword = if (keywordBand.isStrong) MatchBand.WordBoundary else keywordBand
                if (asKeyword.base > band.base) band = asKeyword
            }
        }

        if (candidate.vouched && base < VouchedBase) {
            band = MatchBand.WordBoundary
            base = VouchedBase
        }
        if (band == MatchBand.None) {
            if (!candidate.matchedByProvider) return null
            band = MatchBand.Hidden
            base = MatchBand.Hidden.base
        }

        val score = base +
                UsageWeight * candidate.usage.toFloat().coerceIn(0f, 1f) +
                RecencyWeight * recency(candidate, now) +
                kindPrior(candidate.kind)
        return RankedHit(candidate, score, band)
    }

    /**
     * How [query] matches [text], as the name of a [kind] of result. Without a kind the text is
     * matched as the name of an app, which is the most a name can be matched by.
     */
    fun matchBand(query: String, text: String, kind: ResultKind = ResultKind.App): MatchBand {
        val q = Folded.of(query)
        if (q.isEmpty) return MatchBand.None
        return TextMatcher.match(q, Folded.of(text), MatchPolicy.of(q.length, kind))?.band ?: MatchBand.None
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
}

/** What the lens rail says about how much each lens holds for a query. */
object LensCounts {
    /**
     * A lens promises only what the query names: its count is its [Confidence.Strong] results. A
     * lens that holds nothing but guesses gets no entry, so it shows no number and is not marked
     * empty either; a lens that holds nothing at all counts zero.
     *
     * The Apps lens counts apps. Their shortcuts are listed there too, but the number beside the
     * lens is the number of apps the user will see in its card.
     *
     * @param hits everything that matched, whatever lens is selected.
     * @param extra results a lens lists that are not ranked, such as recent callers.
     */
    fun of(
        hits: List<RankedHit>,
        lenses: List<SearchLens>,
        extra: Map<SearchLens, Int> = emptyMap(),
    ): Map<SearchLens, Int> = buildMap {
        for (lens in lenses) {
            val held = hits.filter { it.kind.lens == lens && it.kind != ResultKind.JotCapture }
            val counted = held.count { it.isStrong && (lens != SearchLens.Apps || it.kind == ResultKind.App) }
            val total = counted + (extra[lens] ?: 0)
            when {
                total > 0 -> put(lens, total)
                held.isEmpty() -> put(lens, 0)
            }
        }
    }
}
