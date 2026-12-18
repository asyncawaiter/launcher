package de.mm20.launcher2.ui.launcher.search

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.Location
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotAlarmScheduler
import de.mm20.launcher2.ui.launcher.jot.JotEditSheet
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.launcher.search.apps.CompactAppGrid
import de.mm20.launcher2.ui.launcher.search.calculator.CalculatorResults
import de.mm20.launcher2.ui.launcher.search.calendar.CalendarResults
import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.DateMathResultCard
import de.mm20.launcher2.ui.launcher.search.command.QuickContactsCard
import de.mm20.launcher2.ui.launcher.search.command.RecentFilesCard
import de.mm20.launcher2.ui.launcher.search.command.TimezoneResultCard
import de.mm20.launcher2.ui.launcher.search.command.TopAppInlineShortcuts
import de.mm20.launcher2.ui.launcher.search.contacts.ContactResults
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.DeckIdleChipsItem
import de.mm20.launcher2.ui.launcher.search.deck.SearchSurfaces
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavorites
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavoritesVM
import de.mm20.launcher2.ui.launcher.search.files.FileResults
import de.mm20.launcher2.ui.launcher.search.files.RecentFilesStripCard
import de.mm20.launcher2.ui.launcher.search.inspect.InspectorPane
import de.mm20.launcher2.ui.launcher.search.inspect.NowDashboard
import de.mm20.launcher2.ui.launcher.search.jots.JotResults
import de.mm20.launcher2.ui.launcher.search.jots.SaveJotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.location.LocationResults
import de.mm20.launcher2.ui.launcher.search.now.NowStack
import de.mm20.launcher2.ui.launcher.search.people.RecentCallsCard
import de.mm20.launcher2.ui.launcher.search.results.AlertResults
import de.mm20.launcher2.ui.launcher.search.results.CardRows
import de.mm20.launcher2.ui.launcher.search.results.CommandRow
import de.mm20.launcher2.ui.launcher.search.results.CompactResults
import de.mm20.launcher2.ui.launcher.search.results.FileRowResults
import de.mm20.launcher2.ui.launcher.search.results.HeroCard
import de.mm20.launcher2.ui.launcher.search.results.LocalSearchQuery
import de.mm20.launcher2.ui.launcher.search.results.MoreChips
import de.mm20.launcher2.ui.launcher.search.results.OptInChip
import de.mm20.launcher2.ui.launcher.search.results.SearchOptIn
import de.mm20.launcher2.ui.launcher.search.results.SettingResults
import de.mm20.launcher2.ui.launcher.search.results.TopHits
import de.mm20.launcher2.ui.launcher.search.shortcut.ShortcutResults
import de.mm20.launcher2.ui.launcher.search.unitconverter.UnitConverterResults
import de.mm20.launcher2.ui.launcher.search.website.WebsiteResults
import de.mm20.launcher2.ui.launcher.search.wikipedia.ArticleResults
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/** How many rows a source shows in All before "show all". Its own lens always shows everything. */
private const val RowsInAll = 4

/** How many rows of matching apps All shows before "show all". */
private const val AppRowsInAll = 2

/** Up to this many matching apps, All lists them as rows instead of a grid. */
private const val AppsAsRows = 2

/** Columns of the compact app grid in All: cover screen, unfolded beside the inspector, unfolded alone. */
private const val CoverAppColumns = 5
private const val SplitAppColumns = 6
private const val UnfoldedAppColumns = 8

/** How many recent files the Files lens lists. The rest are a search away. */
private const val RecentFilesInLens = 20

/** The narrowest Search that still has room for a list and a pane side by side. */
private val SplitMinWidth = 680.dp

/**
 * True if a Search [width] wide is laid out as a list beside a pane. That takes the unfolded
 * screen and [SplitMinWidth]; anything else is one column, which is laid out from the bottom up
 * while something is typed.
 */
internal fun isSearchSplit(isUnfolded: Boolean, width: Dp): Boolean = isUnfolded && width >= SplitMinWidth

/** The share of a split Search that the list takes. The pane takes the rest. */
private const val ListShare = 0.52f

/** A grid of apps never goes narrower than this when the list gives up half its width. */
private const val MinSplitColumns = 4

/**
 * The results of Search. The list is laid out from the bottom up when [reverse] is set, so the
 * first thing emitted here is the thing nearest the search field and the thumb: the best result
 * sits right above the command deck, and the rest stack upward from it. A label is always above
 * the card it names, whichever way the list runs.
 *
 * With nothing typed it shows what is useful now: in All, the Now stack, the recent files and
 * quick access to the favourites and tags; in a lens, that lens's own browse view. Every app is a
 * swipe away in the app drawer, or one tap away in the Apps lens, and is not listed in All. With a
 * query, All shows the results the query names (the first of them as a hero card, when it is
 * plainly the one that was meant), then at most two sources as cards of their own, and everything
 * else as a count on its lens. A lens shows only its own sections.
 *
 * Unfolded, and given [SplitMinWidth], Search is two steady panes: the list on the left and, on
 * the right, the dashboard before anything is typed and the inspector for one result after. In
 * All with nothing typed the two halves share the work: quick access and what is next on the
 * left, what was recently made, copied and searched for on the right.
 */
