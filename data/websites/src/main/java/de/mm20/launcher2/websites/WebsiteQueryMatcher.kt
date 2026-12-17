package de.mm20.launcher2.websites

/**
 * Decides whether a search query is an address worth fetching.
 *
 * Only queries that already look like a URL or a domain are fetched. A plain word is never
 * turned into a domain, so typing "amazon" does not send a request to amazon.com.
 */
object WebsiteQueryMatcher {

    private val Scheme = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val HostLabel = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$", RegexOption.IGNORE_CASE)
    private val Tld = Regex("^[a-z]{2,24}$", RegexOption.IGNORE_CASE)
    private val Ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    /** Endings that name a file far more often than a site when typed into search. */
    private val FileExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml",
        "jpg", "jpeg", "png", "gif", "webp", "heic", "svg", "mp3", "mp4", "mkv", "wav", "flac",
        "apk", "zip", "rar", "gz", "tar", "exe", "kt", "java", "py", "js", "html", "htm", "log",
    )

    /**
     * Returns the URL to fetch for [query], or null if the query is not an address.
     */
    fun urlFor(query: String): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        val scheme = Scheme.find(trimmed)
        val rest = if (scheme != null) trimmed.substring(scheme.range.last + 1) else trimmed
        if (scheme == null && trimmed.contains("://")) return null

        val authority = rest.takeWhile { it != '/' && it != '?' && it != '#' }
        val host = authority.substringAfterLast('@').substringBefore(':')
        if (!isHost(host, explicitScheme = scheme != null)) return null

        return if (scheme != null) trimmed else "https://$trimmed"
    }

    fun matches(query: String): Boolean = urlFor(query) != null

    private fun isHost(host: String, explicitScheme: Boolean): Boolean {
        if (host.isEmpty() || host.length > 253) return false

        Ipv4.matchEntire(host)?.let { match ->
            return match.groupValues.drop(1).all { it.toInt() <= 255 }
        }

        val labels = host.split('.')
        if (labels.size < 2) return explicitScheme && host.equals("localhost", ignoreCase = true)
        if (labels.any { !HostLabel.matches(it) }) return false

        val tld = labels.last()
        if (!Tld.matches(tld)) return false
        // "notes.pdf" is a file name. With a scheme the user has said it is an address.
        if (!explicitScheme && labels.size == 2 && tld.lowercase() in FileExtensions) return false
        return true
    }
}
