package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.ui.launcher.search.jots.JotCaptureParser
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankerTest {

    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    private fun app(label: String, usage: Double = 0.0, vararg keywords: String) = RankCandidate(
        id = "app:$label",
        kind = ResultKind.App,
        label = label,
        keywords = keywords.toList(),
        usage = usage,
    )

    private fun shortcut(label: String, of: String = "app") =
        RankCandidate(id = "shortcut:$of/$label", kind = ResultKind.Shortcut, label = label)

    private fun contact(label: String, vararg keywords: String) =
        RankCandidate(id = "contact:$label", kind = ResultKind.Contact, label = label, keywords = keywords.toList())

    private fun setting(label: String) =
        RankCandidate(id = "setting:$label", kind = ResultKind.Setting, label = label)

    private fun file(label: String, modified: Long? = null, vouched: Boolean = false) = RankCandidate(
        id = "file:$label@$modified",
        kind = ResultKind.File,
        label = label,
        timestamp = modified,
        vouched = vouched,
    )

    /** Something its source found in text ranking never sees. */
    private fun hidden(kind: ResultKind, name: String, label: String = "") =
        RankCandidate(id = "$kind:$name", kind = kind, label = label, matchedByProvider = true)

    private fun web(label: String, usage: Double = 0.0) =
        RankCandidate(id = "web:$label", kind = ResultKind.Web, label = label, usage = usage, matchedByProvider = true)

    private fun command(label: String, certainty: Certainty = Certainty.Bare) =
        RankCandidate(id = "command:$label", kind = ResultKind.Command, label = label, certainty = certainty)

    private fun tool(label: String) = RankCandidate(id = "tool:$label", kind = ResultKind.Tool, label = label)

    private fun jotCapture(certainty: Certainty) =
        RankCandidate(id = "jot-capture", kind = ResultKind.JotCapture, label = "Save as Jot", certainty = certainty)

    private fun rank(query: String, vararg candidates: RankCandidate) =
        SearchRanker.rank(query, candidates.toList(), now)

    private val Ranking.labels get() = hits.map { it.candidate.label }
    private val List<RankedHit>.ids get() = map { it.id }

    // region What a query finds

    @Test
    fun `exact beats prefix beats the start of a later word`() {
        val ranking = rank("pay", app("Spayce"), app("Google Pay"), app("Paytm"), app("Pay"))
        assertEquals(listOf("Pay", "Paytm", "Google Pay"), ranking.labels)
        assertEquals(
            listOf(MatchBand.Exact, MatchBand.Prefix, MatchBand.WordBoundary),
            ranking.hits.map { it.band },
        )
    }

    @Test
    fun `for a short query a match inside a word is a last resort`() {
        // Something is named at the start of a word: the mid-word matches are not results.
        assertEquals(listOf("Google Pay"), rank("pay", app("Spayce"), app("Google Pay")).labels)
        assertEquals(listOf("Notes"), rank("note", app("Keynote"), app("Notes")).labels)

        // Nothing is: they are all there is, and are offered as guesses.
        val alone = rank("pay", app("Spayce"), contact("Kapayne"))
        assertEquals(listOf("Spayce", "Kapayne"), alone.labels)
        assertTrue(alone.hits.all { it.band == MatchBand.Substring && it.confidence == Confidence.Weak })
    }

    @Test
    fun `from five letters on a match inside a word is listed under the named ones`() {
        val ranking = rank("photo", app("Telephoto Lens"), app("Photos"))
        assertEquals(listOf("Photos", "Telephoto Lens"), ranking.labels)
        assertEquals(listOf(MatchBand.Prefix, MatchBand.Substring), ranking.hits.map { it.band })
    }

    @Test
    fun `dad does not find Vodafone Idea`() {
        val ranking = rank(
            "dad",
            contact("Vodafone Idea"),
            app("Vi: Vodafone Idea"),
            contact("Dad"),
            setting("Data and display"),
        )
        assertEquals(listOf("Dad"), ranking.labels)
        assertTrue(rank("dad", contact("Vodafone Idea"), app("Vi: Vodafone Idea")).hits.isEmpty())
    }

    @Test
    fun `cam does not find Calculator and Maths or Crunchyroll Anime`() {
        val ranking = rank("cam", app("Calculator & Maths"), app("Crunchyroll Anime"), app("Camera"))
        assertEquals(listOf("Camera"), ranking.labels)
        assertTrue(rank("cam", app("Calculator & Maths"), app("Crunchyroll Anime")).hits.isEmpty())
    }

    private val scatteredSettings = listOf(
        "System update",
        "Screen timeout",
        "Select to speak",
        "Sleep timer",
        "Smart features",
        "Storage & battery",
        "Screen saver timeout",
        "Display size and text",
        "Reset options",
    ).map { setting(it) }

    @Test
    fun `set finds Settings and not nine settings with those letters somewhere`() {
        val named = listOf(app("Settings"), setting("Date & time settings"))
        val ranking = SearchRanker.rank("set", scatteredSettings + named, now)
        assertEquals(listOf("Settings", "Date & time settings"), ranking.labels)

        // On their own, only the one that holds "set" as written is left, and as a guess.
        val alone = SearchRanker.rank("set", scatteredSettings, now)
        assertEquals(listOf("Reset options"), alone.labels)
        assertEquals(Confidence.Weak, alone.hits.single().confidence)
        assertTrue(alone.topHits().isEmpty())
    }

    @Test
    fun `ytm finds YT Music by its initials`() {
        val ranking = rank("ytm", app("YouTube"), app("YT Music"), app("Yatra"))
        assertEquals(listOf("YT Music"), ranking.labels)
        assertEquals(MatchBand.WordPrefix, ranking.best?.band)
        assertEquals(listOf("app:YT Music"), ranking.topHits().ids)
    }

    @Test
    fun `map does not find Mail a photo by its initials`() {
        val ranking = rank(
            "map",
            shortcut("Mail a photo"),
            setting("Manage app permissions"),
            contact("Maya Anand Pillai"),
            file("My annual plan.pdf"),
            hidden(ResultKind.Event, "trip").copy(label = "Meet at platform"),
            app("Maps"),
        )
        // The event is kept because its source found it, and only as a guess.
        assertEquals(listOf("Maps", "Meet at platform"), ranking.labels)
        assertEquals(MatchBand.Hidden, ranking.hits[1].band)
        assertTrue(rank("map", shortcut("Mail a photo"), contact("Maya Anand Pillai")).hits.isEmpty())
    }

    @Test
    fun `two letters name the start of something and nothing else`() {
        assertTrue(rank("gp", app("Google Pay")).hits.isEmpty())
        assertEquals(listOf("YT Music"), rank("yt", app("YouTube"), app("YT Music")).labels)
        // "ca" starts Camera. In Scan it is inside a word, which two letters never match,
        assertEquals(listOf("Camera"), rank("ca", app("Camera"), app("Scan"), app("Slack")).labels)
        // not even when it is all there is.
        assertTrue(rank("ca", app("Scan"), app("Slack")).hits.isEmpty())
        assertEquals(listOf("Google Pay"), rank("pa", app("Google Pay"), app("Spayce")).labels)
    }

    @Test
    fun `a slip in a word of five letters or more still finds it, as a guess`() {
        val ranking = rank("calculater", app("Calculator"), app("Calendar"))
        assertEquals(listOf("Calculator"), ranking.labels)
        assertEquals(MatchBand.Typo, ranking.best?.band)
        assertEquals(Confidence.Weak, ranking.best?.confidence)
        assertTrue(ranking.topHits().isEmpty())

        assertEquals(listOf("Camera"), rank("camra", app("Camera"), app("Chrome")).labels)
        // Too short to tell a slip from another word, and a slip never changes the first letter.
        assertTrue(rank("cmra", app("Camera")).hits.isEmpty())
        assertTrue(rank("bamera", app("Camera")).hits.isEmpty())
    }

    @Test
    fun `unrelated candidates are dropped, whoever returned them`() {
        assertEquals(listOf("Paytm"), rank("pay", app("Clock"), app("Paytm")).labels)
    }

    @Test
    fun `what a source found in text of its own is kept as a guess`() {
        val ranking = rank("invoice", hidden(ResultKind.File, "report", "Q3 report.pdf"), app("Invoice Maker"))
        assertEquals(listOf("Invoice Maker", "Q3 report.pdf"), ranking.labels)
        assertEquals(MatchBand.Hidden, ranking.hits[1].band)
        assertEquals(Confidence.Weak, ranking.hits[1].confidence)
        assertEquals(listOf("app:Invoice Maker"), ranking.topHits().ids)
    }

    @Test
    fun `a keyword match never counts as strong`() {
        val ranking = rank("g pay", command("Google"), contact("Rohit", "G Pay Support"))
        assertEquals(ResultKind.Command, ranking.best?.kind)
        assertFalse(ranking.hits.first { it.kind == ResultKind.Contact }.band.isStrong)
    }

    @Test
    fun `a contact is found by the digits its number starts with`() {
        val dad = contact("Dad", *Keywords.phone("+91 98765 43210").toTypedArray())
        val ranking = rank("98765", dad, contact("Mum", *Keywords.phone("+91 91234 56789").toTypedArray()))
        assertEquals(listOf("Dad"), ranking.labels)
        assertEquals(Confidence.Strong, ranking.best?.confidence)
    }

    @Test
    fun `a keyword counts for more than a name that holds the query inside a word`() {
        val wallet = app("Spayce", 0.0, "Pay wallet")
        val alone = rank("pay", wallet).hits.single()
        assertEquals(MatchBand.WordBoundary, alone.band)
        assertEquals(Confidence.Strong, alone.confidence)

        // The same with or without a better match beside it.
        val beside = rank("pay", app("Paytm"), wallet).hits.first { it.id == wallet.id }
        assertEquals(alone.band, beside.band)
        assertEquals(alone.score, beside.score, 0f)
    }

    @Test
    fun `a file its source vouches for is a strong result whatever it is called`() {
        val photo = file("IMG_20261217_101500.jpg", vouched = true)
        val ranking = rank("image", photo, file("IMG_20261217_101501.jpg"))
        assertEquals(listOf(photo.id), ranking.hits.ids)
        assertEquals(MatchBand.WordBoundary, ranking.best?.band)
        assertEquals(Confidence.Strong, ranking.best?.confidence)

        // One the query names outright still comes first, and keeps the band it earned.
        val named = rank("image", photo, file("Holiday image.png", vouched = true))
        assertEquals("Holiday image.png", named.best?.candidate?.label)
        assertEquals(MatchBand.Prefix, rank("invoice", file("Invoice March.pdf", vouched = true)).best?.band)
    }

    @Test
    fun `a file is found where the words of its name start and nowhere else`() {
        val ranking = rank("port", file("Passport scan.pdf"), file("Report.pdf"), file("Port schedule.pdf"))
        assertEquals(listOf("Port schedule.pdf"), ranking.labels)
        // Not by a slip either: a file name is searched for as it is written.
        assertTrue(rank("pasport", file("Passport scan.pdf")).hits.isEmpty())
    }

    @Test
    fun `matching ignores case, accents and punctuation`() {
        assertEquals(MatchBand.WordPrefix, SearchRanker.matchBand("g pay", "Google Pay"))
        assertEquals(MatchBand.Exact, SearchRanker.matchBand("  Café ", "cafe"))
        assertEquals(MatchBand.WordPrefix, SearchRanker.matchBand("ytm", "YT Music"))
        assertEquals(MatchBand.WordBoundary, SearchRanker.matchBand("tube", "YouTube"))
        assertEquals(MatchBand.None, SearchRanker.matchBand("gp", "Google Pay"))
        assertEquals(MatchBand.None, SearchRanker.matchBand("map", "Mail a photo", ResultKind.Shortcut))
    }

    @Test
    fun `an empty query ranks nothing`() {
        assertTrue(rank("  ", app("Clock")).hits.isEmpty())
        assertNull(rank("", app("Clock")).best)
        assertNull(rank("", app("Clock")).decisive())
    }

    // endregion

    // region Usage and recency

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
        val ranking = rank("invoice", file("old invoice.pdf", now), file("invoice.pdf", now - 400 * day))
        assertEquals("invoice.pdf", ranking.best?.candidate?.label)
    }

    @Test
    fun `upcoming events outrank past ones`() {
        fun event(id: String, start: Long) =
            RankCandidate(id = id, kind = ResultKind.Event, label = "Standup", timestamp = start)

        val ranking = rank("standup", event("past", now - 2 * day), event("next", now + 2 * day))
        assertEquals(listOf("next", "past"), ranking.hits.ids)
    }

    // endregion

    // region Commands and captures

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
    fun `a guess does not displace a bare bang`() {
        // "g pay" only sits across two words of the name, which is no reason to doubt the bang.
        val ranking = rank("g pay", command("Google"), app("Bag Payments"))
        assertEquals(ResultKind.Command, ranking.best?.kind)
        assertEquals(MatchBand.Substring, ranking.hits.last().band)
    }

    @Test
    fun `an explicit bang always wins`() {
        val ranking = rank("!g pay", command("Google", Certainty.Explicit), app("Google Pay", usage = 1.0))
        assertEquals(ResultKind.Command, ranking.best?.kind)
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

    // endregion

    // region Confidence

    @Test
    fun `a result named at the start of a word is strong, and anything looser is a guess`() {
        val ranking = rank(
            "photo",
            app("Photo"),
            app("Photos"),
            app("Google Photos"),
            app("Telephoto"),
            app("Phoot Editor"),
            hidden(ResultKind.Alert, "message"),
            command("Photos", Certainty.Explicit),
        )
        val confidence = ranking.hits.associate { it.id to (it.band to it.confidence) }
        assertEquals(MatchBand.Exact to Confidence.Strong, confidence["app:Photo"])
        assertEquals(MatchBand.Prefix to Confidence.Strong, confidence["app:Photos"])
        assertEquals(MatchBand.WordBoundary to Confidence.Strong, confidence["app:Google Photos"])
        assertEquals(MatchBand.Substring to Confidence.Weak, confidence["app:Telephoto"])
        assertEquals(MatchBand.Typo to Confidence.Weak, confidence["app:Phoot Editor"])
        assertEquals(MatchBand.Hidden to Confidence.Weak, confidence["Alert:message"])
        // A command is read from the query, not guessed from a name.
        assertEquals(Confidence.Strong, confidence["command:Photos"]?.second)
        assertEquals(7, ranking.hits.size)
    }

    @Test
    fun `the best result is decisive when it stands clear of the next`() {
        val clear = rank("camera", app("Camera Pro"), app("Camera"))
        val camera = clear.hits.first { it.id == "app:Camera" }
        assertEquals(camera, clear.decisive())
        assertEquals(Confidence.Decisive, clear.confidenceOf(camera))
        assertEquals(Confidence.Strong, clear.confidenceOf(clear.hits[1]))

        // On its own, or far ahead of a guess.
        assertEquals("app:Camera", rank("cam", app("Camera")).decisive()?.id)
        assertEquals("app:Photos", rank("photo", app("Photos"), app("Telephoto")).decisive()?.id)
    }

    @Test
    fun `two results the query names equally well leave none decisive`() {
        val tie = rank("cam", app("Camera"), app("Camcorder"))
        assertNull(tie.decisive())
        assertTrue(tie.hits.all { tie.confidenceOf(it) == Confidence.Strong })

        // Unless one of them is the one the user always opens.
        val habit = rank("cam", app("Camera", usage = 0.9), app("Camcorder", usage = 0.1))
        assertEquals("app:Camera", habit.decisive()?.id)
    }

    @Test
    fun `a guess is never decisive`() {
        assertNull(rank("pay", app("Spayce")).decisive())
        assertNull(rank("calculater", app("Calculator")).decisive())
        val guess = rank("pay", app("Spayce"))
        assertEquals(Confidence.Weak, guess.confidenceOf(guess.hits.single()))
    }

    @Test
    fun `what is not shown does not stand in the way of a decisive result`() {
        // A contact, and the conversation with them that is folded into their row.
        val ranking = rank("dad", contact("Dad"), shortcut("Dad", of = "messages"))
        assertNull(ranking.decisive())
        assertEquals("contact:Dad", ranking.decisive { it.kind != ResultKind.Shortcut }?.id)
        assertEquals(
            Confidence.Decisive,
            ranking.confidenceOf(ranking.hits.first()) { it.kind != ResultKind.Shortcut },
        )
    }

    // endregion

    // region Top hits

    @Test
    fun `top hits are strong results only and are never padded`() {
        val ranking = rank(
            "photo",
            app("Photos"),
            app("Telephoto Lens"),
            contact("Telephoto Repairs"),
            hidden(ResultKind.File, "a"),
            hidden(ResultKind.File, "b"),
        )
        assertEquals(5, ranking.hits.size)
        assertEquals(listOf("app:Photos"), ranking.topHits().ids)
    }

    @Test
    fun `with nothing strong there are no top hits`() {
        val ranking = rank(
            "pay",
            app("Spayce"),
            contact("Kapayne"),
            hidden(ResultKind.File, "a"),
            hidden(ResultKind.Alert, "b"),
        )
        assertEquals(4, ranking.hits.size)
        assertTrue(ranking.topHits().isEmpty())
        assertNull(ranking.decisive())
    }

    @Test
    fun `top hits stop at the first sharp drop in score`() {
        val ranking = rank("notes", app("Quick Notes"), contact("Notes Desk"), app("Notes Pro"), app("Notes"))
        // "Quick Notes" is named too, but a band and a half under the rest: no rival of theirs.
        assertEquals(listOf("app:Notes", "app:Notes Pro", "contact:Notes Desk"), ranking.topHits().ids)
        assertEquals(Confidence.Strong, ranking.hits.last().confidence)

        // Without that drop it belongs with them.
        val close = rank("notes", app("Quick Notes", usage = 1.0), app("Notes Pro"))
        assertEquals(listOf("app:Notes Pro", "app:Quick Notes"), close.topHits().ids)
    }

    @Test
    fun `a command above the matches is not what the drop is measured from`() {
        val ranking = rank("timer", tool("Timer"), app("Timer"), app("Timer Plus"))
        assertEquals(listOf("tool:Timer", "app:Timer", "app:Timer Plus"), ranking.topHits().ids)

        val bang = rank("!notes", command("Notes", Certainty.Explicit), app("Notes"))
        assertEquals(listOf("command:Notes", "app:Notes"), bang.topHits().ids)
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
    fun `top hits hold at most one file, one shortcut and one online result`() {
        val ranking = rank(
            "notes",
            app("Notes Hub"),
            shortcut("Notes: New note", of = "a"),
            shortcut("Notes: Search", of = "b"),
            file("notes.txt"),
            file("notes 2.txt"),
            file("notes 3.txt"),
            web("Notes", usage = 1.0),
            web("Notes (album)", usage = 1.0),
        )
        val top = ranking.topHits()
        assertEquals(
            listOf(ResultKind.App, ResultKind.Shortcut, ResultKind.File, ResultKind.Web),
            top.map { it.kind },
        )
        assertEquals(8, ranking.hits.size)
    }

    @Test
    fun `top hits leave out what the search does not show`() {
        val ranking = rank("notes", file("notes.txt", now), app("Notes Hub"), file("notes 2.txt"))
        assertEquals(ResultKind.File, ranking.topHits().first().kind)
        assertEquals(listOf("app:Notes Hub"), ranking.topHits { it.kind != ResultKind.File }.ids)
        assertTrue(ranking.topHits { false }.isEmpty())
    }

    // endregion

    // region Sections

    private val reports = arrayOf(
        app("Reports"),
        file("report.pdf"),
        file("report final.pdf"),
        setting("Bug report"),
        contact("Misreport Ltd"),
        hidden(ResultKind.Alert, "bank"),
    )

    @Test
    fun `sources that hold a strong result are listed before the ones that only hold guesses`() {
        val ranking = rank("report", *reports)
        val top = ranking.topHits()
        assertEquals(listOf(ResultKind.App, ResultKind.File), top.map { it.kind })

        val plan = ranking.sections(top)
        assertEquals(listOf(ResultKind.File, ResultKind.Setting), plan.expanded)
        assertEquals(listOf(MoreChip(SearchLens.People, 1), MoreChip(SearchLens.Alerts, 1)), plan.more)
    }

    @Test
    fun `no more than two sources are listed unless asked`() {
        val ranking = rank("report", *reports)
        val top = ranking.topHits()
        assertEquals(2, Ranking.MaxExpandedSections)

        val three = ranking.sections(top, maxExpanded = 3)
        assertEquals(listOf(ResultKind.File, ResultKind.Setting, ResultKind.Contact), three.expanded)
        assertEquals(listOf(MoreChip(SearchLens.Alerts, 1)), three.more)

        val one = ranking.sections(top, maxExpanded = 1)
        assertEquals(listOf(ResultKind.File), one.expanded)
        assertEquals(
            listOf(MoreChip(SearchLens.System, 1), MoreChip(SearchLens.People, 1), MoreChip(SearchLens.Alerts, 1)),
            one.more,
        )
    }

    @Test
    fun `once the query is answered, sources that only hold guesses are counted, not listed`() {
        val ranking = rank("report", *reports)
        val plan = ranking.sections(ranking.topHits(), decisive = true, maxExpanded = 3)
        assertEquals(listOf(ResultKind.File, ResultKind.Setting), plan.expanded)
        assertEquals(listOf(MoreChip(SearchLens.People, 1), MoreChip(SearchLens.Alerts, 1)), plan.more)
    }

    @Test
    fun `a decisive result leaves twelve files and three online results as two counts`() {
        val files = (1..12).map { hidden(ResultKind.File, "f$it") }
        val online = (1..3).map { hidden(ResultKind.Web, "w$it") }
        val ranking = SearchRanker.rank("camera", files + online + app("Camera"), now)

        val decisive = ranking.decisive()
        assertEquals("app:Camera", decisive?.id)
        val top = ranking.topHits()
        assertEquals(listOf("app:Camera"), top.ids)

        val plan = ranking.sections(top, decisive = true)
        assertTrue(plan.expanded.isEmpty())
        assertEquals(listOf(MoreChip(SearchLens.Files, 12), MoreChip(SearchLens.Web, 3)), plan.more)

        // With no answer to stand on, the guesses are what there is to show.
        val undecided = ranking.sections(top, decisive = false)
        assertEquals(listOf(ResultKind.File, ResultKind.Web), undecided.expanded)
        assertTrue(undecided.more.isEmpty())
    }

    @Test
    fun `apps and their shortcuts are counted on one lens`() {
        val ranking = rank("photo", app("Photos"), app("Telephoto"), shortcut("Telephoto mode"))
        val plan = ranking.sections(ranking.topHits(), decisive = true)
        assertTrue(plan.expanded.isEmpty())
        assertEquals(listOf(MoreChip(SearchLens.Apps, 2)), plan.more)
    }

    @Test
    fun `commands, tools and captures have no section`() {
        val ranking = rank(
            "timer",
            tool("Timer"),
            command("Timer", Certainty.Explicit),
            jotCapture(Certainty.Implied),
            app("Timer"),
        )
        val plan = ranking.sections(top = emptyList())
        assertEquals(listOf(ResultKind.App), plan.expanded)
        assertTrue(plan.more.isEmpty())
    }

    @Test
    fun `what the search does not show is neither listed nor counted`() {
        val ranking = rank("report", *reports)
        val plan = ranking.sections(ranking.topHits(), maxExpanded = 1) { it.kind != ResultKind.Setting }
        assertEquals(listOf(ResultKind.File), plan.expanded)
        assertEquals(listOf(MoreChip(SearchLens.People, 1), MoreChip(SearchLens.Alerts, 1)), plan.more)
    }

    @Test
    fun `with everything in the top hits there is nothing to list`() {
        val ranking = rank("camera", app("Camera"), app("Camera Pro"))
        assertEquals(SectionPlan.Empty, ranking.sections(ranking.topHits()))
        assertEquals(SectionPlan.Empty, Ranking.Empty.sections(emptyList()))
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

    // endregion

    // region Online results

    @Test
    fun `an online result stays under an app or contact the query names`() {
        val short = rank("yr", web("Yr"), web("Yr (rune)"), app("Yr Weather"), contact("Anna Yr"))
        assertEquals(ResultKind.App, short.best?.kind)
        val firstWeb = short.hits.indexOfFirst { it.kind == ResultKind.Web }
        val lastLocal = short.hits.indexOfLast { it.kind != ResultKind.Web }
        assertTrue("every app and contact is above every online result", lastLocal < firstWeb)

        // However literally the online result matches and however often it was opened.
        val app = rank("pay", web("Pay", usage = 1.0), app("Google Pay"))
        assertEquals("app:Google Pay", app.best?.id)
        val person = rank("walter", web("Walter", usage = 1.0), contact("Skyler Walter"))
        assertEquals("contact:Skyler Walter", person.best?.id)
    }

    @Test
    fun `a guess never holds an online result down, however short the query`() {
        // The source returned an app for "yr" that is not named by it.
        val loose = rank("yr", web("Yr"), hidden(ResultKind.App, "YouTube", "YouTube"))
        assertEquals("web:Yr", loose.best?.id)
        assertEquals(listOf("web:Yr"), loose.topHits().ids)

        val midWord = rank("photo", web("Photo"), app("Telephoto"))
        assertEquals("web:Photo", midWord.best?.id)
        assertEquals(2, midWord.hits.size)

        val long = rank("einstein", web("Einstein"), hidden(ResultKind.App, "Entertainment", "Entertainment"))
        assertEquals("web:Einstein", long.best?.id)
    }

    @Test
    fun `online results keep their own order under the cap`() {
        val ranking = rank(
            "yr",
            web("Yr Norway", usage = 1.0),
            web("Yr", usage = 1.0),
            web("Yrsa", usage = 1.0),
            contact("Anna Yr"),
        )
        assertEquals(
            listOf("contact:Anna Yr", "web:Yr", "web:Yr Norway", "web:Yrsa"),
            ranking.hits.ids,
        )
        assertEquals(ranking.hits.size, ranking.hits.map { it.score }.distinct().size)
    }

    @Test
    fun `top hits hold one online result, with or without anything local`() {
        val mixed = rank(
            "yr",
            web("Yr", usage = 1.0),
            web("Yr (rune)", usage = 1.0),
            web("Yr Norway"),
            app("Yr Weather"),
            app("Yr Studio"),
        )
        val top = mixed.topHits()
        assertEquals(1, top.count { it.kind == ResultKind.Web })
        assertEquals(ResultKind.App, top.first().kind)
        assertEquals(3, top.size)

        val online = rank("yr", web("Yr"), web("Yr (rune)"), web("Yr Norway"))
        assertEquals(listOf("web:Yr"), online.topHits().ids)
        // The rest are in their own section.
        assertEquals(listOf(ResultKind.Web), online.sections(online.topHits()).expanded)
    }

    // endregion
}
