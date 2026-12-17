package de.mm20.launcher2.ui.launcher.search.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHistoryStoreTest {

    @Test
    fun `the latest query comes first`() {
        val store = SearchHistoryStore()
        assertTrue(store.record("maps"))
        assertTrue(store.record("rohit"))
        assertTrue(store.record("invoice pdf"))
        assertEquals(listOf("invoice pdf", "rohit", "maps"), store.entries)
    }

    @Test
    fun `a query used again moves to the front instead of repeating`() {
        val store = SearchHistoryStore()
        listOf("maps", "rohit", "invoice").forEach { store.record(it) }
        assertTrue(store.record("Maps"))
        assertEquals(listOf("Maps", "invoice", "rohit"), store.entries)
    }

    @Test
    fun `recording the newest query again changes nothing`() {
        val store = SearchHistoryStore()
        store.record("maps")
        assertFalse(store.record("maps"))
        assertFalse(store.record("  maps  "))
        assertEquals(listOf("maps"), store.entries)
    }

    @Test
    fun `tidies whitespace and ignores what is too short`() {
        val store = SearchHistoryStore()
        assertTrue(store.record("  days   until\tdec 25 "))
        assertFalse(store.record("a"))
        assertFalse(store.record("in"))
        assertFalse(store.record("   "))
        assertFalse(store.record(""))
        assertEquals(listOf("days until dec 25"), store.entries)
    }

    @Test
    fun `never keeps a fragment of one or two characters`() {
        val store = SearchHistoryStore()
        listOf("i", "in", "yr", "ru", " in ", "  r ", "\tyr\n").forEach {
            assertFalse("\"$it\" should not be kept", store.record(it))
        }
        assertTrue(store.entries.isEmpty())
    }

    @Test
    fun `keeps a query from three characters up`() {
        val store = SearchHistoryStore()
        assertTrue(store.record("inv"))
        assertTrue(store.record(" a b "))
        assertEquals(listOf("a b", "inv"), store.entries)
    }

    @Test
    fun `says whether a query is worth keeping before it is recorded`() {
        assertEquals(3, SearchHistoryStore.MinLength)
        assertFalse(SearchHistoryStore.isWorthKeeping(""))
        assertFalse(SearchHistoryStore.isWorthKeeping("in"))
        assertFalse(SearchHistoryStore.isWorthKeeping("  in  "))
        // Length is counted after the whitespace is tidied, the way the query is stored.
        assertFalse(SearchHistoryStore.isWorthKeeping(" \t in \n "))
        assertTrue(SearchHistoryStore.isWorthKeeping("i \t n"))
        assertTrue(SearchHistoryStore.isWorthKeeping("inv"))
        assertTrue(SearchHistoryStore.isWorthKeeping("  maps "))
    }

    @Test
    fun `keeps the twelve most recent`() {
        val store = SearchHistoryStore()
        (1..15).forEach { store.record("query $it") }
        assertEquals(SearchHistoryStore.DefaultCapacity, store.entries.size)
        assertEquals("query 15", store.entries.first())
        assertEquals("query 4", store.entries.last())
    }

    @Test
    fun `clear forgets everything`() {
        val store = SearchHistoryStore()
        store.record("maps")
        store.clear()
        assertTrue(store.entries.isEmpty())
        assertTrue(store.record("maps"))
    }

    @Test
    fun `restoring keeps the saved order and cleans it up`() {
        val store = SearchHistoryStore(capacity = 3)
        store.record("left over")
        store.restore(listOf("newest", "  second  ", "x", "NEWEST", "third", "fourth"))
        assertEquals(listOf("newest", "second", "third"), store.entries)
    }

    @Test
    fun `restoring drops fragments that were saved before and says the saved copy is stale`() {
        val store = SearchHistoryStore()
        val pruned = store.restore(listOf("in", "invoice pdf", "yr", "rohit", "ru", "maps"))
        assertTrue(pruned)
        assertEquals(listOf("invoice pdf", "rohit", "maps"), store.entries)
    }

    @Test
    fun `restoring a history of nothing but fragments leaves it empty`() {
        val store = SearchHistoryStore()
        assertTrue(store.restore(listOf("in")))
        assertTrue(store.entries.isEmpty())
    }

    @Test
    fun `restoring a clean history changes nothing`() {
        val store = SearchHistoryStore()
        val saved = listOf("invoice pdf", "rohit", "maps")
        assertFalse(store.restore(saved))
        assertEquals(saved, store.entries)
        assertFalse(store.restore(emptyList()))
        assertTrue(store.entries.isEmpty())
    }
}
