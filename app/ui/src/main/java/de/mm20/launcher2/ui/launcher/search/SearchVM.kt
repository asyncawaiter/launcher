package de.mm20.launcher2.ui.launcher.search

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.UserManager
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.devicepose.DevicePoseProvider
import de.mm20.launcher2.files.FileNames
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.notifications.NotificationRepository
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.preferences.search.FileSearchSettings
import de.mm20.launcher2.preferences.search.LocationSearchSettings
import de.mm20.launcher2.preferences.search.SearchFilterSettings
import de.mm20.launcher2.preferences.search.ShortcutSearchSettings
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.Location
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchResults
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.search.data.Calculator
import de.mm20.launcher2.search.data.UnitConverter
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.services.tags.TagsService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotArchive
import de.mm20.launcher2.ui.launcher.jot.JotBoardRepository
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.jot.detailLines
import de.mm20.launcher2.ui.launcher.jot.isOverdue
import de.mm20.launcher2.ui.launcher.search.alerts.AlertFeed
import de.mm20.launcher2.ui.launcher.search.alerts.AlertHistoryRepository
import de.mm20.launcher2.ui.launcher.search.alerts.AlertHistoryStore
import de.mm20.launcher2.ui.launcher.search.alerts.SmsOtpReader
import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.AppSettingsVerbs
import de.mm20.launcher2.ui.launcher.search.command.CommandMatch
import de.mm20.launcher2.ui.launcher.search.command.CommandParser
import de.mm20.launcher2.ui.launcher.search.command.DateMathEngine
import de.mm20.launcher2.ui.launcher.search.command.DateMathResult
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.InstalledApp
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertEngine
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.PanesBridge
import de.mm20.launcher2.ui.launcher.search.command.PanesRecipe
import de.mm20.launcher2.ui.launcher.search.command.ParsedCommand
import de.mm20.launcher2.ui.launcher.search.command.QuickContactItem
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.launcher.search.command.SmartQuery
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingEntry
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsIndex
import de.mm20.launcher2.ui.launcher.search.command.TimezoneEngine
import de.mm20.launcher2.ui.launcher.search.command.TimezoneResult
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard
import de.mm20.launcher2.ui.launcher.search.command.loadQuickContacts
import de.mm20.launcher2.ui.launcher.search.files.LocalFileIndex
import de.mm20.launcher2.ui.launcher.search.history.SearchHistoryRepository
import de.mm20.launcher2.ui.launcher.search.history.SearchHistoryStore
import de.mm20.launcher2.ui.launcher.search.jots.JotCapture
import de.mm20.launcher2.ui.launcher.search.jots.JotCaptureParser
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.SearchScope
import de.mm20.launcher2.ui.launcher.search.now.MeetingLinks
import de.mm20.launcher2.ui.launcher.search.people.RecentCall
import de.mm20.launcher2.ui.launcher.search.people.RecentCalls
import de.mm20.launcher2.ui.launcher.search.rank.Certainty
import de.mm20.launcher2.ui.launcher.search.rank.EntityFolding
import de.mm20.launcher2.ui.launcher.search.rank.FileRow
import de.mm20.launcher2.ui.launcher.search.rank.FileStanding
import de.mm20.launcher2.ui.launcher.search.rank.HiddenText
import de.mm20.launcher2.ui.launcher.search.rank.Keywords
import de.mm20.launcher2.ui.launcher.search.rank.LensCounts
import de.mm20.launcher2.ui.launcher.search.rank.MoreChip
import de.mm20.launcher2.ui.launcher.search.rank.RankCandidate
import de.mm20.launcher2.ui.launcher.search.rank.RankedHit
import de.mm20.launcher2.ui.launcher.search.rank.SectionPlan
import de.mm20.launcher2.ui.launcher.search.rank.SearchRanker
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Everything Search shows, for one query and one [SearchScope].
 *
 * Every local source is queried whatever the lens, then ranked together by [SearchRanker], which
 * alone decides what matches: a source may return more than the query names, and what ranking
 * cannot tie to the query is dropped. The lens only decides which of those results are displayed,
 * so switching lenses is instant.
 */
class SearchVM : ViewModel(), KoinComponent {

    // Every property is declared above init {}: search() runs from there and reads most of them.

    private val context: Context by inject()
    private val favoritesService: FavoritesService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val profileManager: ProfileManager by inject()
    private val notificationRepository: NotificationRepository by inject()
    private val calendarRepository: CalendarRepository by inject()
    private val searchService: SearchService by inject()
    private val tagsService: TagsService by inject()
    private val stringNormalizer: StringNormalizer by inject()

    private val fileSearchSettings: FileSearchSettings by inject()
    private val contactSearchSettings: ContactSearchSettings by inject()
    private val calendarSearchSettings: CalendarSearchSettings by inject()
    private val shortcutSearchSettings: ShortcutSearchSettings by inject()
    private val searchUiSettings: SearchUiSettings by inject()
    private val locationSearchSettings: LocationSearchSettings by inject()
    private val devicePoseProvider: DevicePoseProvider by inject()
    private val searchFilterSettings: SearchFilterSettings by inject()

    val launchOnEnter = searchUiSettings.launchOnEnter
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val searchQuery = mutableStateOf("")
    val isSearchEmpty = mutableStateOf(true)

    /** The lens and the Online and Hidden modifiers. */
    val scope = mutableStateOf(SearchScope())

    /**
     * How many results each lens holds that the query names. A lens with no entry shows no count:
     * with a query, that is a lens holding nothing but guesses.
     */
    val lensCounts = mutableStateOf<Map<SearchLens, Int>>(emptyMap())

    val expandedCategory = mutableStateOf<SearchCategory?>(null)

    /** Zero-query shelf currently revealed above the command deck, or null for a clear canvas. */
    val expandedIdleShelf = mutableStateOf<IdleShelf?>(null)
    val idleShelfDismissed = mutableStateOf(false)
    private var lastAutoExpandedOtpKey: String? = null
    private val dismissedOtpKeys = mutableSetOf<String>()

    val profiles = profileManager.profiles
    val profileStates = profileManager.profileStates
    val hasProfilesPermission = permissionsManager.hasPermission(PermissionGroup.ManageProfiles)

    // Results per source, best first. With no query, the app lists hold every installed app.
    val appResults = mutableStateListOf<Application>()
    val workAppResults = mutableStateListOf<Application>()
    val privateSpaceAppResults = mutableStateListOf<Application>()
    val appShortcutResults = mutableStateListOf<AppShortcut>()
    val fileResults = mutableStateListOf<File>()
    val contactResults = mutableStateListOf<Contact>()
    val calendarResults = mutableStateListOf<CalendarEvent>()
    val articleResults = mutableStateListOf<Article>()
    val websiteResults = mutableStateListOf<Website>()
    val locationResults = mutableStateListOf<Location>()
    val calculatorResults = mutableStateListOf<Calculator>()
    val unitConverterResults = mutableStateListOf<UnitConverter>()
    val timezoneResult = mutableStateOf<TimezoneResult?>(null)
    val dateMathResult = mutableStateOf<DateMathResult?>(null)
    val jotResults = mutableStateListOf<JotTask>()
    val alertResults = mutableStateListOf<NotificationAlertItem>()
    val settingResults = mutableStateListOf<SystemSettingEntry>()

