package de.mm20.launcher2.ui.launcher.search.deck

/**
 * The `text/` types a clip advertises without holding any words to paste. Android adds
 * `text/uri-list` to every clip made of a URI (a copied picture or file) and
 * `text/vnd.android.intent` to every clip made of an intent. They are the values of
 * `ClipDescription.MIMETYPE_TEXT_URILIST` and `ClipDescription.MIMETYPE_TEXT_INTENT`.
 */
private val TextlessTextTypes = setOf("text/uri-list", "text/vnd.android.intent")

/**
 * Whether a clip with these MIME types has text the search field can take. A copied picture or
 * file says `image/png` and `text/uri-list`: that is not text, and offering Paste for it would
 * paste nothing.
 */
internal fun hasPasteableText(mimeTypes: Iterable<String>): Boolean = mimeTypes.any { type ->
    type.startsWith("text/", ignoreCase = true) && type.lowercase() !in TextlessTextTypes
}
