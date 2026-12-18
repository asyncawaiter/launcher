package de.mm20.launcher2.ui.launcher.search.lens

import de.mm20.launcher2.search.SearchFilters

/**
 * What the user is looking at in Search. [All] is the unselected default; every other lens narrows
 * the results to one kind of thing.
 */
enum class SearchLens {
    All,
    Apps,
    People,
    Events,
    Files,
    Jots,
    Alerts,
    System,
    Web;

    companion object {
        /** The local lenses offered in the deck, in display order. [All] is the absence of a choice. */
        val selectable: List<SearchLens> = listOf(Apps, People, Events, Files, Jots, Alerts, System)
    }
}

/**
 * Every kind of row Search can produce, and the lens it belongs to. Kinds whose [lens] is
 * [SearchLens.All] only appear when no lens is selected.
 */
enum class ResultKind(val lens: SearchLens) {
    App(SearchLens.Apps),
    Shortcut(SearchLens.Apps),
    Contact(SearchLens.People),
    Event(SearchLens.Events),
    File(SearchLens.Files),
    Jot(SearchLens.Jots),
    JotCapture(SearchLens.Jots),
    Alert(SearchLens.Alerts),
    Setting(SearchLens.System),
    Web(SearchLens.Web),
    Tool(SearchLens.All),
    Command(SearchLens.All),
}

/**
 * The whole filter state of Search: one lens and two independent modifiers. Neither modifier ever
 * changes the lens, and changing the lens never changes a modifier.
 *
 * @param online include web sources in [SearchLens.All] and let providers use the network.
 * @param hidden show items the user has hidden.
 */
data class SearchScope(
    val lens: SearchLens = SearchLens.All,
    val online: Boolean = false,
    val hidden: Boolean = false,
) {
    /** The Web lens is useless offline, so selecting it implies network access for that search. */
    val allowNetwork: Boolean
        get() = online || lens == SearchLens.Web

    /** Selects [target], or returns to [SearchLens.All] if it is already selected. */
    fun select(target: SearchLens): SearchScope =
        copy(lens = if (lens == target) SearchLens.All else target)

    fun toggleOnline(): SearchScope = copy(online = !online)

    fun toggleHidden(): SearchScope = copy(hidden = !hidden)

    fun shows(kind: ResultKind): Boolean = when (lens) {
        SearchLens.All -> kind != ResultKind.Web || online
        else -> kind.lens == lens
    }

    /** The provider categories this scope displays. */
    fun toFilters(): SearchFilters {
        val all = lens == SearchLens.All
        val web = lens == SearchLens.Web || (all && online)
        return SearchFilters(
            allowNetwork = allowNetwork,
            hiddenItems = hidden,
            apps = all || lens == SearchLens.Apps,
            shortcuts = all || lens == SearchLens.Apps,
            contacts = all || lens == SearchLens.People,
            events = all || lens == SearchLens.Events,
            files = all || lens == SearchLens.Files,
            tools = all,
            websites = web,
            articles = web,
            places = web,
        )
    }

    /**
     * The provider categories to actually query. Every local source is always queried, whatever
     * the lens, so that the count on each lens stays truthful and switching lenses needs no new
     * search. Web sources are only queried when the network is allowed.
     */
    fun toQueryFilters(): SearchFilters = SearchFilters(
        allowNetwork = allowNetwork,
        hiddenItems = hidden,
        apps = true,
        shortcuts = true,
        contacts = true,
        events = true,
        files = true,
        tools = true,
        websites = allowNetwork,
        articles = allowNetwork,
        places = allowNetwork,
    )
}