    /** The command the query spells out, if it is shown at all in the current scope. */
    val command = mutableStateOf<CommandMatch?>(null)

    /** The jot the query would save. */
    val jotCapture = mutableStateOf<JotCapture?>(null)

    /**
     * The results the query names, from any source, best first. Only filled in [SearchLens.All]
     * with a query, and only ever with strong results: it is empty when the query names nothing.
     */
    val topHits = mutableStateListOf<SearchHit>()

    /**
     * The first of [topHits], when it is the one result the query plainly means and there is a
     * card for it. It is then drawn as that card, and the top hits list starts after it.
     */
    val hero = mutableStateOf<SearchHit?>(null)

    /** The shortcuts of the app in [hero] that the query found. Its card offers them first. */
    val heroShortcuts = mutableStateListOf<AppShortcut>()

    /** The sources All lists as cards under the top hits, best first. */
    val sectionOrder = mutableStateOf<List<ResultKind>>(emptyList())

    /** The lenses that hold results All does not list, and how many. */
    val moreChips = mutableStateOf<List<MoreChip>>(emptyList())

    /**
     * Where the query goes when it names nothing here: the first target of the deck. Set only in
     * All when there are no top hits, and Enter then runs it.
     */
    val fallback = mutableStateOf<SearchHit.Command?>(null)

    /**
     * The conversations folded into each contact, by the contact's key. A conversation named
     * exactly like a contact is offered on the contact in All, instead of as a row of its own.
     */
    val conversations = mutableStateOf<Map<String, List<AppShortcut>>>(emptyMap())

    /**
     * The keys of the results All leaves out although they matched: conversations folded into a
     * contact, shortcuts offered on the hero card, and files that are only found when files are
     * what is searched.
     */
    val hiddenInAll = mutableStateOf<Set<String>>(emptySet())

    /** The files of the Files lens as rows: bursts of photos from one day are one row. */
    val fileRows = mutableStateOf<List<FileRow<File>>>(emptyList())

    /** The row Enter runs. It is the row that shows the Enter badge, and nothing else ever is. */
    val enterTarget = mutableStateOf<SearchHit?>(null)

    /** The best row on screen, whether or not Enter runs it. The inspector shows it by default. */
    val firstHit = mutableStateOf<SearchHit?>(null)

    // The Now stack, shown in All before anything is typed.
    val nowOtps = mutableStateListOf<NotificationAlertItem>()
    val nowMeeting = mutableStateOf<NowMeeting?>(null)
    val nowJots = mutableStateListOf<JotTask>()

    // What each lens shows before anything is typed.
    val upcomingCalendarEvents = mutableStateListOf<CalendarEvent>()
    val recentMediaFiles = mutableStateListOf<RecentMediaItem>()
    val quickContacts = mutableStateListOf<QuickContactItem>()

    /** Who called or was called lately: every caller with nothing typed, the matching ones otherwise. */
    val recentCalls = mutableStateListOf<RecentCall>()

    val recentQueries = SearchHistoryRepository.queries

    /** The notification the search field is answering. While it is set, Enter sends a reply. */
    val replyTarget = mutableStateOf<NotificationAlertItem?>(null)
    val replyText = mutableStateOf("")

    /** One line shown in the action strip for a moment, to confirm something that left no trace. */
    val notice = mutableStateOf<String?>(null)

    // Opt-in sources. Each is offered once, in its own lens, and never asked for elsewhere.
    val smsAccess = mutableStateOf(false)
    val callLogAccess = mutableStateOf(false)

    val panesInstalled = mutableStateOf(false)

    /** Set for a few seconds after a jot is saved from Search, so it can be undone. */
    val jotSaved = mutableStateOf<JotSaved?>(null)

    /** The jot open in the edit sheet. */
    val editingJot = mutableStateOf<JotTask?>(null)

    val commandDeckDispatchTargets = searchUiSettings.commandDeckDispatchTargets

    /** The same targets, readable while ranking: the first of them is the fallback. */
    private val deckTargetIds = searchUiSettings.commandDeckDispatchTargets
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * True on a single column, where the best result may be drawn as a hero card. Beside the
     * inspector it never is: the inspector is the card.
     */
    private var singleColumn = true

    val favoritesEnabled = searchUiSettings.favorites
    val hideFavorites = mutableStateOf(false)
    val allAppsEnabled = searchUiSettings.allApps

    val selectedAppProfileType = mutableStateOf(Profile.Type.Personal)

