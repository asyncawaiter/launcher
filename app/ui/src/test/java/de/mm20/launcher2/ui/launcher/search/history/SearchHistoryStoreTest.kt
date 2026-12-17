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
        assertFalse(store.record("   "))
        assertFalse(store.record(""))
        assertEquals(listOf("days until dec 25"), store.entries)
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
}