@Composable
fun SearchColumn(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    reverse: Boolean = false,
    userScrollEnabled: Boolean = true,
    onHideKeyboard: () -> Unit = {},
) {
    val isUnfolded = LocalIsUnfolded.current
    val grid = LocalGridSettings.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val split = isSearchSplit(isUnfolded, maxWidth)
        val listGrid = if (split) {
            grid.copy(columnCount = (grid.columnCount * ListShare).roundToInt().coerceAtLeast(MinSplitColumns))
        } else {
            grid
        }
        CompositionLocalProvider(LocalGridSettings provides listGrid) {
            SearchPanes(
                split = split,
                paddingValues = paddingValues,
                state = state,
                reverse = reverse,
                userScrollEnabled = userScrollEnabled,
                onHideKeyboard = onHideKeyboard,
            )
        }
    }
}

@Composable
private fun SearchPanes(
    split: Boolean,
    paddingValues: PaddingValues,
    state: LazyListState,
    reverse: Boolean,
    userScrollEnabled: Boolean,
    onHideKeyboard: () -> Unit,
) {
    val columns = LocalGridSettings.current.columnCount
    val showList = LocalGridSettings.current.showList
    val isUnfolded = LocalIsUnfolded.current
    val foldableSettings = LocalFoldableSettings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: SearchVM = viewModel()

    val favoritesVM: SearchFavoritesVM = viewModel()
    LaunchedEffect(columns, isUnfolded, foldableSettings.separateLayout, foldableSettings.unfoldedFavoritesFrequentlyUsedRows) {
        favoritesVM.updateLayoutOverrides(
            columns = columns,
            frequentlyUsedRows = if (isUnfolded && foldableSettings.separateLayout) {
                foldableSettings.unfoldedFavoritesFrequentlyUsedRows
            } else {
                null
            },
        )
    }
    val favorites by favoritesVM.favorites.collectAsState(emptyList())
    val pinnedTags by favoritesVM.pinnedTags.collectAsState(emptyList())
    val selectedTag by favoritesVM.effectiveSelectedTag.collectAsState(null)
    val favoritesEditButton by favoritesVM.showEditButton.collectAsState(false)
    val showFavoritesTab by favoritesVM.showFavoritesTab.collectAsState(false)

    val hideFavs by viewModel.hideFavorites
    val favoritesEnabled by viewModel.favoritesEnabled.collectAsState(false)

    val profiles by viewModel.profiles.collectAsState(emptyList())
    val profileStates by viewModel.profileStates.collectAsState(emptyMap())
    val hasProfilesPermission by viewModel.hasProfilesPermission.collectAsState(false)

    val query by viewModel.searchQuery
    val isSearchEmpty by viewModel.isSearchEmpty
    val scope by viewModel.scope
    val lens = scope.lens
    val isAll = lens == SearchLens.All

    val topHits = viewModel.topHits
    val sectionOrder by viewModel.sectionOrder
    val moreChips by viewModel.moreChips
    val fallback by viewModel.fallback
    val fileRows by viewModel.fileRows
    val hiddenInAll by viewModel.hiddenInAll
    // The hero card belongs to one column. Beside the inspector, the inspector is the card.
    SideEffect { viewModel.setSingleColumn(!split) }
    val enterTarget by viewModel.enterTarget
    val enterId = enterTarget?.id
    val enterItem = (enterTarget as? SearchHit.Item)?.searchable
    val jotCapture by viewModel.jotCapture
    val timezoneResult by viewModel.timezoneResult
    val dateMathResult by viewModel.dateMathResult
    val expandedCategory by viewModel.expandedCategory
    val firstHit by viewModel.firstHit
    val smsAccess by viewModel.smsAccess
    val callLogAccess by viewModel.callLogAccess

    val missingCalendarPermission by viewModel.missingCalendarPermission.collectAsState(false)
    val missingShortcutsPermission by viewModel.missingAppShortcutPermission.collectAsState(false)
    val missingContactsPermission by viewModel.missingContactsPermission.collectAsState(false)
    val missingLocationPermission by viewModel.missingLocationPermission.collectAsState(false)
    val missingFilesPermission by viewModel.missingFilesPermission.collectAsState(false)

    // The browse views read contacts, files and events, so load them again once access is granted.
    LaunchedEffect(missingContactsPermission, missingFilesPermission, missingCalendarPermission) {
        viewModel.refreshBrowseData()
    }
    // Text messages and the call log are granted from a system dialog or from Settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshAccess() }
    // A query is remembered where it leads somewhere (a result opened, a target sent to, a jot
    // saved), never here on the way out: locking the screen mid-word is not a search.

    var smsOfferDismissed by remember { mutableStateOf(SearchOptIn.SmsCodes.isDismissed(context)) }
    var callsOfferDismissed by remember { mutableStateOf(SearchOptIn.CallLog.isDismissed(context)) }
    var optInAttempts by remember { mutableIntStateOf(0) }

    // The result the user put in the inspector. Without one, the inspector follows the best result.
    var picked: SearchHit? by remember(query, lens) { mutableStateOf(null) }
    val inspect: ((SearchHit) -> Unit)? = if (split) ({ hit -> picked = hit }) else null
    // A picked result that has since left the results lets go of the inspector.
    val pinned: SearchHit? = if (split) picked?.let { viewModel.current(it) } else null
    val inspected: SearchHit? = if (split) pinned ?: firstHit else null

    /** In a split Search a row never opens its details in place: they go to the inspector. */
    fun shownIndex(index: Int): Int = if (split) -1 else index
    fun <T : SavableSearchable> selector(items: List<T>, kind: ResultKind, select: (Int) -> Unit): (Int) -> Unit =
        if (split) ({ index -> items.getOrNull(index)?.let { picked = SearchHit.Item(it, kind) } }) else select

    var selectedAppProfileIndex by remember { mutableIntStateOf(-1) }
    var selectedAppIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedContactIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedFileIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedCalendarIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedLocationIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedShortcutIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedArticleIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    var selectedWebsiteIndex: Int by remember(query, lens) { mutableIntStateOf(-1) }
    // The one compact row, among the top hits or in a section of All, whose details are open.
    var expandedHit: String? by remember(query, lens) { mutableStateOf(null) }
    // The bursts of the Files lens whose files are listed.
    var openBursts: Set<String> by remember(query, lens) { mutableStateOf(emptySet()) }
    // Drawn as a card of its own until its details are opened, which the row does in place.
    val hero: SearchHit? = viewModel.hero.value?.takeIf { !split && isAll && it.id != expandedHit }

    LaunchedEffect(profiles) {
        var previousState: Profile.State? = null
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.profileStates.map { it[Profile.Type.Private] }.collect {

                if (it == previousState) return@collect
                previousState = it

                viewModel.search("")

                if (it?.locked == false && !it.hidden) {
                    val index = profiles.indexOfFirst { p -> p.type == Profile.Type.Private }
                    if (index != -1) {
                        selectedAppProfileIndex = index
                    }
                }
            }
        }
    }

    // In All, a result shown among the top hits is not repeated in its own section, and neither
    // is one that was folded into another row or that belongs to its own lens alone.
    val topKeys = if (isAll) topHits.mapNotNullTo(HashSet()) { (it as? SearchHit.Item)?.searchable?.key } else emptySet()
    val topIds = if (isAll) topHits.mapTo(HashSet()) { it.id } else emptySet()
    val hiddenKeys = if (isAll) hiddenInAll else emptySet()
    fun <T : SavableSearchable> List<T>.belowTopHits(): List<T> =
        if (topKeys.isEmpty() && hiddenKeys.isEmpty()) this else filterNot { it.key in topKeys || it.key in hiddenKeys }

    val apps = viewModel.appResults.belowTopHits()
    val shortcuts = viewModel.appShortcutResults.belowTopHits()
    val contacts = viewModel.contactResults.belowTopHits()
    val events = viewModel.calendarResults.belowTopHits()
    val files = viewModel.fileResults.belowTopHits()
    val locations = viewModel.locationResults.belowTopHits()
    val articles = viewModel.articleResults.belowTopHits()
    val websites = viewModel.websiteResults.belowTopHits()
    val jots = viewModel.jotResults.filterNot { "jot:${it.id}" in topIds }
    val alerts = viewModel.alertResults.filterNot { "alert:${it.key}" in topIds }
    val settings = viewModel.settingResults.filterNot { "setting:${it.id}" in topIds }

    val sections: List<ResultKind> = when {
        isSearchEmpty -> emptyList()
        isAll -> {
            // A source that is switched on but lacks its permission still gets its section, which
            // is where the request to grant it is shown.
            val waiting = listOfNotNull(
                ResultKind.Shortcut.takeIf { missingShortcutsPermission },
                ResultKind.Contact.takeIf { missingContactsPermission },
                ResultKind.Event.takeIf { missingCalendarPermission },
                ResultKind.File.takeIf { missingFilesPermission },
                ResultKind.Web.takeIf { missingLocationPermission && scope.allowNetwork },
            )
            sectionOrder + waiting.filterNot { it in sectionOrder }
        }

        lens == SearchLens.Apps -> listOf(ResultKind.App, ResultKind.Shortcut)
        lens == SearchLens.People -> listOf(ResultKind.Contact)
        lens == SearchLens.Events -> listOf(ResultKind.Event)
        lens == SearchLens.Files -> listOf(ResultKind.File)
        // "Save as Jot" leads when Enter would run it, and otherwise follows the matching jots.
        lens == SearchLens.Jots -> if (enterTarget is SearchHit.SaveJot) {
            listOf(ResultKind.JotCapture, ResultKind.Jot)
        } else {
            listOf(ResultKind.Jot, ResultKind.JotCapture)
        }

        lens == SearchLens.Alerts -> listOf(ResultKind.Alert)
        lens == SearchLens.System -> listOf(ResultKind.Setting)
        else -> listOf(ResultKind.Web)
    }

    val list: @Composable (Modifier) -> Unit = { listModifier ->
        CompositionLocalProvider(LocalSearchQuery provides query) {
            LazyColumn(
                modifier = listModifier
                    .padding(horizontal = 8.dp)
                    .fillMaxSize(),
                state = state,
                userScrollEnabled = userScrollEnabled,
                contentPadding = paddingValues,
                reverseLayout = reverse,
            ) {
                val quickAccess = {
                    if (!hideFavs && favoritesEnabled) {
                        SearchFavorites(
                            favorites = favorites,
                            selectedTag = selectedTag,
                            pinnedTags = pinnedTags,
                            onSelectTag = { favoritesVM.selectTag(it) },
                            reverse = reverse,
                            editButton = favoritesEditButton,
                            showFavoritesTab = showFavoritesTab,
                        )
                    } else {
                        // Empty item to maintain scroll position
                        item(key = "favorites") {}
                    }
                }
                val nowStack = {
                    NowStack(
                        otps = viewModel.nowOtps,
                        meeting = viewModel.nowMeeting.value,
                        jots = viewModel.nowJots,
                        reverse = reverse,
                        viewModel = viewModel,
                    )
                }

                when {
                    // Unfolded, All with nothing typed is half of a two-pane page. This half is for
                    // acting: quick access, then what is next. The clipboard, the recent files and
                    // the last searches are in the dashboard beside it, and are not shown twice.
                    isSearchEmpty && isAll && split -> {
                        quickAccess()
                        nowStack()
                        val nothingNext = viewModel.nowOtps.isEmpty() && viewModel.nowMeeting.value == null &&
                                viewModel.nowJots.isEmpty()
                        // Without it the half under the quick access card would be bare.
                        if (nothingNext) QuietLine(key = "now-empty", text = R.string.search_now_empty)
                    }

                    // On the cover screen it is one column, most pressing first: paste and the last
                    // searches (which used to sit above the keyboard), what needs attention, what was
                    // just made, and then quick access.
                    isSearchEmpty && isAll -> {
                        DeckIdleChipsItem(onInsert = { viewModel.search(it) })
                        nowStack()
                        RecentFilesStripCard(files = viewModel.recentMediaFiles)
                        quickAccess()
                    }

                    else -> quickAccess()
                }

                if (isSearchEmpty) {
                    when (lens) {
                        // Every app lives in the app drawer. All is for searching, not for browsing.
                        SearchLens.All -> Unit

                        SearchLens.Apps -> {
                            val visibleProfiles = profiles.filter { profileStates[it.type]?.hidden == false }
                            val selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex)
                            AppResults(
                                apps = when ((selectedProfile ?: visibleProfiles.firstOrNull())?.type) {
                                    Profile.Type.Private -> viewModel.privateSpaceAppResults
                                    Profile.Type.Work -> viewModel.workAppResults
                                    else -> apps
                                },
                                profiles = if (visibleProfiles.size > 1) visibleProfiles else emptyList(),
                                profileStates = profileStates,
                                selectedProfile = selectedProfile,
                                onProfileSelected = {
                                    selectedAppProfileIndex = visibleProfiles.indexOf(it)
                                    onHideKeyboard()
                                },
                                onProfileLockChange = { profile, locked -> viewModel.setProfileLock(profile, locked) },
                                showProfileLockControls = hasProfilesPermission,
                                columns = columns,
                                reverse = reverse,
                                showList = showList,
                                selectedIndex = selectedAppIndex,
                                onSelect = { selectedAppIndex = it },
                            )
                        }

                        SearchLens.People -> {
                            if (!callLogAccess && !callsOfferDismissed) {
                                OptInChip(
                                    key = "calls",
                                    icon = R.drawable.call_24px,
                                    text = context.getString(R.string.search_opt_in_calls),
                                    onAllow = { SearchOptIn.CallLog.request(context, optInAttempts++) },
                                    onDismiss = {
                                        SearchOptIn.CallLog.dismiss(context)
                                        callsOfferDismissed = true
                                    },
                                )
                            }
                            RecentCallsCard(calls = viewModel.recentCalls)
                            if (missingContactsPermission) {
                                ContactResults(
                                    contacts = emptyList(),
                                    missingPermission = true,
                                    onPermissionRequest = { viewModel.requestContactsPermission(context as AppCompatActivity) },
                                    onPermissionRequestRejected = { viewModel.disableContactsSearch() },
                                    reverse = reverse,
                                    selectedIndex = -1,
                                    onSelect = {},
                                    highlightedItem = null,
                                    truncate = false,
                                    onShowAll = {},
                                )
                            } else {
                                QuickContactsCard(
                                    contacts = viewModel.quickContacts,
                                    showEmptyState = viewModel.recentCalls.isEmpty(),
                                )
                            }
                        }

                        SearchLens.Events -> {
                            CalendarResults(
                                events = viewModel.upcomingCalendarEvents,
                                missingPermission = missingCalendarPermission,
                                onPermissionRequest = { viewModel.requestCalendarPermission(context as AppCompatActivity) },
                                onPermissionRequestRejected = { viewModel.disableCalendarSearch() },
                                reverse = reverse,
                                selectedIndex = shownIndex(selectedCalendarIndex),
                                onSelect = selector(viewModel.upcomingCalendarEvents, ResultKind.Event) { selectedCalendarIndex = it },
                                highlightedItem = null,
                                truncate = false,
                                onShowAll = {},
                            )
                            if (viewModel.upcomingCalendarEvents.isEmpty() && !missingCalendarPermission) {
                                EmptyLens(R.string.search_events_empty)
                            }
                        }

                        SearchLens.Files -> RecentFilesCard(
                            files = viewModel.recentMediaFiles.take(RecentFilesInLens),
                            showEmptyState = true,
                        )

                        SearchLens.Jots -> {
                            JotResults(
                                jots = jots,
                                enterId = null,
                                reverse = reverse,
                                viewModel = viewModel,
                                onInspect = inspect?.let { { task -> it(SearchHit.Jot(task)) } },
                            )
                            if (jots.isEmpty()) EmptyLens(R.string.search_jots_empty)
                        }

                        SearchLens.Alerts -> {
                            if (!smsAccess && !smsOfferDismissed) {
                                OptInChip(
                                    key = "sms",
                                    icon = R.drawable.sms_24px,
                                    text = context.getString(R.string.search_opt_in_sms),
                                    onAllow = { SearchOptIn.SmsCodes.request(context, optInAttempts++) },
                                    onDismiss = {
                                        SearchOptIn.SmsCodes.dismiss(context)
                                        smsOfferDismissed = true
                                    },
                                )
                            }
                            // What is on screen now, then what was dismissed in the last two days.
                            val (earlier, active) = alerts.partition { it.source == AlertSource.Recent }
                            AlertResults(
                                alerts = active,
                                enterId = null,
                                reverse = reverse,
                                viewModel = viewModel,
                                onInspect = inspect,
                                bodyLines = 2,
                            )
                            if (earlier.isNotEmpty()) {
                                // The label belongs above its card, whichever way the list is laid out.
                                if (!reverse) SectionLabel(R.string.search_alerts_recent, reverse)
                                AlertResults(
                                    alerts = earlier,
                                    enterId = null,
                                    reverse = reverse,
                                    viewModel = viewModel,
                                    onInspect = inspect,
                                    key = "alert-recent",
                                    bodyLines = 2,
                                )
                                if (reverse) SectionLabel(R.string.search_alerts_recent, reverse)
                            }
                            if (alerts.isEmpty()) EmptyLens(R.string.search_alerts_empty)
                        }

                        SearchLens.System -> SettingResults(
                            settings = viewModel.quickSettings(),
                            enterId = null,
                            reverse = reverse,
                            viewModel = viewModel,
                            onInspect = inspect,
                        )

                        SearchLens.Web -> Unit
                    }
                } else if (isAll) {
                    // Answers computed from the query itself take the hero's place, nearest the field.
                    UnitConverterResults(
                        converters = viewModel.unitConverterResults,
                        reverse = reverse,
                        truncate = expandedCategory != SearchCategory.UnitConverter,
                        onShowAll = { viewModel.expandCategory(SearchCategory.UnitConverter) },
                    )
                    CalculatorResults(viewModel.calculatorResults, reverse = reverse)
                    TimezoneResultCard(result = timezoneResult)
                    DateMathResultCard(result = dateMathResult)

                    // Emitted best first either way: at the top of a list that runs down, and right
                    // above the deck in one that runs up. Only the label changes sides.
                    val rows = if (hero != null) topHits.filter { it.id != hero.id } else topHits
                    if (topHits.isNotEmpty() && !reverse) SectionLabel(R.string.search_section_top_hits, reverse)
                    if (hero != null) {
                        HeroCard(
                            hit = hero,
                            highlight = hero.id == enterId,
                            reverse = reverse,
                            viewModel = viewModel,
                            onDetails = { expandedHit = hero.id },
                        )
                    }
                    TopHits(
                        hits = rows,
                        enterId = enterId,
                        reverse = reverse,
                        expandedId = expandedHit,
                        onExpand = { expandedHit = it },
                        viewModel = viewModel,
                        onInspect = inspect,
                    )
                    // An app that leads without being the hero still offers its shortcuts. Unfolded,
                    // the inspector lists them.
                    if (!split && hero == null) TopAppInlineShortcuts(topApp = enterItem as? Application)
                    if (topHits.isNotEmpty() && reverse) SectionLabel(R.string.search_section_top_hits, reverse)

                    // Nothing here is what the query names. It is not dressed up as a top hit: one
                    // plain row offers to take the query elsewhere, and Enter runs it.
                    fallback?.let { elsewhere ->
                        CardRows(key = "fallback", ids = listOf(elsewhere.id), reverse = reverse) {
                            CommandRow(
                                command = elsewhere.command,
                                highlight = elsewhere.id == enterId,
                                onClick = { viewModel.launch(context, elsewhere) },
                            )
                        }
                    }
                }

                for (kind in sections) {
                    val label: Int? = if (isAll) {
                        when (kind) {
                            ResultKind.App -> R.string.search_lens_apps.takeIf { apps.isNotEmpty() }
                            ResultKind.Shortcut -> R.string.search_section_shortcuts.takeIf { shortcuts.isNotEmpty() }
                            ResultKind.Contact -> R.string.search_lens_people.takeIf { contacts.isNotEmpty() }
                            ResultKind.Event -> R.string.search_lens_events.takeIf { events.isNotEmpty() }
                            ResultKind.File -> R.string.search_lens_files.takeIf { files.isNotEmpty() }
                            ResultKind.Jot -> R.string.search_lens_jots.takeIf { jots.isNotEmpty() }
                            ResultKind.Alert -> R.string.search_lens_alerts.takeIf { alerts.isNotEmpty() }
                            ResultKind.Setting -> R.string.search_lens_system.takeIf { settings.isNotEmpty() }
                            ResultKind.Web -> R.string.search_lens_web.takeIf {
                                locations.isNotEmpty() || articles.isNotEmpty() || websites.isNotEmpty()
                            }

                            ResultKind.Command, ResultKind.Tool, ResultKind.JotCapture -> null
                        }
                    } else {
                        null
                    }
                    // The label reads above its card: before it in a list that runs down, after it
                    // in one that runs up.
                    if (label != null && !reverse) SectionLabel(label, reverse)
                    when (kind) {
                        // In All the matching apps are a tight grid under the top hits, or compact
                        // rows for someone who keeps apps as a list. The Apps lens draws them full size.
                        // One or two apps are rows as well: a grid of one icon is a hole in the page.
                        ResultKind.App -> if (isAll && (showList || apps.size <= AppsAsRows)) {
                            CompactResults(
                                key = "apps",
                                kind = ResultKind.App,
                                items = apps,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Apps) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Apps) },
                                onInspect = inspect,
                            )
                        } else if (isAll) {
                            CompactAppGrid(
                                apps = apps,
                                columns = when {
                                    split -> SplitAppColumns
                                    isUnfolded -> UnfoldedAppColumns
                                    else -> CoverAppColumns
                                },
                                reverse = reverse,
                                highlightedItem = enterItem as? Application,
                                maxRows = if (expandedCategory != SearchCategory.Apps) AppRowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Apps) },
                            )
                        } else {
                            AppResults(
                                apps = apps,
                                highlightedItem = enterItem as? Application,
                                columns = columns,
                                reverse = reverse,
                                showList = showList,
                                selectedIndex = if (showList) shownIndex(selectedAppIndex) else selectedAppIndex,
                                onSelect = if (showList) {
                                    selector(apps, ResultKind.App) { selectedAppIndex = it }
                                } else {
                                    { selectedAppIndex = it }
                                },
                            )
                            if (!split) TopAppInlineShortcuts(topApp = apps.firstOrNull())
                        }

                        // A source that still needs its permission keeps its own card, which asks for it.
                        ResultKind.Shortcut -> if (isAll && !missingShortcutsPermission) {
                            CompactResults(
                                key = "shortcut",
                                kind = ResultKind.Shortcut,
                                items = shortcuts,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Shortcuts) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Shortcuts) },
                                onInspect = inspect,
                            )
                        } else ShortcutResults(
                            shortcuts = shortcuts,
                            missingPermission = missingShortcutsPermission,
                            onPermissionRequest = { viewModel.requestAppShortcutPermission(context as AppCompatActivity) },
                            onPermissionRequestRejected = { viewModel.disableAppShortcutSearch() },
                            reverse = reverse,
                            selectedIndex = shownIndex(selectedShortcutIndex),
                            onSelect = selector(shortcuts, ResultKind.Shortcut) { selectedShortcutIndex = it },
                            highlightedItem = enterItem as? AppShortcut,
                            truncate = isAll && expandedCategory != SearchCategory.Shortcuts,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Shortcuts) },
                        )

                        ResultKind.Contact -> if (isAll && !missingContactsPermission) {
                            CompactResults(
                                key = "contact",
                                kind = ResultKind.Contact,
                                items = contacts,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Contacts) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Contacts) },
                                onInspect = inspect,
                            )
                        } else {
                            ContactResults(
                                contacts = contacts,
                                missingPermission = missingContactsPermission,
                                onPermissionRequest = { viewModel.requestContactsPermission(context as AppCompatActivity) },
                                onPermissionRequestRejected = { viewModel.disableContactsSearch() },
                                reverse = reverse,
                                selectedIndex = shownIndex(selectedContactIndex),
                                onSelect = selector(contacts, ResultKind.Contact) { selectedContactIndex = it },
                                highlightedItem = enterItem as? Contact,
                                truncate = isAll && expandedCategory != SearchCategory.Contacts,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Contacts) },
                            )
                            // Callers whose number or name matches, saved as contacts or not.
                            if (!isAll) RecentCallsCard(calls = viewModel.recentCalls)
                        }

                        ResultKind.Event -> if (isAll && !missingCalendarPermission) {
                            CompactResults(
                                key = "calendar",
                                kind = ResultKind.Event,
                                items = events,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Calendar) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Calendar) },
                                onInspect = inspect,
                            )
                        } else CalendarResults(
                            events = events,
                            missingPermission = missingCalendarPermission,
                            onPermissionRequest = { viewModel.requestCalendarPermission(context as AppCompatActivity) },
                            onPermissionRequestRejected = { viewModel.disableCalendarSearch() },
                            reverse = reverse,
                            selectedIndex = shownIndex(selectedCalendarIndex),
                            onSelect = selector(events, ResultKind.Event) { selectedCalendarIndex = it },
                            highlightedItem = enterItem as? CalendarEvent,
                            truncate = isAll && expandedCategory != SearchCategory.Calendar,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Calendar) },
                        )

                        ResultKind.File -> if (isAll && !missingFilesPermission) {
                            CompactResults(
                                key = "file",
                                kind = ResultKind.File,
                                items = files,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Files) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Files) },
                                onInspect = inspect,
                            )
                        } else if (!missingFilesPermission && fileRows.isNotEmpty()) {
                            // The Files lens: every match, with a day's burst of photos as one row.
                            FileRowResults(
                                rows = fileRows,
                                enterId = enterId,
                                reverse = reverse,
                                openBursts = openBursts,
                                onToggleBurst = { openBursts = if (it in openBursts) openBursts - it else openBursts + it },
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                onInspect = inspect,
                            )
                        } else FileResults(
                            files = files,
                            missingPermission = missingFilesPermission,
                            onPermissionRequest = { viewModel.requestFilesPermission(context as AppCompatActivity) },
                            onPermissionRequestRejected = { viewModel.disableFilesSearch() },
                            reverse = reverse,
                            selectedIndex = shownIndex(selectedFileIndex),
                            onSelect = selector(files, ResultKind.File) { selectedFileIndex = it },
                            highlightedItem = enterItem as? File,
                            truncate = isAll && expandedCategory != SearchCategory.Files,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Files) },
                        )

                        ResultKind.Jot -> JotResults(
                            jots = jots,
                            enterId = enterId,
                            reverse = reverse,
                            viewModel = viewModel,
                            limit = if (isAll && expandedCategory != SearchCategory.Jots) RowsInAll else Int.MAX_VALUE,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Jots) },
                            onInspect = inspect?.let { { task -> it(SearchHit.Jot(task)) } },
                        )

                        ResultKind.JotCapture -> jotCapture?.let { capture ->
                            CardRows(key = "save-jot", ids = listOf(SearchHit.SaveJotId), reverse = reverse) {
                                SaveJotRow(
                                    capture = capture,
                                    highlight = enterId == SearchHit.SaveJotId,
                                    onSave = { viewModel.saveJot(capture) },
                                )
                            }
                        }

                        ResultKind.Alert -> AlertResults(
                            alerts = alerts,
                            enterId = enterId,
                            reverse = reverse,
                            viewModel = viewModel,
                            limit = if (isAll && expandedCategory != SearchCategory.Alerts) RowsInAll else Int.MAX_VALUE,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Alerts) },
                            onInspect = inspect,
                            bodyLines = if (isAll) 1 else 2,
                        )

                        ResultKind.Setting -> SettingResults(
                            settings = settings,
                            enterId = enterId,
                            reverse = reverse,
                            viewModel = viewModel,
                            limit = if (isAll && expandedCategory != SearchCategory.Settings) RowsInAll else Int.MAX_VALUE,
                            onShowAll = { viewModel.expandCategory(SearchCategory.Settings) },
                            onInspect = inspect,
                        )

                        // Places, articles and websites share one card in All, one row each. The Web
                        // lens gives each its own card with the summary, map or preview.
                        ResultKind.Web -> if (isAll && !missingLocationPermission) {
                            CompactResults(
                                key = "web",
                                kind = ResultKind.Web,
                                items = locations + articles + websites,
                                enterId = enterId,
                                reverse = reverse,
                                expandedId = expandedHit,
                                onExpand = { expandedHit = it },
                                viewModel = viewModel,
                                limit = if (expandedCategory != SearchCategory.Location) RowsInAll else Int.MAX_VALUE,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Location) },
                                onInspect = inspect,
                            )
                        } else {
                            LocationResults(
                                locations = locations,
                                missingPermission = missingLocationPermission,
                                onPermissionRequest = { viewModel.requestLocationPermission(context as AppCompatActivity) },
                                onPermissionRequestRejected = { viewModel.disableLocationSearch() },
                                reverse = reverse,
                                selectedIndex = shownIndex(selectedLocationIndex),
                                onSelect = selector(locations, ResultKind.Web) { selectedLocationIndex = it },
                                highlightedItem = enterItem as? Location,
                                truncate = isAll && expandedCategory != SearchCategory.Location,
                                onShowAll = { viewModel.expandCategory(SearchCategory.Location) },
                            )
                            ArticleResults(
                                articles = articles,
                                selectedIndex = shownIndex(selectedArticleIndex),
                                onSelect = selector(articles, ResultKind.Web) { selectedArticleIndex = it },
                                highlightedItem = enterItem as? Article,
                                reverse = reverse,
                            )
                            WebsiteResults(
                                websites = websites,
                                selectedIndex = shownIndex(selectedWebsiteIndex),
                                onSelect = selector(websites, ResultKind.Web) { selectedWebsiteIndex = it },
                                highlightedItem = enterItem as? Website,
                                reverse = reverse,
                            )
                        }

                        // Shown among the top hits only.
                        ResultKind.Command, ResultKind.Tool -> Unit
                    }
                    if (label != null && reverse) SectionLabel(label, reverse)
                }

                // What All found and did not list, farthest from the field: a count per lens.
                if (isAll && !isSearchEmpty) {
                    MoreChips(chips = moreChips, reverse = reverse, onSelect = { viewModel.selectLens(it) })
                }
            }
        }
    }

    // Every card in the list and the pane beside it is cut from the deck's own surfaces.
    SearchSurfaces {
        if (split) {
            Row(modifier = Modifier.fillMaxSize()) {
                list(Modifier.weight(ListShare))
                // The pane lines up with the first and last card of the list beside it.
                val pane = Modifier
                    .weight(1f - ListShare)
                    .fillMaxHeight()
                    .padding(paddingValues)
                    .padding(start = 4.dp, end = 8.dp)
                if (inspected != null) {
                    InspectorPane(
                        hit = inspected,
                        pinned = pinned != null,
                        onUnpin = { picked = null },
                        viewModel = viewModel,
                        modifier = pane,
                    )
                } else {
                    NowDashboard(
                        viewModel = viewModel,
                        modifier = pane,
                        activeLens = lens,
                        nowIsInList = isSearchEmpty && isAll,
                    )
                }
            }
        } else {
            list(Modifier)
        }
    }

    val editingJot by viewModel.editingJot
    JotEditSheet(
        task = editingJot,
        nowMillis = System.currentTimeMillis(),
        twentyFourHours = DateFormat.is24HourFormat(context),
        onDismiss = { viewModel.editingJot.value = null },
        onSave = {
            viewModel.updateJot(it)
            viewModel.editingJot.value = null
        },
        onDelete = {
            viewModel.deleteJot(it)
            viewModel.editingJot.value = null
        },
        onArchive = {
            de.mm20.launcher2.ui.launcher.jot.JotBoardRepository.archiveTask(context, it.id)
            viewModel.editingJot.value = null
        },
        onPreviewAlarm = {
            viewModel.editingJot.value = null
            JotAlarmScheduler.launchAlarmNowForTest(context, it)
        },
    )
}

/**
 * A quiet eyebrow above a card: small, upper case and muted, so it labels without competing.
 *
 * It is spaced to belong to the card under it. In a list that runs up, that card brings its own
 * 8dp above itself, and the card over the label brings none.
 */
private fun LazyListScope.SectionLabel(@StringRes text: Int, reverse: Boolean) {
    item(key = "section-label-$text", contentType = "section-label") {
        Text(
            text = stringResource(text).uppercase(),
            modifier = Modifier.padding(
                start = 12.dp,
                end = 12.dp,
                top = if (reverse) 14.dp else 10.dp,
                bottom = if (reverse) 0.dp else 4.dp,
            ),
            style = DeckEyebrowStyle,
            color = deckColors().contentFaint,
            maxLines = 1,
        )
    }
}

/** One quiet line for a lens that has nothing to browse yet. */
private fun LazyListScope.EmptyLens(@StringRes text: Int) = QuietLine(key = "empty-lens", text = text)

private fun LazyListScope.QuietLine(key: String, @StringRes text: Int) {
    item(key = key, contentType = "quiet-line") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