    val missingCalendarPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.Calendar),
        calendarSearchSettings.providers,
    ) { perm, providers -> !perm && providers.contains("local") }

    val missingContactsPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.Contacts),
        contactSearchSettings.isProviderEnabled("local")
    ) { perm, enabled -> !perm && enabled }

    val missingLocationPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.Location),
        locationSearchSettings.osmLocations.distinctUntilChanged()
    ) { perm, enabled -> !perm && enabled }

    val missingFilesPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.ExternalStorage),
        fileSearchSettings.localFiles
    ) { perm, enabled -> !perm && enabled }

    val missingAppShortcutPermission = combine(
        permissionsManager.hasPermission(PermissionGroup.AppShortcuts),
        shortcutSearchSettings.enabled,
    ) { perm, enabled -> !perm && enabled }

    private val searchErrors = CoroutineExceptionHandler { _, e ->
        CrashReporter.logException((e as? Exception) ?: RuntimeException(e))
    }

    private val smsCodes = MutableStateFlow<List<NotificationAlertItem>>(emptyList())

    /** Live notifications, codes from SMS, then what was dismissed in the last 48 hours. */
    private val alerts: Flow<List<NotificationAlertItem>> = combine(
        notificationRepository.notifications.map { NotificationAlertEngine.buildAllItems(it, context) },
        smsCodes,
        AlertHistoryRepository.records,
    ) { active, sms, history ->
        val activeKeys = active.mapTo(HashSet()) { it.key }
        AlertFeed.merge(active, sms, AlertHistoryStore.recent(history, activeKeys, System.currentTimeMillis()))
    }

    /** The board's jots, then the finished ones that have left it. */
    private val jots: Flow<List<JotTask>> =
        combine(JotBoardRepository.tasks, JotArchive.tasks) { board, archive -> board + archive }

    private var installedApps: List<InstalledApp> = emptyList()
    private var panesRecipes: List<PanesRecipe> = emptyList()
    private var callLog: List<RecentCall> = emptyList()

    private var previousResults: SearchResults? = null
    private var inputs: Inputs? = null
    private var hitsById: Map<String, SearchHit> = emptyMap()

    private var searchJob: Job? = null
    private var eventsJob: Job? = null
    private var browseJob: Job? = null
    private var jotSavedJob: Job? = null
    private var noticeJob: Job? = null
    private var sourcesJob: Job? = null

    init {
        JotBoardRepository.ensureLoaded(context)
        SearchHistoryRepository.ensureLoaded(context)
        AlertHistoryRepository.start(context)
        search("", forceRestart = true)
        watchUpcomingEvents()
        refreshSources()
        viewModelScope.launch(searchErrors) {
            LocalFileIndex.files.collect { recentMediaFiles.setAll(it) }
        }
        viewModelScope.launch(searchErrors) {
            searchService.getAllApps().collect { apps ->
                installedApps = (apps.standardProfileApps + apps.workProfileApps)
                    .map { InstalledApp(packageName = it.componentName.packageName, label = it.label) }
            }
        }
        viewModelScope.launch(searchErrors) {
            if (SystemSettingsIndex.discover(context)) publish()
        }
        viewModelScope.launch(searchErrors) {
            // Online is the one modifier that sticks between sessions.
            searchFilterSettings.defaultFilter
                .map { it.allowNetwork }
                .distinctUntilChanged()
                .collect { online ->
                    if (scope.value.online != online) {
                        scope.value = scope.value.copy(online = online)
                        search(searchQuery.value, forceRestart = true)
                    }
                }
        }
    }

    // region Scope

    /** Selects [lens], or returns to All if it is already selected. */
    fun selectLens(lens: SearchLens) {
        val before = scope.value
        val after = before.select(lens)
        scope.value = after
        expandedCategory.value = null
        expandedIdleShelf.value = null
        idleShelfDismissed.value = false
        loadBrowseData()
        // Only the network setting changes what is fetched. Everything else is already here.
        if (before.allowNetwork != after.allowNetwork) {
            search(searchQuery.value, forceRestart = true)
        } else {
            publish()
        }
    }

    fun toggleOnline() {
        val online = !scope.value.online
        scope.value = scope.value.copy(online = online)
        viewModelScope.launch(searchErrors) {
            val saved = searchFilterSettings.defaultFilter.first()
            searchFilterSettings.setDefaultFilter(saved.copy(allowNetwork = online))
        }
        search(searchQuery.value, forceRestart = true)
    }

    fun toggleHidden() {
        scope.value = scope.value.toggleHidden()
        search(searchQuery.value, forceRestart = true)
    }

    /** Back to All with nothing typed. Online stays as the user left it. */
    fun toggleIdleShelf(shelf: IdleShelf) {
        val current = de.mm20.launcher2.ui.launcher.search.deck.resolveActiveIdleShelf(
            requested = expandedIdleShelf.value,
            hasRecents = recentMediaFiles.isNotEmpty(),
            hasNow = nowOtps.isNotEmpty() || nowMeeting.value != null,
            hasOtps = nowOtps.isNotEmpty(),
            dismissedAuto = idleShelfDismissed.value,
        )
        if (current == shelf) {
            expandedIdleShelf.value = null
            idleShelfDismissed.value = true
        } else {
            expandedIdleShelf.value = shelf
            idleShelfDismissed.value = false
        }
    }

    fun reset() {
        scope.value = SearchScope(online = scope.value.online)
        expandedCategory.value = null
        expandedIdleShelf.value = null
        idleShelfDismissed.value = false
        editingJot.value = null
        cancelReply()
        search("", forceRestart = true)
        watchUpcomingEvents()
    }

    // endregion

    // region Searching

    fun search(query: String, forceRestart: Boolean = false) {
        if (searchQuery.value == query && !forceRestart) return
        if (searchQuery.value != query) expandedCategory.value = null
        if (query.isNotEmpty()) expandedIdleShelf.value = null
        searchQuery.value = query
        SearchHistoryRepository.draft = query
        isSearchEmpty.value = query.isEmpty()

        val scope = scope.value
        hideFavorites.value = query.isNotEmpty() || scope.lens != SearchLens.All

        searchJob?.cancel()
        searchJob = viewModelScope.launch(searchErrors) {
            val provided: Flow<Provided> = if (query.isEmpty()) allApps(scope) else results(query, scope)
            combine(provided, jots, alerts, tagged(query)) { p, jots, alerts, tags ->
                Inputs(query = query, provided = p, jots = jots, alerts = alerts, tags = tags)
            }.collectLatest { latest ->
                val keys = latest.provided.rankable.map { it.key }.distinct()
                val usage = if (keys.isEmpty()) emptyMap() else searchableRepository.getWeights(keys).first()
                inputs = latest.copy(usage = usage)
                publish()
            }
        }
        loadBrowseData()
    }

    /**
     * The tags the query names, by the key of everything that carries one. Searching for a tag
     * finds what is tagged with it, and ranking has to be told why: the tag is in no label.
     */
    private fun tagged(query: String): Flow<Map<String, List<String>>> = flow {
        emit(emptyMap())
        if (query.isBlank()) return@flow
        // Tags are kept in the launcher's database, which cannot be read before the first unlock.
        if (context.getSystemService(UserManager::class.java)?.isUserUnlocked == false) return@flow
        val named = tagsService.getAllTags().first()
            .filter { SearchRanker.matchBand(query, it, ResultKind.Setting).isWordStart }
            .take(MaxNamedTags)
        if (named.isEmpty()) return@flow
        val byKey = HashMap<String, MutableList<String>>()
        for (tag in named) {
            tagsService.getTaggedItems(tag).first().forEach { byKey.getOrPut(it.key) { mutableListOf() } += tag }
        }
        emit(byKey)
    }

    /**
     * Tells ranking whether Search is one column or a list beside the inspector. Only one column
     * draws the best result as a hero card.
     */
    fun setSingleColumn(single: Boolean) {
        if (singleColumn == single) return
        singleColumn = single
        publish()
    }

    private fun allApps(scope: SearchScope): Flow<Provided> {
        val hiddenKeys = if (scope.hidden) flowOf(emptyList()) else searchableRepository.getKeys(
            maxVisibility = VisibilityLevel.SearchOnly,
            includeTypes = listOf("app"),
        )
        return searchService.getAllApps().combine(hiddenKeys) { apps, hidden ->
            val hiddenSet = hidden.toSet()
            Provided(
                results = SearchResults(apps = apps.standardProfileApps.filterNot { it.key in hiddenSet }),
                workApps = apps.workProfileApps.filterNot { it.key in hiddenSet },
                privateApps = apps.privateSpaceApps.filterNot { it.key in hiddenSet },
            )
        }
    }

    private fun results(query: String, scope: SearchScope): Flow<Provided> {
        val hiddenKeys = if (scope.hidden) flowOf(emptyList()) else searchableRepository.getKeys(
            maxVisibility = VisibilityLevel.Hidden,
        )
        // Avoid firing Wikipedia/Places/Web network requests on 1-2 character queries in All mode.
        val baseFilters = scope.toQueryFilters()
        val effectiveFilters = if (scope.lens == SearchLens.All && query.trim().length < 3) {
            baseFilters.copy(allowNetwork = false)
        } else {
            baseFilters
        }
        return searchService.search(query, filters = effectiveFilters, previousResults)
            .combine(hiddenKeys) { results, hidden ->
                val hiddenSet = hidden.toSet()
                fun <T : SavableSearchable> List<T>?.visible(): List<T>? =
                    this?.filterNot { it.key in hiddenSet }?.distinctBy { it.key }
                Provided(
                    results = results.copy(
                        apps = results.apps.visible(),
                        shortcuts = results.shortcuts.visible(),
                        contacts = results.contacts.visible(),
                        calendars = results.calendars.visible(),
                        files = results.files.visible(),
                        locations = results.locations.visible(),
                    ),
                )
            }
    }

    /** Ranks the latest inputs and updates everything the UI reads. Never suspends. */
    private fun publish() {
        val inputs = inputs ?: return
        val scope = scope.value
        val query = inputs.query
        val results = inputs.provided.results
        val now = System.currentTimeMillis()

        publishNow(inputs, now)

        if (query.isEmpty()) {
            previousResults = SearchResults(apps = results.apps)
            appResults.setAll(results.apps)
            workAppResults.setAll(inputs.provided.workApps)
            privateSpaceAppResults.setAll(inputs.provided.privateApps)
            listOf(
                appShortcutResults, fileResults, contactResults, calendarResults, articleResults,
                websiteResults, locationResults, calculatorResults, unitConverterResults,
                settingResults, topHits, heroShortcuts,
            ).forEach { it.clear() }
            timezoneResult.value = null
            dateMathResult.value = null
            command.value = null
            jotCapture.value = null
            sectionOrder.value = emptyList()
            moreChips.value = emptyList()
            hero.value = null
            fallback.value = null
            conversations.value = emptyMap()
            hiddenInAll.value = emptySet()
            fileRows.value = emptyList()
            enterTarget.value = null
            firstHit.value = null
            recentCalls.setAll(callLog)

            val activeJots = inputs.jots.browseOrder(includeCompleted = scope.hidden)
            jotResults.setAll(activeJots)
            alertResults.setAll(inputs.alerts)
            // Kept so that a jot or alert put in the inspector can be followed as it changes.
            hitsById = buildMap {
                activeJots.forEach { put("jot:${it.id}", SearchHit.Jot(it)) }
                inputs.alerts.forEach { put("alert:${it.key}", SearchHit.Alert(it)) }
            }
            lensCounts.value = buildMap {
                put(SearchLens.Apps, appResults.size + workAppResults.size + privateSpaceAppResults.size)
                if (activeJots.isNotEmpty()) put(SearchLens.Jots, activeJots.size)
                if (inputs.alerts.isNotEmpty()) put(SearchLens.Alerts, inputs.alerts.size)
                val events = upcomingCalendarEvents.count { it.endTime > now }
                if (events > 0) put(SearchLens.Events, events)
            }
            return
        }

        previousResults = results
        workAppResults.clear()
        privateSpaceAppResults.clear()

        val parsedCommand = CommandParser.match(query)
        val timezone = if (parsedCommand == null) TimezoneEngine.parse(query) else null
        val dateMath = if (parsedCommand == null && timezone == null) DateMathEngine.parse(query) else null
        val hasTool = timezone != null || dateMath != null ||
                !results.calculators.isNullOrEmpty() ||
                !results.unitConverters.isNullOrEmpty()
        val capture = captureFor(query, scope, suppressImplied = parsedCommand != null || hasTool, now = now)

        val hits = buildHits(inputs, parsedCommand, capture)
        // Files that matched, but only for someone looking through files.
        val filesOnly = HashSet<String>()
        val candidates = buildCandidates(hits, inputs, parsedCommand, capture, hasTool, filesOnly)
        val ranking = SearchRanker.rank(query, candidates, now)

        // Completed jots only belong in the Jots lens, or anywhere once Hidden is on.
        fun RankedHit.counts(): Boolean {
            val hit = hits[id] ?: return false
            if (hit is SearchHit.Jot && hit.task.isCompleted) return scope.hidden || scope.lens == SearchLens.Jots
            return true
        }

        val ranked = ranking.hits.filter { it.counts() }
        hitsById = hits

        fun <T : SavableSearchable> items(kind: ResultKind): List<T> {
            @Suppress("UNCHECKED_CAST")
            return ranked.filter { it.kind == kind }.mapNotNull { (hits[it.id] as? SearchHit.Item)?.searchable as? T }
        }

        appResults.setAll(items(ResultKind.App))
        appShortcutResults.setAll(items(ResultKind.Shortcut))
        contactResults.setAll(items(ResultKind.Contact))
        calendarResults.setAll(items(ResultKind.Event))
        val files = items<File>(ResultKind.File)
        fileResults.setAll(files)

        val web = items<SavableSearchable>(ResultKind.Web)
        articleResults.setAll(web.filterIsInstance<Article>())
        websiteResults.setAll(web.filterIsInstance<Website>())
        val position = devicePoseProvider.lastCachedLocation
        locationResults.setAll(
            web.filterIsInstance<Location>().let { places ->
                if (position == null) places else places.sortedBy { it.distanceTo(position) }
            }
        )

        jotResults.setAll(ranked.filter { it.kind == ResultKind.Jot }.mapNotNull { (hits[it.id] as? SearchHit.Jot)?.task })
        alertResults.setAll(ranked.filter { it.kind == ResultKind.Alert }.mapNotNull { (hits[it.id] as? SearchHit.Alert)?.item })
        settingResults.setAll(ranked.filter { it.kind == ResultKind.Setting }.mapNotNull { (hits[it.id] as? SearchHit.Setting)?.entry })

        calculatorResults.setAll(results.calculators)
        unitConverterResults.setAll(results.unitConverters)
        timezoneResult.value = timezone
        dateMathResult.value = dateMath
        command.value = parsedCommand
        recentCalls.setAll(RecentCalls.filter(callLog, query))
        jotCapture.value = capture

        lensCounts.value = LensCounts.of(
            hits = ranked,
            lenses = SearchLens.selectable.filter { it != SearchLens.Web || scope.allowNetwork },
            extra = mapOf(SearchLens.People to recentCalls.size),
        )

        fileRows.value = if (scope.lens == SearchLens.Files) {
            EntityFolding.groupBursts(
                files = files,
                id = { it.key },
                isMachineNamed = { FileNames.isMachineGenerated(it.label) },
                folder = { it.path?.substringBeforeLast('/', "") },
                modified = { it.dateModified },
            )
        } else {
            emptyList()
        }

        val isAll = scope.lens == SearchLens.All
        val folds = if (isAll) conversationFolds(ranked, hits) else emptyMap()
        val folded = folds.values.flatMapTo(HashSet()) { it }

        // What can be shown as a row and run with Enter in this scope.
        fun RankedHit.shown(): Boolean = kind != ResultKind.Tool && scope.shows(kind) && id in hits
        // What All lists: everything shown but what belongs to its own lens or to another row.
        fun RankedHit.inAll(): Boolean = shown() && counts() && id !in filesOnly && id !in folded

        // The one result the query plainly means. A computed answer takes its place: the answer
        // is what was asked for.
        val decisive = if (isAll) ranking.decisive { it.inAll() } else null
        val heroHit = decisive
            ?.takeIf { singleColumn && !hasTool }
            ?.let { hits[it.id] }
            ?.takeIf { it.hasHeroCard }
        val chips = heroShortcutsFor(heroHit, ranked, hits) { it.inAll() }
        val chipIds = chips.mapTo(HashSet()) { it.id }

        val top = if (isAll) ranking.topHits { it.inAll() && it.id !in chipIds } else emptyList()
        topHits.setAll(top.mapNotNull { hits[it.id] })
        hero.value = heroHit?.takeIf { it.id == top.firstOrNull()?.id }
        heroShortcuts.setAll(chips.mapNotNull { (hits[it.id] as? SearchHit.Item)?.searchable as? AppShortcut })

        val plan = if (isAll) {
            ranking.sections(top, decisive = decisive != null) { it.inAll() && it.id !in chipIds }
        } else {
            SectionPlan.Empty
        }
        sectionOrder.value = plan.expanded
        moreChips.value = plan.more

        conversations.value = folds.entries.mapNotNull { (contactId, shortcutIds) ->
            val contact = (hits[contactId] as? SearchHit.Item)?.searchable ?: return@mapNotNull null
            contact.key to shortcutIds.mapNotNull { (hits[it] as? SearchHit.Item)?.searchable as? AppShortcut }
        }.toMap()
        hiddenInAll.value = (filesOnly + folded + chipIds)
            .mapNotNullTo(HashSet()) { (hits[it] as? SearchHit.Item)?.searchable?.key }

        // Nothing here is what the query names, so it is offered to the web instead.
        val elsewhere = if (isAll && top.isEmpty() && !hasTool) fallbackFor(query) else null
        fallback.value = elsewhere

        val first = if (isAll) top.firstOrNull() else ranked.firstOrNull { it.shown() }
        val best = first?.let { hits[it.id] }
        firstHit.value = best
        enterTarget.value = when {
            best != null -> best.takeIf { launchOnEnter.value || it is SearchHit.Command || it is SearchHit.SaveJot }
            else -> elsewhere
        }
    }

    /** True for the results that have a hero card of their own. */
    private val SearchHit.hasHeroCard: Boolean
        get() = when (this) {
            is SearchHit.Item -> searchable is Application || searchable is Contact || searchable is File
            is SearchHit.Setting -> true
            else -> false
        }

    /** Which conversation shortcuts belong to which contact, by hit id. */
    private fun conversationFolds(ranked: List<RankedHit>, hits: Map<String, SearchHit>): Map<String, List<String>> {
        val people = ArrayList<EntityFolding.Person>()
        val threads = ArrayList<EntityFolding.Conversation>()
        for (hit in ranked) {
            val item = (hits[hit.id] as? SearchHit.Item)?.searchable ?: continue
            when (item) {
                is Contact -> people += EntityFolding.Person(
                    id = hit.id,
                    name = item.labelOverride ?: item.label,
                    phoneNumbers = item.phoneNumbers.map { it.number },
                )

                is AppShortcut -> threads += EntityFolding.Conversation(hit.id, item.labelOverride ?: item.label)
                else -> Unit
            }
        }
        return EntityFolding.foldConversations(people, threads)
    }

    /**
     * The shortcuts of the hero app among the results, best first: its card offers them, so they
     * are not listed again underneath. No more than the card has room for are taken.
     */
    private fun heroShortcutsFor(
        hero: SearchHit?,
        ranked: List<RankedHit>,
        hits: Map<String, SearchHit>,
        eligible: (RankedHit) -> Boolean,
    ): List<RankedHit> {
        val app = (hero as? SearchHit.Item)?.searchable as? Application ?: return emptyList()
        return ranked
            .asSequence()
            .filter { it.kind == ResultKind.Shortcut && eligible(it) }
            .filter { hit ->
                val shortcut = (hits[hit.id] as? SearchHit.Item)?.searchable as? AppShortcut
                shortcut != null && shortcut.packageName == app.componentName.packageName && shortcut.user == app.user
            }
            .take(EntityFolding.MaxAppChips)
            .toList()
    }

    /** The query, sent to the first target of the deck. */
    private fun fallbackFor(query: String): SearchHit.Command? {
        val text = query.trim()
        if (text.isEmpty()) return null
        val target = DispatchTarget.resolveForDeck(
            customIds = deckTargetIds.value,
            isUnfolded = !singleColumn,
            panesInstalled = panesInstalled.value,
        ).firstOrNull() ?: return null
        return SearchHit.Command(ParsedCommand.DispatchBang(target, text), FallbackId, Certainty.Implied)
    }

    private fun captureFor(query: String, scope: SearchScope, suppressImplied: Boolean, now: Long): JotCapture? {
        val parsed = JotCaptureParser.parse(query, now)
        if (parsed != null) return parsed.takeUnless { it.certainty == Certainty.Implied && suppressImplied }
        // In the Jots lens anything typed can be saved, but it never outranks a matching jot.
        if (scope.lens != SearchLens.Jots) return null
        return JotCaptureParser.parse("j $query", now)?.copy(certainty = Certainty.Implied)
    }

    private fun buildHits(inputs: Inputs, command: CommandMatch?, capture: JotCapture?): Map<String, SearchHit> {
        val results = inputs.provided.results
        val hits = LinkedHashMap<String, SearchHit>()
        fun add(hit: SearchHit) {
            hits[hit.id] = hit
        }
        results.apps?.forEach { add(SearchHit.Item(it, ResultKind.App)) }
        results.shortcuts?.forEach { add(SearchHit.Item(it, ResultKind.Shortcut)) }
        results.contacts?.forEach { add(SearchHit.Item(it, ResultKind.Contact)) }
        results.calendars?.forEach { add(SearchHit.Item(it, ResultKind.Event)) }
        results.files?.forEach { add(SearchHit.Item(it, ResultKind.File)) }
        results.wikipedia?.forEach { add(SearchHit.Item(it, ResultKind.Web)) }
        results.websites?.forEach { add(SearchHit.Item(it, ResultKind.Web)) }
        results.locations?.forEach { add(SearchHit.Item(it, ResultKind.Web)) }
        inputs.jots.forEach { add(SearchHit.Jot(it)) }
        NotificationAlertEngine.filterItems(inputs.alerts, inputs.query).forEach { add(SearchHit.Alert(it)) }
        SystemSettingsIndex.matching(context, inputs.query).forEach { add(SearchHit.Setting(it)) }
        AppSettingsVerbs.match(inputs.query, installedApps).forEachIndexed { rank, match ->
            add(SearchHit.Setting(SystemSettingsIndex.appEntry(match, rank)))
        }
        command?.let { add(SearchHit.Command(it.command, certainty = it.certainty)) }
        if (command == null) smartCommands(inputs.query).forEach { add(it) }
        capture?.let { add(SearchHit.SaveJot(it)) }
        return hits
    }

    /** What the query offers to do when it is a phone number, a link or the name of a Panes recipe. */
    private fun smartCommands(query: String): List<SearchHit.Command> = buildList {
        when (val smart = SmartQuery.detect(query)) {
            is SmartQuery.Phone -> {
                add(SearchHit.Command(ParsedCommand.DirectCall(smart.dialable), "command:dial", Certainty.Implied))
                add(
                    SearchHit.Command(
                        ParsedCommand.DirectWhatsApp(digits = smart.digits, displayNumber = smart.display),
                        "command:whatsapp",
                        Certainty.Implied,
                    )
                )
            }

            is SmartQuery.Url -> add(
                SearchHit.Command(ParsedCommand.OpenUrl(smart.display, smart.address), "command:url", Certainty.Implied)
            )

            null -> Unit
        }
        panesRecipes.forEach { recipe ->
            add(SearchHit.Command(ParsedCommand.OpenPanesRecipe(recipe), "command:panes:${recipe.id}", certainty = null))
        }
    }

    private fun buildCandidates(
        hits: Map<String, SearchHit>,
        inputs: Inputs,
        command: CommandMatch?,
        capture: JotCapture?,
        hasTool: Boolean,
        filesOnly: MutableSet<String>,
    ): List<RankCandidate> {
        val query = inputs.query
        val candidates = ArrayList<RankCandidate>(hits.size + 1)
        for (hit in hits.values) {
            candidates += when (hit) {
                is SearchHit.Item -> hit.toCandidate(
                    query = query,
                    usage = inputs.usage[hit.searchable.key] ?: 0.0,
                    tags = inputs.tags[hit.searchable.key].orEmpty(),
                    filesOnly = filesOnly,
                )
                is SearchHit.Jot -> RankCandidate(
                    id = hit.id,
                    kind = ResultKind.Jot,
                    label = hit.task.text,
                    timestamp = hit.task.dueAt ?: hit.task.createdAt,
                    // One word may be in the title and the next in the note.
                    matchedByProvider = hit.task.detailLines.isNotEmpty() &&
                        HiddenText.mentions(query, (hit.task.detailLines + hit.task.text).joinToString("\n")),
                )

                is SearchHit.Alert -> RankCandidate(
                    id = hit.id,
                    kind = ResultKind.Alert,
                    label = hit.item.title,
                    keywords = listOf(hit.item.appLabel),
                    timestamp = hit.item.postTime,
                    // The message itself is too long to rank as a name, so it only counts as a
                    // mention. A title that holds the query inside a word is ranked as just that.
                    matchedByProvider = HiddenText.mentions(query, hit.item.body) || hit.item.answersCodeQuery(query),
                )

                is SearchHit.Setting -> RankCandidate(
                    id = hit.id,
                    kind = ResultKind.Setting,
                    label = hit.entry.title,
                    keywords = hit.entry.aliases,
                    // "whatsapp notif" names a page outright, the way a bang names a command.
                    certainty = Certainty.Bare.takeIf { hit.entry.packageName != null },
                )

                is SearchHit.Command -> RankCandidate(
                    id = hit.id,
                    kind = ResultKind.Command,
                    label = hit.command.title,
                    certainty = hit.certainty,
                )

                is SearchHit.SaveJot -> RankCandidate(
                    id = hit.id,
                    kind = ResultKind.JotCapture,
                    label = hit.capture.text,
                    certainty = capture?.certainty ?: Certainty.Implied,
                )
            }
        }
        if (hasTool) {
            candidates += RankCandidate(id = SearchHit.ToolId, kind = ResultKind.Tool, label = inputs.query)
        }
        return candidates
    }

    /**
     * What ranking is told about a result. The label is what the row shows; the keywords are the
     * other things it is known by. `matchedByProvider` is set only where the source searched text
     * that is in neither: being returned by a source is not evidence of a match.
     *
     * @param tags the tags on the result that the query names.
     * @param filesOnly collects the files that are results in the Files lens and nowhere else.
     */
    private fun SearchHit.Item.toCandidate(
        query: String,
        usage: Double,
        tags: List<String>,
        filesOnly: MutableSet<String>,
    ): RankCandidate {
        val item = searchable
        val label = item.labelOverride ?: item.label
        var matchedByProvider = false
        var vouched = false
        // False for a name ranking must not read: one no person chose.
        var named = true
        val keywords = buildList {
            addAll(tags)
            // Renamed by the user: still found by the name it came with.
            if (item.labelOverride != null && item.label != label) add(item.label)
            when (item) {
                is Application, is AppShortcut -> {
                    // A name in another script is typed in Latin letters (pinyin, romaji).
                    val typed = stringNormalizer.normalize(label)
                    if (!typed.equals(label, ignoreCase = true)) add(typed)
                    // A shortcut is not a result for its app's name: the app is, and it offers
                    // its shortcuts itself.
                }

                is Contact -> {
                    val numbers = item.phoneNumbers.map { it.number }
                    item.organization?.let { add(it) }
                    numbers.forEach { addAll(Keywords.phone(it)) }
                    item.emailAddresses.forEach { address -> Keywords.email(address.address)?.let { add(it) } }
                    // Digits from the middle of a number: found, but not named.
                    matchedByProvider = HiddenText.dials(query, numbers)
                }

                is CalendarEvent -> {
                    item.location?.let { add(it) }
                    item.calendarName?.let { add(it) }
                }

                is File -> if (item.domain == LocalFileDomain) {
                    val standing = FileStanding.of(query, item.label, item.path.orEmpty(), item.mimeType)
                    if (standing.filesOnly) filesOnly += id
                    named = standing.named
                    vouched = standing.vouched
                    matchedByProvider = standing.guessed
                } else {
                    // A cloud or plugin source searches the contents of its files.
                    matchedByProvider = true
                }

                is Website -> {
                    Keywords.host(item.url)?.let { add(it) }
                    matchedByProvider = true
                }

                // Found by a search engine in the text of the article or the details of the place.
                is Article, is Location -> matchedByProvider = true
                else -> Unit
            }
        }
        return RankCandidate(
            id = id,
            kind = kind,
            label = if (named) label else "",
            keywords = keywords,
            usage = usage,
            timestamp = when (item) {
                is CalendarEvent -> item.startTime ?: item.endTime
                is File -> item.dateModified
                else -> null
            },
            matchedByProvider = matchedByProvider,
            vouched = vouched,
        )
    }

    /** True if the query asks for codes (`otp`, `code`) or types part of this one. */
    private fun NotificationAlertItem.answersCodeQuery(query: String): Boolean {
        val code = otpCode ?: return false
        val typed = query.trim().lowercase()
        return typed in CodeWords || (typed.length >= MinCodeDigits && typed.all { it.isDigit() } && code.contains(typed))
    }

    // endregion

    // region Now and browsing

    private fun publishNow(inputs: Inputs, now: Long) {
        val fresh = now - OtpFreshMillis
        val freshOtps = inputs.alerts
            .filter {
                it.otpCode != null &&
                    it.source != AlertSource.Recent &&
                    it.postTime >= fresh &&
                    it.key !in dismissedOtpKeys
            }
            .take(2)
        val newestKey = freshOtps.firstOrNull()?.key
        if (newestKey != null && newestKey != lastAutoExpandedOtpKey) {
            lastAutoExpandedOtpKey = newestKey
            idleShelfDismissed.value = false
        } else if (newestKey == null) {
            lastAutoExpandedOtpKey = null
        }
        nowOtps.setAll(freshOtps)
        nowJots.setAll(
            inputs.jots
                .filter { !it.isCompleted && (it.pinned || it.isOverdue(now)) }
                .sortedWith(compareByDescending<JotTask> { it.isOverdue(now) }.thenBy { it.dueAt ?: Long.MAX_VALUE })
                .take(MaxNowJots)
        )
        publishMeeting(now)
    }

    private fun publishMeeting(now: Long) {
        val next = upcomingCalendarEvents
            .asSequence()
            .filter { !it.allDay && !it.isTask && it.endTime > now }
            .filter { (it.startTime ?: it.endTime) <= now + MeetingLeadMillis }
            .minByOrNull { it.startTime ?: it.endTime }
        nowMeeting.value = next?.let {
            NowMeeting(event = it, joinUrl = MeetingLinks.find(it.location, it.description))
        }
    }

    private fun watchUpcomingEvents() {
        eventsJob?.cancel()
        eventsJob = viewModelScope.launch(searchErrors) {
            val now = System.currentTimeMillis()
            // Starts a little in the past so a meeting that is under way is still found.
            calendarRepository.findMany(
                from = now - OngoingLookbackMillis,
                to = now + UpcomingDaysMillis,
            ).collectLatest { events ->
                val current = System.currentTimeMillis()
                upcomingCalendarEvents.setAll(
                    events.filter { it.endTime > current }.sortedBy { it.startTime ?: it.endTime }
                )
                publishMeeting(current)
                if (isSearchEmpty.value) publish()
            }
        }
    }

    /** Loads what the selected lens shows before anything is typed. */
    private fun loadBrowseData() {
        if (!isSearchEmpty.value) return
        when (scope.value.lens) {
            SearchLens.Files -> LocalFileIndex.refresh(context)

            SearchLens.People -> {
                browseJob?.cancel()
                browseJob = viewModelScope.launch(searchErrors) {
                    val enabled = contactSearchSettings.isProviderEnabled("local").first()
                    quickContacts.setAll(if (enabled) loadQuickContacts(context) else emptyList())
                }
            }

            else -> Unit
        }
    }

    /** Call when a permission the browse views depend on is granted. */
    fun refreshBrowseData() {
        loadBrowseData()
        watchUpcomingEvents()
        LocalFileIndex.refresh(context, force = true)
    }

    /** Call when the launcher comes back to the front: an opt-in permission may have been granted. */
    fun refreshAccess() {
        val changed = smsAccess.value != SmsOtpReader.hasPermission(context) ||
                callLogAccess.value != RecentCalls.hasPermission(context)
        if (changed) refreshSources()
    }

    /**
     * Reads again everything that changes behind Search's back: recent files, codes that arrived
     * by SMS, the call log and what Panes offers. Call when Search comes on screen, and after one
     * of the opt-in permissions is granted.
     */
    fun refreshSources() {
        smsAccess.value = SmsOtpReader.hasPermission(context)
        callLogAccess.value = RecentCalls.hasPermission(context)
        LocalFileIndex.refresh(context)
        sourcesJob?.cancel()
        sourcesJob = viewModelScope.launch(searchErrors) {
            launch { smsCodes.value = SmsOtpReader.read(context) }
            launch {
                callLog = RecentCalls.load(context)
                recentCalls.setAll(RecentCalls.filter(callLog, searchQuery.value))
            }
            launch {
                panesInstalled.value = PanesBridge.isInstalled(context)
                panesRecipes = PanesBridge.recipes(context, refresh = true)
            }
        }
    }

    fun quickSettings(): List<SystemSettingEntry> = SystemSettingsIndex.quickSettings(context)

    // endregion

    // region Acting on results

    /** Runs the row that shows the Enter badge. Returns false if there is none. */
    fun launchEnterTarget(context: Context): Boolean {
        val target = enterTarget.value ?: return false
        launch(context, target)
        return true
    }

    fun launch(context: Context, hit: SearchHit) {
        when (hit) {
            is SearchHit.Item -> {
                recordQuery()
                hit.searchable.launch(context, null)
                favoritesService.reportLaunch(hit.searchable)
            }

            is SearchHit.Jot -> editingJot.value = hit.task
            is SearchHit.Alert -> {
                val code = hit.item.otpCode
                if (searchQuery.value.isNotBlank() && code != null) {
                    copyToClipboard(context, code, silent = true)
                    showNotice(context.getString(R.string.command_copied_value, code))
                } else {
                    openAlertSource(context, hit.item)
                }
            }
            is SearchHit.Setting -> {
                recordQuery()
                hit.entry.run(context)
            }

            is SearchHit.Command -> {
                recordQuery()
                hit.command.execute(context)
            }

            is SearchHit.SaveJot -> saveJot(hit.capture)
        }
    }

    /** The newest version of [hit]: a jot or alert in the inspector keeps changing under it. */
    fun current(hit: SearchHit): SearchHit? = when (hit) {
        is SearchHit.Jot, is SearchHit.Alert -> hitsById[hit.id]
        else -> hit
    }

    /**
     * Remembers what is typed, so it is one tap away the next time Search opens. It is called when
     * the query led somewhere: a result was opened, it was sent to a target, or it was saved as a
     * jot. A fragment of a word is never remembered.
     */
    fun recordQuery() {
        val query = searchQuery.value
        if (SearchHistoryStore.isWorthKeeping(query)) SearchHistoryRepository.record(context, query)
    }

    fun clearRecentQueries() {
        SearchHistoryRepository.clear(context)
    }

    /** Opens the source notification or app for [item]. Code copying lives on the pill button. */
    fun openAlert(context: Context, item: NotificationAlertItem) {
        openAlertSource(context, item)
    }

    /** Opens whatever the alert came from: the notification's own screen, or failing that its app. */
    fun openAlertSource(context: Context, item: NotificationAlertItem) {
        val intent = item.notification?.contentIntent
        if (intent != null) {
            try {
                intent.sendWithBackgroundPermission(context)
                return
            } catch (e: Exception) {
                CrashReporter.logException(e)
            }
        }
        val candidates = buildList {
            if (item.packageName.isNotBlank()) {
                context.packageManager.getLaunchIntentForPackage(item.packageName)?.let(::add)
            }
            if (item.source == AlertSource.Sms) {
                val defaultSms = try {
                    android.provider.Telephony.Sms.getDefaultSmsPackage(context)
                } catch (_: RuntimeException) {
                    null
                }
                if (!defaultSms.isNullOrBlank()) {
                    context.packageManager.getLaunchIntentForPackage(defaultSms)?.let(::add)
                }
                add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
            }
        }
        for (launch in candidates) {
            if (context.tryStartActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
                return
            }
        }
        showNotice(context.getString(R.string.command_dispatch_failed))
    }

    fun dismissNotification(item: NotificationAlertItem) {
        item.notification?.let { notificationRepository.cancelNotification(it) }
        if (item.otpCode != null) {
            dismissedOtpKeys.add(item.key)
            nowOtps.removeAll { it.key == item.key }
        }
    }

    fun startReply(item: NotificationAlertItem) {
        if (!item.canReply) return
        replyText.value = ""
        replyTarget.value = item
    }

    fun cancelReply() {
        replyTarget.value = null
        replyText.value = ""
    }

    /** Sends what is typed to the notification being answered, and leaves reply mode. */
    fun sendReply(context: Context) {
        val target = replyTarget.value ?: return
        val text = replyText.value
        if (text.isBlank()) return
        cancelReply()
        reply(context, target, text)
    }

    /** Answers [item] through the notification's own reply action. Nothing leaves by any other route. */
    fun reply(context: Context, item: NotificationAlertItem, text: String): Boolean {
        val sent = item.notification?.replyAction?.send(context, text.trim()) == true
        showNotice(
            context.getString(if (sent) R.string.search_reply_sent else R.string.search_reply_failed, item.title)
        )
        return sent
    }

    fun showNotice(text: String) {
        notice.value = text
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(NoticeMillis)
            notice.value = null
        }
    }

    fun joinMeeting(context: Context, meeting: NowMeeting) {
        val url = meeting.joinUrl ?: return
        context.tryStartActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // endregion

    // region Jots

    /** Saves the query as a jot, whether or not it was typed as one. */
    fun saveQueryAsJot() {
        val query = searchQuery.value
        val capture = jotCapture.value ?: JotCaptureParser.parse("j $query") ?: return
        saveJot(capture)
    }

    /** Saves [capture], clears the field and leaves Search open so the next thing can be typed. */
    fun saveJot(capture: JotCapture) {
        if (capture.text.isBlank()) return
        val query = searchQuery.value
        recordQuery()
        val task = JotBoardRepository.addTask(
            context = context,
            text = capture.text,
            bucket = capture.bucket,
            dueAt = capture.dueAt,
            alertTier = capture.tier,
        )
        jotSaved.value = JotSaved(
            task = task,
            query = query,
            timeLabel = capture.timeLabel(twentyFourHours = DateFormat.is24HourFormat(context)),
        )
        search("")
        jotSavedJob?.cancel()
        jotSavedJob = viewModelScope.launch {
            delay(JotSavedMillis)
            jotSaved.value = null
        }
    }

    /** Takes back the jot just saved and puts what was typed back in the field. */
    fun undoJotSave() {
        val saved = jotSaved.value ?: return
        jotSavedJob?.cancel()
        jotSaved.value = null
        JotBoardRepository.deleteTask(context, saved.task.id)
        search(saved.query)
    }

    fun completeJot(task: JotTask) {
        JotBoardRepository.toggleComplete(context, task.id)
    }

    fun snoozeJot(task: JotTask, minutes: Int = 60) {
        JotBoardRepository.snoozeTask(context, task.id, delayMinutes = minutes)
    }

    fun snoozeJotUntil(task: JotTask, timeMillis: Long) {
        JotBoardRepository.snoozeTask(context, task.id, targetTimeMillis = timeMillis)
    }

    fun togglePinJot(task: JotTask) {
        JotBoardRepository.togglePin(context, task.id)
    }

    fun saveJot(base: JotTask, edited: JotTask): JotTask? = JotBoardRepository.saveEdit(context, base, edited)

    fun deleteJot(task: JotTask) {
        JotBoardRepository.deleteTask(context, task.id) ?: JotBoardRepository.deleteArchivedTask(context, task.id)
    }

    // endregion

    // region Profiles and permissions

    fun setProfileLock(profile: Profile?, locked: Boolean) {
        if (isAtLeastApiLevel(28) && profile != null) {
            if (locked) profileManager.lockProfile(profile) else profileManager.unlockProfile(profile)
        }
    }

    fun requestCalendarPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Calendar)
    }

    fun disableCalendarSearch() {
        calendarSearchSettings.setProviderEnabled("local", false)
    }

    fun requestContactsPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Contacts)
    }

    fun disableContactsSearch() {
        contactSearchSettings.setProviderEnabled("local", false)
    }

    fun requestLocationPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.Location)
    }

    fun disableLocationSearch() {
        locationSearchSettings.setOsmLocations(false)
    }

    fun requestFilesPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.ExternalStorage)
    }

    fun disableFilesSearch() {
        fileSearchSettings.setLocalFiles(false)
    }

    fun requestAppShortcutPermission(context: AppCompatActivity) {
        permissionsManager.requestPermission(context, PermissionGroup.AppShortcuts)
    }

    fun disableAppShortcutSearch() {
        shortcutSearchSettings.setEnabled(false)
    }

    fun expandCategory(category: SearchCategory) {
        expandedCategory.value = category
    }

    // endregion

    private fun <T> SnapshotStateList<T>.setAll(items: List<T>?) {
        clear()
        if (items != null) addAll(items)
    }

    /** Pinned first, then by when they are due, then newest. Completed jots go last. */
    private fun List<JotTask>.browseOrder(includeCompleted: Boolean): List<JotTask> {
        return filter { includeCompleted || !it.isCompleted }.sortedWith(
            compareBy<JotTask> { it.isCompleted }
                .thenByDescending { it.pinned }
                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt }
        )
    }

    /** What the providers returned for one query, already stripped of hidden items. */
    private data class Provided(
        val results: SearchResults,
        val workApps: List<Application> = emptyList(),
        val privateApps: List<Application> = emptyList(),
    ) {
        /** Results whose usage is worth looking up. */
        val rankable: List<SavableSearchable>
            get() = buildList {
                results.apps?.let { addAll(it) }
                results.shortcuts?.let { addAll(it) }
                results.contacts?.let { addAll(it) }
                results.calendars?.let { addAll(it) }
                results.files?.let { addAll(it) }
            }
    }

    private data class Inputs(
        val query: String,
        val provided: Provided,
        val jots: List<JotTask>,
        val alerts: List<NotificationAlertItem>,
        val tags: Map<String, List<String>> = emptyMap(),
        val usage: Map<String, Double> = emptyMap(),
    )

    private companion object {
        const val OtpFreshMillis = 10 * 60 * 1000L
        const val MeetingLeadMillis = 60 * 60 * 1000L
        const val OngoingLookbackMillis = 12 * 60 * 60 * 1000L
        const val UpcomingDaysMillis = 14L * 24 * 60 * 60 * 1000L
        const val JotSavedMillis = 4500L
        const val NoticeMillis = 2600L
        const val MaxNowJots = 4

        /** A query that names more tags than this is not a search for a tag. */
        const val MaxNamedTags = 3

        const val FallbackId = "command:fallback"
        const val LocalFileDomain = "file"
        const val MinCodeDigits = 3
        val CodeWords = setOf("otp", "code", "2fa", "pin", "verify")
    }
}


enum class SearchCategory {
    Apps,
    Calculator,
    Calendar,
    Contacts,
    Files,
    UnitConverter,
    Articles,
    Website,
    Location,
    Shortcuts,
    Jots,
    Alerts,
    Settings,
}

/** A zero-query panel that starts collapsed above the command deck and expands on tap. */
enum class IdleShelf {
    Recents,
    Now,
}
