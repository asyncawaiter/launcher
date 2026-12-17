package de.mm20.launcher2.ui.launcher.search

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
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
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.launcher.search.calculator.CalculatorResults
import de.mm20.launcher2.ui.launcher.search.calendar.CalendarResults
import de.mm20.launcher2.ui.launcher.search.command.CommandScope
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertEngine
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertResults
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertsCardContent
import de.mm20.launcher2.ui.launcher.search.command.ParsedCommandCard
import de.mm20.launcher2.ui.launcher.search.command.QuickContactsCard
import de.mm20.launcher2.ui.launcher.search.command.RecentFilesCard
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsCardContent
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsResults
import de.mm20.launcher2.ui.launcher.search.command.TimezoneResultCard
import de.mm20.launcher2.ui.launcher.search.command.TopAppInlineShortcuts
import de.mm20.launcher2.ui.launcher.search.common.ShowAllButton
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import de.mm20.launcher2.ui.launcher.search.contacts.ContactResults
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavorites
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavoritesVM
import de.mm20.launcher2.ui.launcher.search.files.FileResults
import de.mm20.launcher2.ui.launcher.search.filters.SearchFilters
import de.mm20.launcher2.ui.launcher.search.location.LocationResults
import de.mm20.launcher2.ui.launcher.search.shortcut.ShortcutResults
import de.mm20.launcher2.ui.launcher.search.unitconverter.UnitConverterResults
import de.mm20.launcher2.ui.launcher.search.website.WebsiteResults
import de.mm20.launcher2.ui.launcher.search.wikipedia.ArticleResults
import de.mm20.launcher2.ui.launcher.sheets.HiddenItemsSheet
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.theme.transparency.transparency
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.zip

