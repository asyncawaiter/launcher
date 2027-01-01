package de.mm20.launcher2.ui.launcher.sheets

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIcon
import de.mm20.launcher2.preferences.DockIconSwipeAction
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.widgets.clock.parts.DockItemIcon
import de.mm20.launcher2.ui.launcher.widgets.clock.parts.DockToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.abs
import kotlin.math.sign

class ConfigureDockSheetVM : ViewModel(), KoinComponent {
    private val uiSettings: UiSettings by inject()
    private val appRepository: AppRepository by inject()
    private val iconService: IconService by inject()
    private val appShortcutRepository: AppShortcutRepository by inject()
    private val favoritesService: FavoritesService by inject()

    val dockKeys = uiSettings.dockApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val dockShortcuts = uiSettings.dockApps
        .flatMapLatest { appShortcutRepository.findByKeys(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val dockShowBackground = uiSettings.dockShowBackground
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    val homeScreenGoogleBar = uiSettings.homeScreenGoogleBar
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    val dockSwipeUpActions = uiSettings.dockSwipeUpActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyMap())

    val allApps = MutableStateFlow<List<Application>>(emptyList())
    val loading = MutableStateFlow(true)

    fun loadApps() {
        viewModelScope.launch(Dispatchers.Default) {
            loading.value = true
            val apps = appRepository.findMany().first { it.isNotEmpty() }.distinctBy { it.key }.sorted()
            allApps.value = apps
            loading.value = false
        }
    }

    fun toggleApp(key: String) {
        val current = dockKeys.value.toMutableList()
        if (current.contains(key)) {
            current.remove(key)
        } else {
            current.add(key)
        }
        uiSettings.setDockApps(current)
    }

    fun moveByKey(key: String, delta: Int): Boolean {
        val current = dockKeys.value.toMutableList()
        val index = current.indexOf(key)
        if (index < 0) return false
        val target = (index + delta).coerceIn(0, current.lastIndex)
        if (target == index) return false
        val item = current.removeAt(index)
        current.add(target, item)
        uiSettings.setDockApps(current)
        return true
    }

    fun moveLeft(index: Int) {
        val current = dockKeys.value.toMutableList()
        if (index <= 0 || index >= current.size) return
        val item = current.removeAt(index)
        current.add(index - 1, item)
        uiSettings.setDockApps(current)
    }

    fun moveRight(index: Int) {
        val current = dockKeys.value.toMutableList()
        if (index < 0 || index >= current.lastIndex) return
        val item = current.removeAt(index)
        current.add(index + 1, item)
        uiSettings.setDockApps(current)
    }

    fun removeKey(key: String, context: Context) {
        dockShortcuts.value.find { it.key == key }?.let {
            favoritesService.reset(it)
            viewModelScope.launch { it.delete(context.applicationContext) }
        }
        val current = dockKeys.value.filter { it != key }
        uiSettings.setDockApps(current)
    }

    fun setDockShowBackground(show: Boolean) {
        uiSettings.setDockShowBackground(show)
    }

    fun setHomeScreenGoogleBar(enabled: Boolean) {
        uiSettings.setHomeScreenGoogleBar(enabled)
    }

    fun setSwipeUpAction(appKey: String, action: DockIconSwipeAction) {
        uiSettings.setDockSwipeUpAction(appKey, action)
    }

    fun getIcon(app: SavableSearchable, size: Int): Flow<LauncherIcon?> {
        return iconService.getIcon(app, size)
    }
}

@Composable
fun ConfigureDockSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
) {
    DismissableBottomSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        val viewModel: ConfigureDockSheetVM = viewModel()
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current
        val dockKeys by viewModel.dockKeys.collectAsStateWithLifecycle()
        val showBackground by viewModel.dockShowBackground.collectAsStateWithLifecycle()
        val showGoogleBar by viewModel.homeScreenGoogleBar.collectAsStateWithLifecycle()
        val swipeActions by viewModel.dockSwipeUpActions.collectAsStateWithLifecycle()
        val allApps by viewModel.allApps.collectAsStateWithLifecycle()
        val loading by viewModel.loading.collectAsStateWithLifecycle()

        var query by remember { mutableStateOf("") }
        var searchFocused by remember { mutableStateOf(false) }
        var focusedKey by remember { mutableStateOf<String?>(null) }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragOffsetX by remember { mutableFloatStateOf(0f) }
        var gestureConfigApp by remember { mutableStateOf<Application?>(null) }

        val searching = searchFocused || query.isNotEmpty()

        LaunchedEffect(expanded) {
            if (expanded) {
                viewModel.loadApps()
            } else {
                query = ""
                searchFocused = false
            }
        }

        val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
        val dockShortcuts by viewModel.dockShortcuts.collectAsStateWithLifecycle()
        val dockToggles = remember { DockToggle.all(context) }
        val itemsByKey = remember(appsByKey, dockShortcuts) {
            appsByKey + dockShortcuts.associateBy { it.key } + dockToggles.associateBy { it.key }
        }
        val selectedApps = remember(dockKeys, itemsByKey) {
            dockKeys.mapNotNull { itemsByKey[it] }
        }
        val filteredApps = remember(allApps, query) {
            val q = query.trim()
            val items: List<SavableSearchable> = dockToggles + allApps
            if (q.isEmpty()) {
                items
            } else {
                items
                    .filter { app ->
                        val name = app.labelOverride ?: app.label
                        name.contains(q, ignoreCase = true) || app.label.contains(q, ignoreCase = true)
                    }
                    .sortedWith(
                        compareByDescending<SavableSearchable> {
                            (it.labelOverride ?: it.label).startsWith(q, ignoreCase = true)
                        }.thenBy { (it.labelOverride ?: it.label).lowercase() }
                    )
            }
        }
        val selectedSet = remember(dockKeys) { dockKeys.toSet() }
        val previewIconSizePx = 44.dp.toPixels().toInt()
        val listIconSizePx = 36.dp.toPixels().toInt()
        val tileStepPx = with(LocalDensity.current) { 64.dp.toPx() }

        LaunchedEffect(dockKeys) {
            if (focusedKey != null && focusedKey !in dockKeys) {
                focusedKey = null
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dock_configure_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (selectedApps.isNotEmpty()) {
                            stringResource(R.string.dock_configure_drag_hint)
                        } else {
                            stringResource(R.string.dock_selected_count, selectedApps.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }

            // Collapse preview and switches while searching so the search box and results sit
            // directly above the keyboard instead of getting pushed out of view.
            AnimatedVisibility(visible = !searching) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Live dock preview with direct horizontal drag-to-reorder
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                shape = RoundedCornerShape(24.dp),
                color = if (showBackground) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    Color.Transparent
                },
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
            ) {
                if (selectedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.dock_empty_selection),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val scrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState, enabled = draggingKey == null)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (app in selectedApps) {
                            key(app.key) {
                                val isFocused = focusedKey == app.key
                                val isBeingDragged = draggingKey == app.key
                                val hasCustomSwipe = swipeActions[app.key] != null &&
                                    swipeActions[app.key] != DockIconSwipeAction.ShortcutsPopup
                                val icon by remember(app.key, previewIconSizePx) {
                                    viewModel.getIcon(app, previewIconSizePx)
                                }.collectAsState(null)
                                val currentAppKey by rememberUpdatedState(app.key)

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = when {
                                        isBeingDragged -> MaterialTheme.colorScheme.primaryContainer
                                        isFocused -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                                        else -> Color.Transparent
                                    },
                                    border = when {
                                        isFocused || isBeingDragged -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                        hasCustomSwipe -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
                                        else -> null
                                    },
                                    modifier = Modifier
                                        .zIndex(if (isBeingDragged) 10f else 0f)
                                        .graphicsLayer {
                                            translationX = if (isBeingDragged) dragOffsetX else 0f
                                            scaleX = if (isBeingDragged) 1.1f else 1f
                                            scaleY = if (isBeingDragged) 1.1f else 1f
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            focusedKey = if (isFocused) null else app.key
                                        }
                                        .pointerInput(app.key) {
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    draggingKey = currentAppKey
                                                    focusedKey = currentAppKey
                                                    dragOffsetX = 0f
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragEnd = {
                                                    draggingKey = null
                                                    dragOffsetX = 0f
                                                },
                                                onDragCancel = {
                                                    draggingKey = null
                                                    dragOffsetX = 0f
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetX += dragAmount
                                                    val threshold = tileStepPx * 0.55f
                                                    if (abs(dragOffsetX) >= threshold) {
                                                        val dir = dragOffsetX.sign.toInt()
                                                        if (viewModel.moveByKey(currentAppKey, dir)) {
                                                            dragOffsetX -= dir * tileStepPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else {
                                                            dragOffsetX = dragOffsetX.coerceIn(-threshold, threshold)
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                ) {
                                    Box(modifier = Modifier.padding(6.dp)) {
                                        DockItemIcon(
                                            item = app,
                                            size = 44.dp,
                                            icon = icon,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Focused icon controls: move left/right, remove, and configure swipe-up gesture
            val focusedIndex = focusedKey?.let { key -> dockKeys.indexOf(key) }?.takeIf { it >= 0 }
            AnimatedVisibility(visible = focusedIndex != null) {
                if (focusedIndex != null) {
                    val key = dockKeys[focusedIndex]
                    val focusedApp = appsByKey[key]
                    val label = itemsByKey[key]?.let { it.labelOverride ?: it.label }.orEmpty()
                    val swipeActionDesc = remember(swipeActions[key], appsByKey) {
                        describeDockSwipeAction(context, swipeActions[key], appsByKey)
                    }
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FilledTonalIconButton(
                                    onClick = { viewModel.moveLeft(focusedIndex) },
                                    enabled = focusedIndex > 0,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        painterResource(R.drawable.chevron_backward_24px),
                                        contentDescription = stringResource(R.string.dock_move_left),
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { viewModel.moveRight(focusedIndex) },
                                    enabled = focusedIndex < dockKeys.lastIndex,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        painterResource(R.drawable.chevron_forward_24px),
                                        contentDescription = stringResource(R.string.dock_move_right),
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { viewModel.removeKey(key, context) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        painterResource(R.drawable.delete_24px),
                                        contentDescription = stringResource(R.string.menu_remove),
                                    )
                                }
                            }
                            if (focusedApp != null) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { gestureConfigApp = focusedApp }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.swipe_up_alt_24px),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.dock_swipe_up_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = swipeActionDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        painter = painterResource(R.drawable.chevron_forward_24px),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = stringResource(R.string.dock_pill_background),
                        summary = stringResource(R.string.dock_pill_background_summary),
                        iconPadding = false,
                        value = showBackground,
                        onValueChanged = { viewModel.setDockShowBackground(it) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SwitchPreference(
                        title = stringResource(R.string.preference_home_google_bar),
                        summary = stringResource(R.string.preference_home_google_bar_summary),
                        iconPadding = false,
                        value = showGoogleBar,
                        onValueChanged = { viewModel.setHomeScreenGoogleBar(it) },
                    )
                }
            }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { searchFocused = it.isFocused }
                    .padding(bottom = 8.dp),
                placeholder = { Text(stringResource(R.string.dock_search_apps_hint)) },
                singleLine = true,
                leadingIcon = {
                    Icon(painterResource(R.drawable.search_24px), contentDescription = null)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.close_24px), contentDescription = null)
                        }
                    }
                } else null,
                shape = RoundedCornerShape(16.dp),
            )

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp),
                ) {
                    items(filteredApps, key = { it.key }) { app ->
                        val isSelected = app.key in selectedSet
                        val icon by remember(app.key, listIconSizePx) {
                            viewModel.getIcon(app, listIconSizePx)
                        }.collectAsState(null)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.toggleApp(app.key) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DockItemIcon(
                                item = app,
                                size = 36.dp,
                                icon = icon,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { viewModel.toggleApp(app.key) },
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    }
                }
            }
        }

        DockSwipeGestureSheet(
            app = gestureConfigApp,
            currentAction = gestureConfigApp?.let { swipeActions[it.key] },
            allApps = allApps,
            onSelect = { action ->
                gestureConfigApp?.let { app ->
                    viewModel.setSwipeUpAction(app.key, action)
                }
            },
            onDismiss = { gestureConfigApp = null },
        )
    }
}
