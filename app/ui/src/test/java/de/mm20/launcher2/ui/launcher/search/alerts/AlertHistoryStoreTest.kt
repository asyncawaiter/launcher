package de.mm20.launcher2.ui.launcher.search.alerts

import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertHistoryStoreTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_800_000_000_000L

    private fun record(
        key: String,
        ageHours: Long = 0,
        title: String = "Title $key",
        body: String = "Body $key",
        otp: String? = null,
    ) = AlertRecord(
        key = key,
        packageName = "pkg.$key",
        appLabel = "App $key",
        title = title,
        body = body,
        postTime = now - ageHours * hour,
        otpCode = otp,
    )

    private fun item(key: String, otp: String? = null, ageHours: Long = 0, source: AlertSource = AlertSource.Active) =
        NotificationAlertItem(
            key = key,
            packageName = "pkg.$key",
            appLabel = "App $key",
            title = "Title $key",
            body = "Body $key",
            otpCode = otp,
            postTime = now - ageHours * hour,
            source = source,
        )

    @Test
    fun `keeps records newest first`() {
        val store = AlertHistoryStore()
        assertTrue(store.record(listOf(record("a", ageHours = 3), record("b", ageHours = 1), record("c", ageHours = 2)), now))
        assertEquals(listOf("b", "c", "a"), store.records.map { it.key })
    }

    @Test
    fun `the same notification posted again is one record`() {
        val store = AlertHistoryStore()
        store.record(listOf(record("a", ageHours = 2)), now)
        assertFalse(store.record(listOf(record("a", ageHours = 1)), now))
        assertFalse(store.record(listOf(record("a"), record("a")), now))
        assertEquals(1, store.records.size)
        assertEquals(now - 2 * hour, store.records.single().postTime)
    }

    @Test
    fun `an updated notification keeps its latest versions only`() {
        val store = AlertHistoryStore(maxPerKey = 3)
        (1..5).forEach { n ->
            store.record(listOf(record("chat", ageHours = 10L - n, body = "Message $n")), now)
        }
        assertEquals(listOf("Message 5", "Message 4", "Message 3"), store.records.map { it.body })
    }

    @Test
    fun `drops what is older than 48 hours`() {
        val store = AlertHistoryStore()
        store.record(listOf(record("old", ageHours = 47), record("new", ageHours = 1)), now)
        assertEquals(2, store.records.size)

        assertFalse(store.prune(now))
        assertTrue(store.prune(now + 2 * hour))
        assertEquals(listOf("new"), store.records.map { it.key })

        assertFalse(store.record(listOf(record("ancient", ageHours = 49)), now))
    }

    @Test
    fun `never holds more than its capacity`() {
        val store = AlertHistoryStore(capacity = 200)
        store.record((0 until 260).map { record("k$it", ageHours = 0).copy(postTime = now - it) }, now)
        assertEquals(200, store.records.size)
        assertEquals("k0", store.records.first().key)
        assertEquals("k199", store.records.last().key)
    }

    @Test
    fun `restoring cleans up what was saved`() {
        val store = AlertHistoryStore(capacity = 2)
        store.restore(
            listOf(record("stale", ageHours = 60), record("a", ageHours = 3), record("b", ageHours = 1), record("c", ageHours = 2)),
            now,
        )
        assertEquals(listOf("b", "c"), store.records.map { it.key })
    }

    @Test
    fun `recent leaves out notifications that are still showing`() {
        val store = AlertHistoryStore()
        store.record(listOf(record("gone", ageHours = 2), record("live", ageHours = 1)), now)
        assertEquals(listOf("gone"), store.recent(activeKeys = setOf("live"), now = now).map { it.key })
        assertEquals(listOf("live", "gone"), store.recent(activeKeys = emptySet(), now = now).map { it.key })
        // Old enough to be dropped at the next prune, so not shown in the meantime either.
        assertTrue(store.recent(activeKeys = emptySet(), now = now + 48 * hour).isEmpty())
    }

    @Test
    fun `the feed lists live alerts first and codes before the rest`() {
        val merged = AlertFeed.merge(
            active = listOf(item("chat", ageHours = 0), item("bank", otp = "482913", ageHours = 1)),
            sms = listOf(item("sms:1", otp = "771204", ageHours = 2, source = AlertSource.Sms)),
            recent = listOf(record("gone", ageHours = 3)),
        )
        assertEquals(listOf("bank", "sms:1", "chat", "recent:gone:${now - 3 * hour}"), merged.map { it.key })
        assertEquals(
            listOf(AlertSource.Active, AlertSource.Sms, AlertSource.Active, AlertSource.Recent),
            merged.map { it.source },
        )
    }

    @Test
    fun `a code is listed once by its most useful source`() {
        val merged = AlertFeed.merge(
            active = listOf(item("bank", otp = "482913")),
            sms = listOf(
                item("sms:1", otp = "482913", source = AlertSource.Sms),
                item("sms:2", otp = "771204", source = AlertSource.Sms),
                item("sms:3", otp = null, source = AlertSource.Sms),
            ),
            recent = listOf(
                record("old-bank", ageHours = 1, otp = "482913"),
                record("old-sms", ageHours = 1, otp = "771204"),
                record("old-code", ageHours = 2, otp = "900100"),
                record("old-chat", ageHours = 3),
            ),
        )
        assertEquals(
            listOf("bank", "sms:2", "recent:old-code:${now - 2 * hour}", "recent:old-chat:${now - 3 * hour}"),
            merged.map { it.key },
        )
    }

    @Test
    fun `history cannot act on anything`() {
        val past = AlertFeed.merge(emptyList(), emptyList(), listOf(record("gone", otp = "123456"))).single()
        assertEquals(AlertSource.Recent, past.source)
        assertEquals("123456", past.otpCode)
        assertNull(past.notification)
        assertFalse(past.canReply)
        assertFalse(past.isClearable)
    }
}
