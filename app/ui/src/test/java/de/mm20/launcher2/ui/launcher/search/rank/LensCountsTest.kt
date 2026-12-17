package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LensCountsTest {

    private val lenses = SearchLens.selectable

    private fun candidate(kind: ResultKind, label: String, hidden: Boolean = false) = RankCandidate(
        id = "$kind:$label",
        kind = kind,
        label = if (hidden) "" else label,
        matchedByProvider = hidden,
    )

    private fun app(label: String) = candidate(ResultKind.App, label)
    private fun shortcut(label: String) = candidate(ResultKind.Shortcut, label)
    private fun contact(label: String) = candidate(ResultKind.Contact, label)

    private fun counts(
        query: String,
        vararg candidates: RankCandidate,
        extra: Map<SearchLens, Int> = emptyMap(),
    ) = LensCounts.of(SearchRanker.rank(query, candidates.toList(), now = 0L).hits, lenses, extra)

    @Test
    fun `the apps lens counts apps, not their shortcuts`() {
        val counts = counts(
            "pay",
            app("Pay"),
            app("Paytm"),
            shortcut("Pay a bill"),
            shortcut("Pay a friend"),
            shortcut("Pay by QR"),
            contact("Payal"),
        )
        assertEquals(2, counts[SearchLens.Apps])
        assertEquals(1, counts[SearchLens.People])
    }

    @Test
    fun `a lens counts what the query names, not what is guessed`() {
        val files = (1..12).map { candidate(ResultKind.File, "f$it", hidden = true) }.toTypedArray()
        val counts = counts(
            "photo",
            app("Photos"),
            app("Google Photos"),
            // In the middle of a word, and a slip: guesses.
            app("Telephoto"),
            app("Phoot Editor"),
            contact("Photographer Raj"),
            contact("Telephoto Repairs"),
            *files,
        )
        assertEquals(2, counts[SearchLens.Apps])
        assertEquals(1, counts[SearchLens.People])
        // Twelve files, none of them named: no number is promised, and the lens is not empty.
        assertFalse(SearchLens.Files in counts)
    }

    @Test
    fun `a lens that holds nothing counts zero`() {
        val counts = counts("photo", app("Photos"))
        assertEquals(1, counts[SearchLens.Apps])
        for (lens in lenses - SearchLens.Apps) assertEquals(lens.name, 0, counts[lens])
        assertEquals(lenses.toSet(), counts.keys)
        assertFalse(SearchLens.All in counts)
    }

    @Test
    fun `a lens with shortcuts and no app shows no number`() {
        val counts = counts("pay", shortcut("Pay a bill"), shortcut("Pay a friend"))
        assertFalse(SearchLens.Apps in counts)
    }

    @Test
    fun `what a lens lists beside its ranked results is counted with them`() {
        val recentCalls = mapOf(SearchLens.People to 2)
        assertEquals(3, counts("pay", contact("Payal"), extra = recentCalls)[SearchLens.People])
        // Also when nothing ranked is named, or nothing is there at all.
        assertEquals(2, counts("pay", contact("Kapayne"), extra = recentCalls)[SearchLens.People])
        assertEquals(2, counts("pay", app("Paytm"), extra = recentCalls)[SearchLens.People])
    }

    @Test
    fun `saving the query as a jot is not a jot that was found`() {
        val capture = RankCandidate(
            id = "jot-capture",
            kind = ResultKind.JotCapture,
            label = "Save as Jot",
            certainty = Certainty.Implied,
        )
        assertEquals(0, counts("call mum tonight", capture)[SearchLens.Jots])
        assertEquals(1, counts("call mum", capture, candidate(ResultKind.Jot, "Call mum about flights"))[SearchLens.Jots])
    }

    @Test
    fun `commands and tools belong to no lens`() {
        val counts = counts(
            "timer",
            RankCandidate(id = "tool", kind = ResultKind.Tool, label = "Timer"),
            RankCandidate(id = "bang", kind = ResultKind.Command, label = "Google", certainty = Certainty.Bare),
        )
        assertTrue(counts.values.all { it == 0 })
    }

    @Test
    fun `only the lenses asked about are counted`() {
        val hits = SearchRanker.rank("pay", listOf(app("Paytm"), contact("Payal")), now = 0L).hits
        assertEquals(mapOf(SearchLens.People to 1), LensCounts.of(hits, listOf(SearchLens.People)))
        assertTrue(LensCounts.of(hits, emptyList()).isEmpty())
    }
}