@Composable
fun SearchColumn(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    reverse: Boolean = false,
    userScrollEnabled: Boolean = true,
    onHideKeyboard: () -> Unit = {},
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

    val hideFavs by viewModel.hideFavorites
    val favoritesEnabled by viewModel.favoritesEnabled.collectAsState(false)
    val allAppsEnabled by viewModel.allAppsEnabled.collectAsState(false)

    val apps = viewModel.appResults
    val workApps = viewModel.workAppResults
    val privateApps = viewModel.privateSpaceAppResults
    val profiles by viewModel.profiles.collectAsState(emptyList())
    val profileStates by viewModel.profileStates.collectAsState(emptyMap())

    val appShortcuts = viewModel.appShortcutResults
    val contacts = viewModel.contactResults
    val files = viewModel.fileResults
    val events = viewModel.calendarResults
    val unitConverter = viewModel.unitConverterResults
    val calculator = viewModel.calculatorResults
    val wikipedia = viewModel.articleResults
    val locations = viewModel.locationResults
    val website = viewModel.websiteResults
    val hiddenResults = viewModel.hiddenResults

    val bestMatch by viewModel.bestMatch

    val query by viewModel.searchQuery
    val isSearchEmpty by viewModel.isSearchEmpty
    val activeScope by viewModel.activeScope
    val currentFilters by viewModel.filters
    val isNarrowedByFilters = !currentFilters.allCategoriesEnabled
    val parsedCommand by viewModel.parsedCommand
    val timezoneResult by viewModel.timezoneResult
    val systemSettings = viewModel.systemSettingResults
    val upcomingEvents = viewModel.upcomingCalendarEvents
    val recentMediaFiles = viewModel.recentMediaFiles
    val quickContacts = viewModel.quickContacts
    val rawNotifications by viewModel.activeNotifications.collectAsState(emptyList())
    val twoColumnSpotlight by viewModel.unfoldedTwoColumnSearch.collectAsState(true)

    val allAlertItems = remember(rawNotifications) {
        NotificationAlertEngine.buildAllItems(rawNotifications, context)
    }
    val alertItems = remember(allAlertItems, query) {
        NotificationAlertEngine.filterItems(allAlertItems, query)
    }
    val recentOtpAlerts = remember(allAlertItems) {
        val cutoff = System.currentTimeMillis() - 5L * 60 * 1000L
        allAlertItems
            .filter { it.otpCode != null && it.notification.postTime >= cutoff }
            .take(2)
    }

    val missingCalendarPermission by viewModel.missingCalendarPermission.collectAsState(false)
    val missingShortcutsPermission by viewModel.missingAppShortcutPermission.collectAsState(false)
    val missingContactsPermission by viewModel.missingContactsPermission.collectAsState(false)
    val missingLocationPermission by viewModel.missingLocationPermission.collectAsState(false)
    val missingFilesPermission by viewModel.missingFilesPermission.collectAsState(false)
    val hasProfilesPermission by viewModel.hasProfilesPermission.collectAsState(false)

    LaunchedEffect(
        activeScope,
        isSearchEmpty,
        missingContactsPermission,
        missingFilesPermission,
        missingCalendarPermission,
    ) {
        if (isSearchEmpty && (activeScope == CommandScope.Files || activeScope == CommandScope.Calendar || activeScope == CommandScope.People)) {
            viewModel.refreshZeroQueryScope(activeScope, context)
        }
    }

    val pinnedTags by favoritesVM.pinnedTags.collectAsState(emptyList())
    val selectedTag by favoritesVM.effectiveSelectedTag.collectAsState(null)
    val compactTags by favoritesVM.compactTags.collectAsState(false)
    val favoritesEditButton by favoritesVM.showEditButton.collectAsState(false)
    val favoritesTagsExpanded by favoritesVM.tagsExpanded.collectAsState(false)
    val showFavoritesTab by favoritesVM.showFavoritesTab.collectAsState(false)

    val expandedCategory: SearchCategory? by viewModel.expandedCategory

    var selectedAppProfileIndex by remember { mutableIntStateOf(-1) }
    var selectedAppIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedContactIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedFileIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedCalendarIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedLocationIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedShortcutIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedArticleIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedWebsiteIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedSpotlightKey: String? by remember(query) { mutableStateOf(null) }

    val showFilters by viewModel.showFilters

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

    AnimatedContent(
        showFilters,
        modifier = modifier.padding(horizontal = 8.dp),
        transitionSpec = { fadeIn(tween(90)) togetherWith fadeOut(tween(70)) },
    ) {
        if (it) {
            BackHandler {
                viewModel.showFilters.value = false
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = if (reverse) Alignment.BottomCenter else Alignment.TopCenter,
            ) {
                SearchFilters(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
                            MaterialTheme.shapes.medium
                        )
                        .padding(12.dp),
                    filters = viewModel.filters.value,
                    onFiltersChange = {
                        viewModel.setFilters(it)
                    }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = state,
                userScrollEnabled = userScrollEnabled,
                contentPadding = paddingValues,
                reverseLayout = reverse,
            ) {
                if (!hideFavs && favoritesEnabled && activeScope == CommandScope.All && !isNarrowedByFilters) {
                    SearchFavorites(
                        favorites = favorites,
                        selectedTag = selectedTag,
                        pinnedTags = pinnedTags,
                        tagsExpanded = favoritesTagsExpanded,
                        onSelectTag = { favoritesVM.selectTag(it) },
                        reverse = reverse,
                        onExpandTags = {
                            favoritesVM.setTagsExpanded(it)
                        },
                        compactTags = compactTags,
                        editButton = favoritesEditButton,
                        showFavoritesTab = showFavoritesTab,
                    )
                } else {
                    // Empty item to maintain scroll position
                    item(key = "favorites") {
                    }
                }

                // 1. Top-priority keyboard bang / OS command card & instant timezone converter
                ParsedCommandCard(command = parsedCommand)
                if (activeScope == CommandScope.All && currentFilters.tools) {
                    TimezoneResultCard(result = timezoneResult)
                }

                // 2. Auto-pinned fresh OTP banner (within 5 min) on idle unfiltered All view
                if (isSearchEmpty && activeScope == CommandScope.All && !isNarrowedByFilters && recentOtpAlerts.isNotEmpty()) {
                    NotificationAlertResults(
                        alerts = recentOtpAlerts,
                        onDismissNotification = { viewModel.dismissNotification(it) },
                    )
                }

                // 3. Zero-query live scope browse views
                if (isSearchEmpty && activeScope != CommandScope.All) {
                    when (activeScope) {
                        CommandScope.Calendar -> {
                            CalendarResults(
                                events = upcomingEvents,
                                missingPermission = missingCalendarPermission,
                                onPermissionRequest = {
                                    viewModel.requestCalendarPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableCalendarSearch()
                                },
                                reverse = reverse,
                                selectedIndex = selectedCalendarIndex,
                                onSelect = { selectedCalendarIndex = it },
                                highlightedItem = null,
                                truncate = false,
                                onShowAll = {},
                            )
                        }

                        CommandScope.Files -> {
                            RecentFilesCard(
                                files = recentMediaFiles,
                                showEmptyState = true,
                            )
                        }

                        CommandScope.Settings -> {
                            SystemSettingsResults(
                                settings = systemSettings,
                                showHeader = true,
                            )
                        }

                        CommandScope.Alerts -> {
                            NotificationAlertResults(
                                alerts = alertItems,
                                onDismissNotification = { viewModel.dismissNotification(it) },
                                showEmptyState = true,
                            )
                        }

                        CommandScope.People -> {
                            if (missingContactsPermission) {
                                ContactResults(
                                    contacts = emptyList(),
                                    missingPermission = true,
                                    onPermissionRequest = {
                                        viewModel.requestContactsPermission(context as AppCompatActivity)
                                    },
                                    onPermissionRequestRejected = {
                                        viewModel.disableContactsSearch()
                                    },
                                    reverse = reverse,
                                    selectedIndex = selectedContactIndex,
                                    onSelect = { selectedContactIndex = it },
                                    highlightedItem = null,
                                    truncate = false,
                                    onShowAll = {},
                                )
                            } else {
                                QuickContactsCard(
                                    contacts = quickContacts,
                                    showEmptyState = true,
                                )
                            }
                        }

                        CommandScope.Apps, CommandScope.All -> Unit
                    }
                }

                // Surface instant math/unit results whenever Tools filter is enabled
                if (!isSearchEmpty && activeScope == CommandScope.All && currentFilters.tools) {
                    UnitConverterResults(
                        converters = unitConverter,
                        reverse = reverse,
                        truncate = expandedCategory != SearchCategory.UnitConverter,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.UnitConverter)
                        }
                    )
                    CalculatorResults(
                        calculator,
                        reverse = reverse
                    )
                }

                val showAppsList = (activeScope == CommandScope.All || activeScope == CommandScope.Apps) && currentFilters.apps
                if (showAppsList && isSearchEmpty && profiles.size > 1 && allAppsEnabled) {
                    val visibleProfiles by derivedStateOf {
                        profiles.filter { profileStates[it.type]?.hidden == false }
                    }
                    val selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex) ?: visibleProfiles.firstOrNull()
                    AppResults(
                        apps = when (selectedProfile?.type) {
                            Profile.Type.Private -> privateApps
                            Profile.Type.Work -> workApps
                            else -> apps
                        },
                        highlightedItem = bestMatch as? Application,
                        profiles = visibleProfiles,
                        profileStates = profileStates,
                        selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex),
                        onProfileSelected = {
                            selectedAppProfileIndex = visibleProfiles.indexOf(it)
                            onHideKeyboard()
                        },
                        onProfileLockChange = { p, l ->
                            viewModel.setProfileLock(p, l)
                        },
                        columns = columns,
                        reverse = reverse,
                        showProfileLockControls = hasProfilesPermission,
                        showList = showList,
                        selectedIndex = selectedAppIndex,
                        onSelect = { selectedAppIndex = it },
                    )
                } else if (showAppsList && (!isSearchEmpty || allAppsEnabled)) {
                    AppResults(
                        apps = apps,
                        highlightedItem = bestMatch as? Application,
                        columns = columns,
                        reverse = reverse,
                        showList = showList,
                        selectedIndex = selectedAppIndex,
                        onSelect = { selectedAppIndex = it },
                    )
                    if (!isSearchEmpty && apps.isNotEmpty()) {
                        TopAppInlineShortcuts(topApp = apps.firstOrNull())
                    }
                }

                if (!isSearchEmpty) {
                    val showAlertsInSearch = activeScope == CommandScope.Alerts ||
                        (activeScope == CommandScope.All && !isNarrowedByFilters)
                    val showSettingsInSearch = activeScope == CommandScope.Settings ||
                        (activeScope == CommandScope.All && !isNarrowedByFilters)
                    val leftHasContent = (showAlertsInSearch && alertItems.isNotEmpty()) ||
                        (currentFilters.events && events.isNotEmpty()) ||
                        (currentFilters.contacts && contacts.isNotEmpty()) ||
                        (currentFilters.shortcuts && appShortcuts.isNotEmpty())
                    val rightHasContent = (showSettingsInSearch && systemSettings.isNotEmpty()) ||
                        (currentFilters.files && files.isNotEmpty()) ||
                        (currentFilters.places && locations.isNotEmpty()) ||
                        (currentFilters.articles && wikipedia.isNotEmpty()) ||
                        (currentFilters.websites && website.isNotEmpty())
                    val hasMissingPermission = (currentFilters.events && missingCalendarPermission) ||
                        (currentFilters.shortcuts && missingShortcutsPermission) ||
                        (currentFilters.contacts && missingContactsPermission) ||
                        (currentFilters.places && missingLocationPermission) ||
                        (currentFilters.files && missingFilesPermission)
                    val useTwoColumnSpotlight = isUnfolded &&
                        twoColumnSpotlight &&
                        !reverse &&
                        !hasMissingPermission &&
                        activeScope == CommandScope.All &&
                        !isNarrowedByFilters &&
                        expandedCategory == null &&
                        leftHasContent &&
                        rightHasContent

                    if (useTwoColumnSpotlight) {
                        item(key = "unfolded-spotlight-two-column") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                // Left pane: Alerts, Calendar, Contacts, App Shortcuts
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (alertItems.isNotEmpty()) {
                                        NotificationAlertsCardContent(
                                            alerts = alertItems.take(3),
                                            onDismissNotification = { viewModel.dismissNotification(it) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (events.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "Calendar",
                                            items = events,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? CalendarEvent,
                                            truncateCount = 5,
                                            onShowAll = { viewModel.expandCategory(SearchCategory.Calendar) },
                                        )
                                    }
                                    if (contacts.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "People",
                                            items = contacts,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? Contact,
                                            truncateCount = 5,
                                            onShowAll = { viewModel.expandCategory(SearchCategory.Contacts) },
                                        )
                                    }
                                    if (appShortcuts.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "App shortcuts",
                                            items = appShortcuts,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? AppShortcut,
                                            truncateCount = 5,
                                            onShowAll = { viewModel.expandCategory(SearchCategory.Shortcuts) },
                                        )
                                    }
                                }

                                // Right pane: System Settings, Files, Locations, Wikipedia, Websites
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (systemSettings.isNotEmpty()) {
                                        SystemSettingsCardContent(
                                            settings = systemSettings,
                                            showHeader = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (files.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "Files",
                                            items = files,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? File,
                                            truncateCount = 5,
                                            onShowAll = { viewModel.expandCategory(SearchCategory.Files) },
                                        )
                                    }
                                    if (locations.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "Places",
                                            items = locations,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? Location,
                                            truncateCount = 4,
                                            onShowAll = { viewModel.expandCategory(SearchCategory.Location) },
                                        )
                                    }
                                    if (wikipedia.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "Wikipedia",
                                            items = wikipedia,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? Article,
                                            truncateCount = 3,
                                            onShowAll = null,
                                        )
                                    }
                                    if (website.isNotEmpty()) {
                                        SpotlightCategoryCard(
                                            title = "Websites",
                                            items = website,
                                            selectedKey = selectedSpotlightKey,
                                            onSelectKey = { selectedSpotlightKey = it },
                                            highlightedItem = bestMatch as? Website,
                                            truncateCount = 3,
                                            onShowAll = null,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Matching Notifications / OTP alerts (only when Alerts scope or unfiltered All)
                        if (showAlertsInSearch && alertItems.isNotEmpty()) {
                            NotificationAlertResults(
                                alerts = if (activeScope == CommandScope.Alerts) alertItems else alertItems.take(3),
                                onDismissNotification = { viewModel.dismissNotification(it) },
                            )
                        }

                        // Matching Android System Settings (only when Settings scope or unfiltered All)
                        if (showSettingsInSearch) {
                            SystemSettingsResults(
                                settings = systemSettings,
                                showHeader = activeScope == CommandScope.All && systemSettings.isNotEmpty(),
                            )
                        }

                        if (currentFilters.shortcuts) {
                            ShortcutResults(
                                shortcuts = appShortcuts,
                                missingPermission = missingShortcutsPermission,
                                onPermissionRequest = {
                                    viewModel.requestAppShortcutPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableAppShortcutSearch()
                                },
                                reverse = reverse,
                                selectedIndex = selectedShortcutIndex,
                                onSelect = { selectedShortcutIndex = it },
                                highlightedItem = bestMatch as? AppShortcut,
                                truncate = expandedCategory != SearchCategory.Shortcuts,
                                onShowAll = {
                                    viewModel.expandCategory(SearchCategory.Shortcuts)
                                },
                            )
                        }

                        if (currentFilters.events) {
                            CalendarResults(
                                events = events,
                                missingPermission = missingCalendarPermission,
                                onPermissionRequest = {
                                    viewModel.requestCalendarPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableCalendarSearch()
                                },
                                reverse = reverse,
                                selectedIndex = selectedCalendarIndex,
                                onSelect = { selectedCalendarIndex = it },
                                highlightedItem = bestMatch as? CalendarEvent,
                                truncate = expandedCategory != SearchCategory.Calendar,
                                onShowAll = {
                                    viewModel.expandCategory(SearchCategory.Calendar)
                                }
                            )
                        }

                        if (currentFilters.contacts) {
                            ContactResults(
                                contacts = contacts,
                                missingPermission = missingContactsPermission,
                                onPermissionRequest = {
                                    viewModel.requestContactsPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableContactsSearch()
                                },
                                reverse = reverse,
                                selectedIndex = selectedContactIndex,
                                onSelect = { selectedContactIndex = it },
                                highlightedItem = bestMatch as? Contact,
                                truncate = expandedCategory != SearchCategory.Contacts,
                                onShowAll = {
                                    viewModel.expandCategory(SearchCategory.Contacts)
                                },
                            )
                        }

                        if (currentFilters.places) {
                            LocationResults(
                                locations = locations,
                                missingPermission = missingLocationPermission,
                                onPermissionRequest = {
                                    viewModel.requestLocationPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableLocationSearch()
                                },
                                reverse = reverse,
                                selectedIndex = selectedLocationIndex,
                                onSelect = { selectedLocationIndex = it },
                                highlightedItem = bestMatch as? Location,
                                truncate = expandedCategory != SearchCategory.Location,
                                onShowAll = {
                                    viewModel.expandCategory(SearchCategory.Location)
                                }
                            )
                        }

                        if (currentFilters.articles) {
                            ArticleResults(
                                articles = wikipedia,
                                selectedIndex = selectedArticleIndex,
                                onSelect = { selectedArticleIndex = it },
                                highlightedItem = bestMatch as? Article,
                                reverse = reverse,
                            )
                        }

                        if (currentFilters.websites) {
                            WebsiteResults(
                                websites = website,
                                selectedIndex = selectedWebsiteIndex,
                                onSelect = { selectedWebsiteIndex = it },
                                highlightedItem = bestMatch as? Website,
                                reverse = reverse,
                            )
                        }

                        if (currentFilters.files) {
                            FileResults(
                                files = files,
                                onPermissionRequest = {
                                    viewModel.requestFilesPermission(context as AppCompatActivity)
                                },
                                onPermissionRequestRejected = {
                                    viewModel.disableFilesSearch()
                                },
                                reverse = reverse,
                                highlightedItem = bestMatch as? File,
                                missingPermission = missingFilesPermission,
                                selectedIndex = selectedFileIndex,
                                onSelect = {
                                    selectedFileIndex = it
                                },
                                truncate = expandedCategory != SearchCategory.Files,
                                onShowAll = {
                                    viewModel.expandCategory(SearchCategory.Files)
                                }
                            )
                        }
                    }
                }

                // Helpful filtered-mode prompt / empty state when narrowed to specific facets
                if (activeScope == CommandScope.All && isNarrowedByFilters) {
                    val hasAnyVisibleFilteredResult =
                        parsedCommand != null ||
                        (currentFilters.apps && apps.isNotEmpty()) ||
                        (currentFilters.shortcuts && (appShortcuts.isNotEmpty() || (!isSearchEmpty && missingShortcutsPermission))) ||
                        (currentFilters.contacts && (contacts.isNotEmpty() || (!isSearchEmpty && missingContactsPermission))) ||
                        (currentFilters.events && (events.isNotEmpty() || (!isSearchEmpty && missingCalendarPermission))) ||
                        (currentFilters.files && (files.isNotEmpty() || (!isSearchEmpty && missingFilesPermission))) ||
                        (currentFilters.places && (locations.isNotEmpty() || (!isSearchEmpty && missingLocationPermission))) ||
                        (currentFilters.articles && wikipedia.isNotEmpty()) ||
                        (currentFilters.websites && website.isNotEmpty()) ||
                        (currentFilters.tools && (calculator.isNotEmpty() || unitConverter.isNotEmpty() || timezoneResult != null))

                    if (!hasAnyVisibleFilteredResult) {
                        item(key = "filtered-mode-status") {
                            FilteredModeStatusCard(
                                filters = currentFilters,
                                query = query,
                                onEnableOnline = { viewModel.toggleOnlineResults() },
                                onResetFilters = { viewModel.resetFilters() },
                            )
                        }
                    }
                }
            }
        }

    }


    val sheetManager = LocalBottomSheetManager.current
    HiddenItemsSheet(
        expanded = sheetManager.hiddenItemsSheetShown.value,
        items = hiddenResults,
        onDismiss = { sheetManager.dismissHiddenItemsSheet() })
}


