package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.jots.JotCaptureParser
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankerTest {

    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    private fun app(label: String, usage: Double = 0.0) =
        RankCandidate(id = "app:$label", kind = ResultKind.App, label = label, usage = usage)

    private fun contact(label: String, vararg keywords: String) =
        RankCandidate(id = "contact:$label", kind = ResultKind.Contact, label = label, keywords = keywords.toList())

    private fun file(label: String, modified: Long) =
        RankCandidate(id = "file:$label@$modified", kind = ResultKind.File, label = label, timestamp = modified)

    private fun command(label: String, certainty: Certainty = Certainty.Bare) =
        RankCandidate(id = "command:$label", kind = ResultKind.Command, label = label, certainty = certainty)

    private fun jotCapture(certainty: Certainty) =
        RankCandidate(id = "jot-capture", kind = ResultKind.JotCapture, label = "Save as Jot", certainty = certainty)

    private fun rank(query: String, vararg candidates: RankCandidate) =
        SearchRanker.rank(query, candidates.toList(), now)

    @Test
    fun `exact beats prefix beats word boundary beats substring`() {
        val ranking = rank(
            "pay",
            app("Spayce"),
            app("Google Pay"),
            app("Paytm"),
            app("Pay"),
        )
        assertEquals(
            listOf("Pay", "Paytm", "Google Pay", "Spayce"),
            ranking.hits.map { it.candidate.label },
        )
        assertEquals(
            listOf(MatchBand.Exact, MatchBand.Prefix, MatchBand.WordBoundary, MatchBand.Substring),
            ranking.hits.map { it.band },
        )
    }

    @Test
    fun `an exact match outranks a heavily used prefix match`() {
        val ranking = rank("maps", app("Maps"), app("Maps Go", usage = 1.0))
        assertEquals("Maps", ranking.best?.candidate?.label)
    }

    @Test
    fun `usage decides between equal matches`() {
        val ranking = rank("ca", app("Calendar", usage = 0.1), app("Camera", usage = 0.9))
        assertEquals("Camera", ranking.best?.candidate?.label)
    }

    @Test
    fun `unrelated candidates are dropped`() {
        val ranking = rank("pay", app("Clock"), app("Paytm"))
        assertEquals(listOf("Paytm"), ranking.hits.map { it.candidate.label })
    }

    @Test
    fun `results found by their provider are kept even without a text match`() {
        val byContent = RankCandidate(
            id = "file:report",
            kind = ResultKind.File,
            label = "Q3 report.pdf",
            matchedByProvider = true,
        )
        val ranking = rank("invoice", byContent, app("Invoice Maker"))
        assertEquals(listOf("Invoice Maker", "Q3 report.pdf"), ranking.hits.map { it.candidate.label })
    }

    @Test
    fun `a bare bang wins when no app or contact matches the whole query`() {
        val ranking = rank("g weather tomorrow", command("Google"), app("Weather"))
        assertEquals(ResultKind.Command, ranking.best?.kind)
    }

    @Test
    fun `g pay opens Google Pay and leaves the Google bang in second place`() {
        val ranking = rank(
            "g pay",
            command("Google"),
            app("Google Pay", usage = 0.4),
            app("Google Play Store"),
            app("Paytm"),
        )
        assertEquals("Google Pay", ranking.hits[0].candidate.label)
        assertEquals(ResultKind.Command, ranking.hits[1].kind)
        assertTrue(ranking.hits[0].band.isStrong)
    }

    @Test
    fun `a contact can also outrank a bare bang`() {
        val ranking = rank("m shah", command("Maps"), contact("Meera Shah"))
        assertEquals("Meera Shah", ranking.hits[0].candidate.label)
        assertEquals(ResultKind.Command, ranking.hits[1].kind)
    }

    @Test
    fun `a weak app match does not displace a bare bang`() {
        // "pay" only appears mid-word, which is no reason to doubt the bang.
        val ranking = rank("g pay", command("Google"), app("Spayce G"))
        assertEquals(ResultKind.Command, ranking.best?.kind)
    }

    @Test
    fun `an explicit bang always wins`() {
        val ranking = rank("!g pay", command("Google", Certainty.Explicit), app("Google Pay", usage = 1.0))
        assertEquals(ResultKind.Command, ranking.best?.kind)
    }

    @Test
    fun `a keyword match never counts as strong`() {
        val ranking = rank("g pay", command("Google"), contact("Rohit", "G Pay Support"))
        assertEquals(ResultKind.Command, ranking.best?.kind)
        assertFalse(ranking.hits.first { it.kind == ResultKind.Contact }.band.isStrong)
    }

    @Test
    fun `j call rohit in 2h is promoted to a jot`() {
        val capture = JotCaptureParser.parse("j call rohit in 2h", now)
        assertNotNull(capture)
        assertEquals("call rohit", capture!!.text)
        assertEquals(now + 2 * 60 * 60 * 1000L, capture.dueAt)
        assertEquals(Certainty.Bare, capture.certainty)

        val ranking = rank(
            "j call rohit in 2h",
            jotCapture(capture.certainty),
            contact("Rohit Verma"),
            app("Calls"),
        )
        assertEquals(ResultKind.JotCapture, ranking.best?.kind)
    }

    @Test
    fun `a time in the query implies a jot only when nothing matches strongly`() {
        val implied = jotCapture(Certainty.Implied)

        val alone = rank("call rohit tonight", implied, contact("Mohit"))
        assertEquals(ResultKind.JotCapture, alone.best?.kind)

        val withStrongMatch = rank("call rohit tonight", implied, app("Call Rohit Tonight"))
        assertEquals(ResultKind.App, withStrongMatch.best?.kind)
        assertEquals(ResultKind.JotCapture, withStrongMatch.hits[1].kind)

        val withCommand = rank("g call rohit tonight", implied, command("Google"))
        assertEquals(ResultKind.Command, withCommand.best?.kind)
    }

    @Test
    fun `recent files outrank older ones with the same match`() {
        val ranking = rank(
            "invoice",
            file("invoice.pdf", now - 200 * day),
            file("invoice.pdf", now - 1 * day),
            file("invoice.pdf", now - 30 * day),
        )
        assertEquals(
            listOf(now - 1 * day, now - 30 * day, now - 200 * day),
            ranking.hits.map { it.candidate.timestamp },
        )
    }

    @Test
    fun `recency never beats a better match`() {
        val ranking = rank(
            "invoice",
            file("old invoice.pdf", now),
            file("invoice.pdf", now - 400 * day),
        )
        assertEquals("invoice.pdf", ranking.best?.candidate?.label)
    }

    @Test
    fun `upcoming events outrank past ones`() {
        fun event(id: String, start: Long) =
            RankCandidate(id = id, kind = ResultKind.Event, label = "Standup", timestamp = start)

        val ranking = rank("standup", event("past", now - 2 * day), event("next", now + 2 * day))
        assertEquals(listOf("next", "past"), ranking.hits.map { it.id })
    }

    @Test
    fun `top hits mix sources and cap each one`() {
        val apps = (1..6).map { app("Notes $it") }
        val ranking = SearchRanker.rank(
            "notes",
            apps + contact("Notes Desk") + file("notes.txt", now),
            now,
        )
        val top = ranking.topHits()
        assertEquals(Ranking.MaxTopHits, top.size)
        assertEquals(Ranking.MaxTopHitsPerKind, top.count { it.kind == ResultKind.App })
        assertTrue(top.any { it.kind == ResultKind.Contact })
        assertTrue(top.any { it.kind == ResultKind.File })
    }

    @Test
    fun `sections follow their best remaining hit`() {
        val ranking = rank(
            "budget",
            file("budget.xlsx", now),
            app("My Budget Book"),
            contact("Lena", "The Budget Office"),
        )
        assertEquals(
            listOf(ResultKind.File, ResultKind.App, ResultKind.Contact),
            ranking.sectionOrder(),
        )
        assertEquals(
            listOf(ResultKind.App, ResultKind.Contact),
            ranking.sectionOrder(excluding = setOf(ranking.hits.first().id)),
        )
    }

    @Test
    fun `initials and camel case words match`() {
        assertEquals(MatchBand.WordPrefix, SearchRanker.matchBand("gp", "Google Pay"))
        assertEquals(MatchBand.WordPrefix, SearchRanker.matchBand("yt", "YouTube"))
        assertEquals(MatchBand.WordPrefix, SearchRanker.matchBand("g pay", "Google Pay"))
        assertEquals(MatchBand.Exact, SearchRanker.matchBand("  Café ", "cafe"))
    }

    @Test
    fun `an empty query ranks nothing`() {
        assertTrue(rank("  ", app("Clock")).hits.isEmpty())
        assertNull(rank("", app("Clock")).best)
    }

    @Test
    fun `local apps beat exact short Wikipedia articles`() {
        val wiki = RankCandidate(id = "web:yr", kind = ResultKind.Web, label = "Yr")
        val yatra = app("Yatra")
        val yt = app("YouTube")
        val ranking = rank("yr", wiki, yatra, yt)
        // Word-prefix / strong local app beats an online Wikipedia entry.
        val localApp = app("Yr Weather")
        val ranking2 = rank("yr", wiki, localApp)
        assertEquals(localApp.id, ranking2.best?.id)
        assertTrue(ranking.hits.isNotEmpty())
    }

    @Test
    fun `top hits include at most one online web hit when local results exist`() {
        val web1 = RankCandidate(id = "web:1", kind = ResultKind.Web, label = "Yr")
        val web2 = RankCandidate(id = "web:2", kind = ResultKind.Web, label = "Yr (rune)")
        val web3 = RankCandidate(id = "web:3", kind = ResultKind.Web, label = "Yr Norway")
        val app1 = app("Yr Weather")
        val app2 = app("Yr Studio")
        val ranking = rank("yr", web1, web2, web3, app1, app2)
        val top = ranking.topHits()
        assertEquals(1, top.count { it.kind == ResultKind.Web })
        assertEquals(ResultKind.App, top.first().kind)
    }
}
