package de.mm20.launcher2.ktx

import android.database.Cursor

/**
 * Runs `LIKE ? ESCAPE '\'` selections against a content provider, falling back to plain `LIKE ?`
 * on providers that reject the clause or silently match nothing with it.
 *
 * What works is remembered for the life of the instance: once an escaped query has returned rows
 * it is trusted, and once it has thrown, or found nothing where the plain form found rows, it is
 * not tried again.
 *
 * The plain form cannot escape `%` and `_`, so there a query containing them matches a little
 * more than it should. Callers that need exact results filter the rows themselves.
 */
class LikeEscapeSupport {

    @Volatile
    private var escapeWorks: Boolean? = null

    /**
     * @param isEmpty whether a result holds no rows.
     * @param discard releases a result that is not going to be returned.
     * @param run performs the query, with or without the ESCAPE clause. Null means the provider
     * returned nothing at all.
     */
    fun <T : Any> query(
        isEmpty: (T) -> Boolean,
        discard: (T) -> Unit,
        run: (escape: Boolean) -> T?,
    ): T? {
        if (escapeWorks == false) return attempt(run, escape = false)

        val escaped = try {
            run(true)
        } catch (e: SecurityException) {
            throw e
        } catch (_: RuntimeException) {
            escapeWorks = false
            return attempt(run, escape = false)
        } ?: return null

        if (!isEmpty(escaped)) {
            escapeWorks = true
            return escaped
        }
        if (escapeWorks == true) return escaped

        // Nothing found, and no proof yet that the clause works here.
        val plain = attempt(run, escape = false) ?: return escaped
        if (isEmpty(plain)) {
            discard(plain)
            return escaped
        }
        escapeWorks = false
        discard(escaped)
        return plain
    }

    private fun <T : Any> attempt(run: (escape: Boolean) -> T?, escape: Boolean): T? = try {
        run(escape)
    } catch (e: SecurityException) {
        throw e
    } catch (_: RuntimeException) {
        null
    }

    /** [query] for cursors. */
    fun cursor(run: (escape: Boolean) -> Cursor?): Cursor? =
        query(isEmpty = { it.count == 0 }, discard = { it.close() }, run = run)

    companion object {
        const val EscapedLike = "LIKE ? ESCAPE '\\'"
        const val PlainLike = "LIKE ?"

        fun like(escape: Boolean): String = if (escape) EscapedLike else PlainLike

        /** `%text%`, with the wildcards inside [text] escaped when [escape] is set. */
        fun contains(text: String, escape: Boolean): String {
            if (!escape) return "%$text%"
            return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        }
    }
}