fun LazyListScope.SingleResult(
    highlight: Boolean = false,
    content: @Composable (() -> Unit)?
) {
    if (content == null) return
    item {
        LauncherCard(
            modifier = Modifier
                .padding(
                    horizontal = 8.dp,
                    vertical = 4.dp,
                ),
            color = if (highlight) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface.copy(MaterialTheme.transparency.surface)
        ) {
            content()
        }
    }
}

@Composable
private fun <T : SavableSearchable> SpotlightCategoryCard(
    title: String,
    items: List<T>,
    selectedKey: String?,
    onSelectKey: (String?) -> Unit,
    highlightedItem: T?,
    truncateCount: Int,
    onShowAll: (() -> Unit)?,
) {
    val visibleItems = if (items.size > truncateCount) items.subList(0, truncateCount) else items
    LauncherCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            )
            visibleItems.forEachIndexed { index, item ->
                key(item.key) {
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        )
                    }
                    val showDetails = item.key == selectedKey
                    ListItem(
                        modifier = Modifier.fillMaxWidth(),
                        item = item,
                        showDetails = showDetails,
                        onShowDetails = { onSelectKey(if (it) item.key else null) },
                        highlight = highlightedItem?.key == item.key,
                    )
                }
            }
            if (onShowAll != null && items.size > truncateCount) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )
                ShowAllButton(onShowAll = onShowAll)
            }
        }
    }
}

