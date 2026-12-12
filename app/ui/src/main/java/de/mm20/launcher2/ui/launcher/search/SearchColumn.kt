package de.mm20.launcher2.ui.launcher.search

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import de.mm20.launcher2.search.Website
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
    val parsedCommand by viewModel.parsedCommand
    val timezoneResult by viewModel.timezoneResult
    val systemSettings = viewModel.systemSettingResults
    val upcomingEvents = viewModel.upcomingCalendarEvents
    val recentMediaFiles = viewModel.recentMediaFiles
    val quickContacts = viewModel.quickContacts
    val rawNotifications by viewModel.activeNotifications.collectAsState(emptyList())
    val twoColumnSpotlight by viewModel.unfoldedTwoColumnSearch.collectAsState(true)

    val alertItems = remember(rawNotifications, query) {
        NotificationAlertEngine.buildItems(rawNotifications, context, query)
    }
    val recentOtpAlerts = remember(rawNotifications) {
        val cutoff = System.currentTimeMillis() - 5L * 60 * 1000L
        NotificationAlertEngine.buildItems(rawNotifications, context, "")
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
                if (!hideFavs && favoritesEnabled && activeScope == CommandScope.All) {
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
                TimezoneResultCard(result = timezoneResult)

                // 2. Auto-pinned fresh OTP banner (within 5 min) on idle All view
                if (isSearchEmpty && activeScope == CommandScope.All && recentOtpAlerts.isNotEmpty()) {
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

                val showAppsList = activeScope == CommandScope.All || activeScope == CommandScope.Apps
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
                    // When searching, surface instant math/unit results above apps
                    if (!isSearchEmpty && activeScope == CommandScope.All) {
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
                    val leftHasContent = alertItems.isNotEmpty() ||
                        events.isNotEmpty() ||
                        contacts.isNotEmpty() ||
                        appShortcuts.isNotEmpty()
                    val rightHasContent = systemSettings.isNotEmpty() ||
                        files.isNotEmpty() ||
                        locations.isNotEmpty() ||
                        wikipedia.isNotEmpty() ||
                        website.isNotEmpty()
                    val hasMissingPermission = missingCalendarPermission ||
                        missingShortcutsPermission ||
                        missingContactsPermission ||
                        missingLocationPermission ||
                        missingFilesPermission
                    val useTwoColumnSpotlight = isUnfolded &&
                        twoColumnSpotlight &&
                        !reverse &&
                        !hasMissingPermission &&
                        activeScope == CommandScope.All &&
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
                        // Matching Notifications / OTP alerts
                        if ((activeScope == CommandScope.All || activeScope == CommandScope.Alerts) && alertItems.isNotEmpty()) {
                            NotificationAlertResults(
                                alerts = if (activeScope == CommandScope.Alerts) alertItems else alertItems.take(3),
                                onDismissNotification = { viewModel.dismissNotification(it) },
                            )
                        }

                        // Matching Android System Settings
                        if (activeScope == CommandScope.All || activeScope == CommandScope.Settings) {
                            SystemSettingsResults(
                                settings = systemSettings,
                                showHeader = activeScope == CommandScope.All && systemSettings.isNotEmpty(),
                            )
                        }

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

                        if (!showAppsList) {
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
                        ArticleResults(
                            articles = wikipedia,
                            selectedIndex = selectedArticleIndex,
                            onSelect = { selectedArticleIndex = it },
                            highlightedItem = bestMatch as? Article,
                            reverse = reverse,
                        )
                        WebsiteResults(
                            websites = website,
                            selectedIndex = selectedWebsiteIndex,
                            onSelect = { selectedWebsiteIndex = it },
                            highlightedItem = bestMatch as? Website,
                            reverse = reverse,
                        )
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

