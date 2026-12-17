package de.mm20.launcher2.ui.launcher.search.command

import de.mm20.launcher2.ui.launcher.search.rank.MatchBand
import de.mm20.launcher2.ui.launcher.search.rank.SearchRanker

/**
 * A page of one app's settings that Android can open directly. Typing an app's name followed by
 * one of [words] ("whatsapp notif", "maps perms") jumps straight to it.
 */
enum class AppSettingsVerb(val label: String, val words: List<String>) {
    Notifications("Notifications", listOf("notif", "notifs", "notification", "notifications")),
    Permissions("Permissions", listOf("perms", "permission", "permissions")),
    Storage("Storage & cache", listOf("storage", "cache")),
    Battery("Battery usage", listOf("battery")),
    Info("App info", listOf("info", "details"));

    /**
     * Android only opens an app's notification page directly. Every other page is one tap into
     * App info, which is where these lead.
     */
    val opensExactPage: Boolean get() = this == Notifications || this == Info

    companion object {
        fun byWord(word: String): AppSettingsVerb? {
            val lower = word.lowercase()
            return entries.firstOrNull { lower in it.words }
        }
    }
}

/** A query split into the app it names and the settings page asked for. */
data class AppVerbQuery(val appQuery: String, val verb: AppSettingsVerb)

/** An installed app, reduced to what matching needs. */
data class InstalledApp(val packageName: String, val label: String)

data class AppVerbMatch(val app: InstalledApp, val verb: AppSettingsVerb, val band: MatchBand)

object AppSettingsVerbs {

    const val MaxMatches = 3

    private val whitespace = Regex("\\s+")

    /** Reads `<app> <verb>`. The verb is the last word and the app is everything before it. */
    fun parse(rawQuery: String): AppVerbQuery? {
        val words = rawQuery.trim().split(whitespace)
        if (words.size < 2) return null
        val verb = AppSettingsVerb.byWord(words.last()) ?: return null
        val appQuery = words.dropLast(1).joinToString(" ")
        if (appQuery.length < 2) return null
        return AppVerbQuery(appQuery, verb)
    }

    /**
     * The apps [rawQuery] most likely names, best first. Only a match at the start of the name or
     * of one of its words counts: a settings page is too specific to offer on a loose match.
     */
    fun match(rawQuery: String, apps: List<InstalledApp>, limit: Int = MaxMatches): List<AppVerbMatch> {
        val query = parse(rawQuery) ?: return emptyList()
        return apps
            .asSequence()
            .distinctBy { it.packageName }
            .mapNotNull { app ->
                val band = SearchRanker.matchBand(query.appQuery, app.label)
                if (band == MatchBand.None || band == MatchBand.Substring || band == MatchBand.Fuzzy) null
                else AppVerbMatch(app, query.verb, band)
            }
            .sortedWith(
                compareByDescending<AppVerbMatch> { it.band.base }
                    .thenBy { it.app.label.length }
                    .thenBy { it.app.label }
            )
            .take(limit)
            .toList()
    }
}