@Composable
private fun FilteredModeStatusCard(
    filters: SearchFilters,
    query: String,
    onEnableOnline: () -> Unit,
    onResetFilters: () -> Unit,
) {
    val activeLabels = buildList {
        if (filters.apps) add("Apps")
        if (filters.shortcuts) add("Shortcuts")
        if (filters.contacts) add("People")
        if (filters.events) add("Calendar")
        if (filters.files) add("Files")
        if (filters.articles) add("Wiki")
        if (filters.websites) add("Web")
        if (filters.places) add("Places")
        if (filters.tools) add("Tools")
    }
    val needsOnline = (filters.articles || filters.websites || filters.places) && !filters.allowNetwork
    val trimmed = query.trim()

    val hint = when {
        needsOnline -> "Turn on Online search to fetch live results for ${activeLabels.joinToString(", ")}."
        trimmed.isEmpty() -> when {
            filters.articles && activeLabels.size == 1 -> "Type a topic (2+ chars) to search Wikipedia articles."
            filters.websites && activeLabels.size == 1 -> "Type a site or domain (e.g. github.com or reddit) to preview."
            filters.places && activeLabels.size == 1 -> "Type a nearby place or category (e.g. cafe, pharmacy, atm)."
            filters.tools && activeLabels.size == 1 -> "Type math (24*18), units (100 usd in inr), or timezones (3pm pst in ist)."
            else -> "Type to search only in ${activeLabels.joinToString(" · ")}."
        }
        filters.articles && activeLabels.size == 1 && trimmed.length < 2 ->
            "Type at least 2 characters to search Wikipedia."
        filters.websites && activeLabels.size == 1 && trimmed.contains(' ') ->
            "Web filter previews URLs & domains (e.g. github.com) — use Google in the deck for web search."
        filters.places && activeLabels.size == 1 ->
            "No nearby OpenStreetMap places matched \"$trimmed\" within search radius."
        else -> "No matches for \"$trimmed\" in ${activeLabels.joinToString(" · ")}."
    }

    LauncherCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.tune_24px),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Filtered: ${activeLabels.joinToString(" · ")}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (needsOnline) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onEnableOnline),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)),
                ) {
                    Text(
                        text = "Turn Online on",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onResetFilters),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                ) {
                    Text(
                        text = "Reset",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

