package de.mm20.launcher2.ui.launcher.search.command

/**
 * What a query is, when it is not a search: a phone number or a web address. Pasting either into
 * Search offers to dial, message or open it before anything else.
 */
sealed interface SmartQuery {

    /**
     * @param display the number as typed, without surrounding space.
     * @param dialable digits, with a leading `+` if there was one.
     */
    data class Phone(val display: String, val dialable: String) : SmartQuery {
        /** The form `wa.me` wants: digits only, country code first. */
        val digits: String get() = dialable.filter { it.isDigit() }
    }

    data class Url(val display: String, val address: String) : SmartQuery

    companion object {
        private val phone = Regex("""^\+?[\d\s\-().]{7,20}$""")
        private val schemeUrl = Regex("""^(https?)://\S+$""", RegexOption.IGNORE_CASE)
        private val bareUrl = Regex(
            """^(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+([a-z]{2,24})(?::\d{2,5})?(?:[/?#]\S*)?$""",
            RegexOption.IGNORE_CASE,
        )

        /** Endings that are far more often a file name than a site. */
        private val fileEndings = setOf(
            "pdf", "png", "jpg", "jpeg", "gif", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "zip", "apk", "mp3", "mp4", "csv", "json", "xml", "kt", "java", "py", "js", "md",
        )

        fun detect(rawQuery: String): SmartQuery? {
            val text = rawQuery.trim()
            if (text.isEmpty() || text.length > 2000) return null

            if (phone.matches(text)) {
                val digits = text.filter { it.isDigit() }
                // Shorter than this is a calculation or a year; longer is not a phone number.
                if (digits.length in 7..15 && !looksLikeDate(text)) {
                    return Phone(display = text, dialable = (if (text.startsWith("+")) "+" else "") + digits)
                }
                return null
            }

            if (text.any { it.isWhitespace() }) return null
            if (schemeUrl.matches(text)) return Url(display = text, address = text)
            val bare = bareUrl.matchEntire(text) ?: return null
            if (bare.groupValues[1].lowercase() in fileEndings) return null
            return Url(display = text, address = "https://$text")
        }

        /** `2026-12-25` and `25.12.2026` are made of the same characters as a phone number. */
        private fun looksLikeDate(text: String): Boolean {
            val parts = text.split('-', '.', ' ').filter { it.isNotEmpty() }
            if (parts.size != 3 || parts.any { part -> part.any { !it.isDigit() } }) return false
            val lengths = parts.map { it.length }
            return lengths == listOf(4, 2, 2) || lengths == listOf(2, 2, 4) ||
                    lengths == listOf(4, 1, 1) || lengths == listOf(1, 1, 4) ||
                    lengths == listOf(4, 2, 1) || lengths == listOf(4, 1, 2) ||
                    lengths == listOf(2, 1, 4) || lengths == listOf(1, 2, 4)
        }
    }
}
