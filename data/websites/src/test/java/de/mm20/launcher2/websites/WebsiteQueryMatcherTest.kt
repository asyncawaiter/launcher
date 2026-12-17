package de.mm20.launcher2.websites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteQueryMatcherTest {

    @Test
    fun `plain words are never fetched`() {
        assertFalse(WebsiteQueryMatcher.matches("amazon"))
        assertFalse(WebsiteQueryMatcher.matches("pay"))
        assertFalse(WebsiteQueryMatcher.matches("google-pay"))
        assertFalse(WebsiteQueryMatcher.matches("g"))
        assertFalse(WebsiteQueryMatcher.matches(""))
        assertFalse(WebsiteQueryMatcher.matches("   "))
    }

    @Test
    fun `domains with a TLD are fetched over https`() {
        assertEquals("https://github.com", WebsiteQueryMatcher.urlFor("github.com"))
        assertEquals("https://github.com", WebsiteQueryMatcher.urlFor("  github.com "))
        assertEquals("https://news.ycombinator.com/item?id=1", WebsiteQueryMatcher.urlFor("news.ycombinator.com/item?id=1"))
        assertEquals("https://example.co.uk", WebsiteQueryMatcher.urlFor("example.co.uk"))
        assertEquals("https://192.168.1.1", WebsiteQueryMatcher.urlFor("192.168.1.1"))
    }

    @Test
    fun `explicit URLs are fetched as typed`() {
        assertEquals("https://example.org", WebsiteQueryMatcher.urlFor("https://example.org"))
        assertEquals("http://example.org/a/b", WebsiteQueryMatcher.urlFor("http://example.org/a/b"))
        assertEquals("http://localhost:8080/admin", WebsiteQueryMatcher.urlFor("http://localhost:8080/admin"))
        assertEquals("HTTPS://Example.org", WebsiteQueryMatcher.urlFor("HTTPS://Example.org"))
    }

    @Test
    fun `queries with spaces are never fetched`() {
        assertNull(WebsiteQueryMatcher.urlFor("github.com issues"))
        assertNull(WebsiteQueryMatcher.urlFor("g pay"))
        assertNull(WebsiteQueryMatcher.urlFor("https://example.org and more"))
    }

    @Test
    fun `things that only look a little like a domain are not fetched`() {
        assertNull(WebsiteQueryMatcher.urlFor("1.5"))
        assertNull(WebsiteQueryMatcher.urlFor("v2.0.1"))
        assertNull(WebsiteQueryMatcher.urlFor("hello."))
        assertNull(WebsiteQueryMatcher.urlFor(".com"))
        assertNull(WebsiteQueryMatcher.urlFor("a..b"))
        assertNull(WebsiteQueryMatcher.urlFor("ftp://example.org"))
        assertNull(WebsiteQueryMatcher.urlFor("https://"))
        assertNull(WebsiteQueryMatcher.urlFor("999.1.1.1"))
        assertNull(WebsiteQueryMatcher.urlFor("localhost"))
    }

    @Test
    fun `file names are not domains`() {
        assertNull(WebsiteQueryMatcher.urlFor("invoice.pdf"))
        assertNull(WebsiteQueryMatcher.urlFor("photo.jpg"))
        assertTrue(WebsiteQueryMatcher.matches("https://example.org/invoice.pdf"))
        assertTrue(WebsiteQueryMatcher.matches("files.example.zip"))
    }
}
