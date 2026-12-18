package de.mm20.launcher2.ui.launcher.search.lens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLensTest {

    @Test
    fun `All shows every local source and no web source while offline`() {
        val filters = SearchScope().toFilters()
        assertTrue(filters.apps && filters.shortcuts && filters.contacts && filters.events)
        assertTrue(filters.files && filters.tools)
        assertFalse(filters.websites || filters.articles || filters.places)
        assertFalse(filters.allowNetwork)
        assertFalse(filters.hiddenItems)
    }

    @Test
    fun `Online adds web sources to All`() {
        val filters = SearchScope(online = true).toFilters()
        assertTrue(filters.websites && filters.articles && filters.places)
        assertTrue(filters.allowNetwork)
        assertTrue(filters.apps && filters.files)
    }

    @Test
    fun `each lens shows only its own sources`() {
        fun categories(lens: SearchLens) = SearchScope(lens).toFilters().run {
            listOfNotNull(
                "apps".takeIf { apps },
                "shortcuts".takeIf { shortcuts },
                "contacts".takeIf { contacts },
                "events".takeIf { events },
                "files".takeIf { files },
                "tools".takeIf { tools },
                "websites".takeIf { websites },
                "articles".takeIf { articles },
                "places".takeIf { places },
            )
        }

        assertEquals(listOf("apps", "shortcuts"), categories(SearchLens.Apps))
        assertEquals(listOf("contacts"), categories(SearchLens.People))
        assertEquals(listOf("events"), categories(SearchLens.Events))
        assertEquals(listOf("files"), categories(SearchLens.Files))
        assertEquals(listOf("websites", "articles", "places"), categories(SearchLens.Web))
        // Jots, alerts and settings are not provider categories.
        assertEquals(emptyList<String>(), categories(SearchLens.Jots))
        assertEquals(emptyList<String>(), categories(SearchLens.Alerts))
        assertEquals(emptyList<String>(), categories(SearchLens.System))
    }

    @Test
    fun `Web allows the network for that search without turning Online on`() {
        val scope = SearchScope().select(SearchLens.Web)
        assertFalse(scope.online)
        assertTrue(scope.allowNetwork)
        assertTrue(scope.toFilters().allowNetwork)
        assertTrue(scope.toQueryFilters().allowNetwork)

        val back = scope.select(SearchLens.Files)
        assertFalse(back.allowNetwork)
        assertFalse(back.toFilters().allowNetwork)
    }

    @Test
    fun `Online and Hidden never change the lens`() {
        for (lens in SearchLens.entries) {
            val scope = SearchScope(lens)
            assertEquals(lens, scope.toggleOnline().lens)
            assertEquals(lens, scope.toggleHidden().lens)
            assertEquals(lens, scope.toggleOnline().toggleHidden().toggleOnline().lens)
        }
    }

    @Test
    fun `Online and Hidden are independent of each other and of the lens`() {
        val scope = SearchScope(SearchLens.Files).toggleHidden()
        assertTrue(scope.hidden)
        assertFalse(scope.online)
        assertTrue(scope.toFilters().hiddenItems)

        val switched = scope.toggleOnline().select(SearchLens.People)
        assertTrue(switched.hidden)
        assertTrue(switched.online)
        assertEquals(SearchLens.People, switched.lens)
    }

    @Test
    fun `selecting the active lens returns to All`() {
        val files = SearchScope().select(SearchLens.Files)
        assertEquals(SearchLens.Files, files.lens)
        assertEquals(SearchLens.All, files.select(SearchLens.Files).lens)
        assertEquals(SearchLens.People, files.select(SearchLens.People).lens)
    }

    @Test
    fun `every local source is queried whatever the lens so counts stay truthful`() {
        for (lens in SearchLens.entries) {
            val query = SearchScope(lens).toQueryFilters()
            assertTrue(query.apps && query.shortcuts && query.contacts && query.events && query.files)
        }
        assertFalse(SearchScope(SearchLens.Files).toQueryFilters().websites)
        assertTrue(SearchScope(SearchLens.Files, online = true).toQueryFilters().websites)
        assertTrue(SearchScope(SearchLens.Web).toQueryFilters().articles)
    }

    @Test
    fun `result kinds follow the lens`() {
        val all = SearchScope()
        assertTrue(all.shows(ResultKind.App) && all.shows(ResultKind.Jot) && all.shows(ResultKind.Command))
        assertFalse(all.shows(ResultKind.Web))
        assertTrue(all.toggleOnline().shows(ResultKind.Web))

        val jots = SearchScope(SearchLens.Jots)
        assertTrue(jots.shows(ResultKind.Jot) && jots.shows(ResultKind.JotCapture))
        assertFalse(jots.shows(ResultKind.App) || jots.shows(ResultKind.Command) || jots.shows(ResultKind.Tool))

        assertTrue(SearchScope(SearchLens.Apps).shows(ResultKind.Shortcut))
        assertTrue(SearchScope(SearchLens.Web).shows(ResultKind.Web))
    }

    @Test
    fun `the deck offers seven local lenses`() {
        assertEquals(7, SearchLens.selectable.size)
        assertFalse(SearchLens.All in SearchLens.selectable)
        assertFalse(SearchLens.Web in SearchLens.selectable)
    }
}
