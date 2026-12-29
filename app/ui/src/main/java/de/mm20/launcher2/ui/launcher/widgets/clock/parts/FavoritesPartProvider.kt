package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import android.content.Context
import android.content.pm.LauncherApps
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.badges.BadgeService
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.preferences.DockIconSwipeAction
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.common.grid.ItemPopup
import de.mm20.launcher2.ui.launcher.sheets.DockSwipeGestureSheet
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.launcher.sheets.describeDockSwipeAction
import de.mm20.launcher2.ui.launcher.transitions.EnterHomeTransitionParams
import de.mm20.launcher2.ui.launcher.transitions.HandleEnterHomeTransition
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.locals.LocalWindowSize
import de.mm20.launcher2.ui.overlays.Overlay
import de.mm20.launcher2.ui.theme.transparency.transparency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.abs
import kotlin.math.sign

class FavoritesPartProvider : PartProvider, KoinComponent {

    private val appRepository: AppRepository by inject()
    private val appShortcutRepository: AppShortcutRepository by inject()
    private val badgeService: BadgeService by inject()
    private val iconService: IconService by inject()
    private val favoritesService: FavoritesService by inject()
    private val uiSettings: UiSettings by inject()

    override fun getRanking(context: Context): Flow<Int> = flow {
        emit(Int.MAX_VALUE)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Component(compactLayout: Boolean) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val gridSettings = LocalGridSettings.current
        val iconSize = gridSettings.iconSize
        val isUnfolded = LocalIsUnfolded.current
        val foldableSettings = LocalFoldableSettings.current
        val bottomSheetManager = LocalBottomSheetManager.current
        val hapticFeedback = LocalHapticFeedback.current

        val coverDockRows by uiSettings.dockRows.collectAsState(1)
        val dockRows = (if (isUnfolded && foldableSettings.separateLayout) {
            foldableSettings.unfoldedHomeScreenDockRows
        } else {
            coverDockRows
        }).coerceIn(1, 6)

        val dockKeys by uiSettings.dockApps.collectAsState(emptyList())
        val showBackground by uiSettings.dockShowBackground.collectAsState(true)
        val swipeActions by uiSettings.dockSwipeUpActions.collectAsState(emptyMap())
        val allApps by remember { appRepository.findMany() }.collectAsState(emptyList())

        val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
        val dockShortcuts by remember(dockKeys) { appShortcutRepository.findByKeys(dockKeys) }
            .collectAsState(emptyList())
        val dockApps = remember(dockKeys, appsByKey, dockShortcuts) {
            val shortcutsByKey = dockShortcuts.associateBy { it.key }
            dockKeys.mapNotNull { appsByKey[it] ?: shortcutsByKey[it] }
        }

        // Interactive dock states
        var isRearranging by remember { mutableStateOf(false) }
        var selectedRearrangeKey by remember { mutableStateOf<String?>(null) }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragOffsetX by remember { mutableFloatStateOf(0f) }

        var quickMenuApp by remember { mutableStateOf<SavableSearchable?>(null) }
        var fullDetailsPopup by remember { mutableStateOf<Pair<SavableSearchable, IntRect>?>(null) }
        var gestureConfigApp by remember { mutableStateOf<Application?>(null) }

        LaunchedEffect(dockApps.isEmpty()) {
            if (dockApps.isEmpty()) {
                isRearranging = false
                selectedRearrangeKey = null
            }
        }

        BackHandler(enabled = isRearranging) {
            isRearranging = false
            selectedRearrangeKey = null
        }

        val currentDockKeys by rememberUpdatedState(dockKeys)

        fun moveDockApp(fromKey: String, delta: Int): Boolean {
            val list = currentDockKeys.toMutableList()
            val index = list.indexOf(fromKey)
            if (index < 0) return false
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (target == index) return false
            val item = list.removeAt(index)
            list.add(target, item)
            uiSettings.setDockApps(list)
            return true
        }

        fun launchApplication(app: SavableSearchable, bounds: IntRect?) {
            val view = (context as? AppCompatActivity)?.window?.decorView
            val options = if (bounds != null && view != null) {
                ActivityOptionsCompat.makeScaleUpAnimation(
                    view,
                    bounds.left,
                    bounds.top,
                    bounds.width,
                    bounds.height,
                )
            } else {
                ActivityOptionsCompat.makeBasic()
            }
            if (app.launch(context, options.toBundle())) {
                favoritesService.reportLaunch(app)
            }
        }

        fun executeSwipeUpAction(app: SavableSearchable, bounds: IntRect?) {
            if (app !is Application) {
                quickMenuApp = app
                return
            }
            val action = swipeActions[app.key] ?: DockIconSwipeAction.ShortcutsPopup
            when (action) {
                is DockIconSwipeAction.ShortcutsPopup -> {
                    quickMenuApp = app
                }

                is DockIconSwipeAction.LaunchShortcut -> {
                    scope.launch {
                        val shortcuts = appShortcutRepository.findMany(
                            componentName = app.componentName,
                            user = app.user,
                            manifest = true,
                            dynamic = true,
                            pinned = true,
                            cached = true,
                            limit = 20,
                        ).first()
                        val match = shortcuts.find { it.key == action.shortcutKey }
                        val view = (context as? AppCompatActivity)?.window?.decorView
                        val bundle = if (bounds != null && view != null) {
                            ActivityOptionsCompat.makeScaleUpAnimation(
                                view,
                                bounds.left,
                                bounds.top,
                                bounds.width,
                                bounds.height,
                            ).toBundle()
                        } else null

                        if (match != null && match.launch(context, bundle)) {
                            favoritesService.reportLaunch(match)
                        } else {
                            // Direct LauncherApps fallback
                            val launcherApps = context.getSystemService<LauncherApps>()
                            val started = try {
                                launcherApps?.startShortcut(
                                    action.packageName,
                                    action.shortcutId,
                                    null,
                                    bundle,
                                    app.user,
                                )
                                launcherApps != null
                            } catch (_: Exception) {
                                false
                            }
                            if (!started) {
                                quickMenuApp = app
                            }
                        }
                    }
                }

                is DockIconSwipeAction.LaunchApp -> {
                    val target = appsByKey[action.appKey]
                    if (target != null) {
                        launchApplication(target, bounds)
                    } else {
                        quickMenuApp = app
                    }
                }

                is DockIconSwipeAction.OpenAppInfo -> {
                    app.openAppDetails(context)
                }

                is DockIconSwipeAction.None -> Unit
            }
        }

        val isDark = LocalDarkTheme.current
        val pillShape = RoundedCornerShape(26.dp)
        val surfaceAlpha = if (isDark) 0.84f else (MaterialTheme.transparency.surface * 0.78f).coerceIn(0.54f, 0.86f)
        val darkPillBase = Color(0xFF0B0D12)
        val activePillBase = if (isDark) darkPillBase else MaterialTheme.colorScheme.surfaceContainerHigh
        val pillColor = if (showBackground || isRearranging) {
            activePillBase.copy(alpha = surfaceAlpha)
        } else {
            Color.Transparent
        }
        val pillBorder = when {
            isRearranging -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
            showBackground -> BorderStroke(
                1.dp,
                if (isDark) Color.White.copy(alpha = 0.09f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            else -> null
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Compact floating toolbar above the dock when in live Rearrange mode
            AnimatedVisibility(
                visible = isRearranging && dockApps.isNotEmpty(),
                enter = fadeIn(tween(90)),
                exit = fadeOut(tween(75)),
            ) {
                val selectedIndex = selectedRearrangeKey?.let { dockKeys.indexOf(it) }?.takeIf { it >= 0 }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = activePillBase.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (selectedIndex != null) {
                            val focusedKey = dockKeys[selectedIndex]
                            val focusedApp = appsByKey[focusedKey]
                            IconButton(
                                onClick = {
                                    if (moveDockApp(focusedKey, -1)) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                enabled = selectedIndex > 0,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.chevron_backward_24px),
                                    contentDescription = stringResource(R.string.dock_move_left),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (moveDockApp(focusedKey, 1)) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                enabled = selectedIndex < dockKeys.lastIndex,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.chevron_forward_24px),
                                    contentDescription = stringResource(R.string.dock_move_right),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (focusedApp != null) {
                                IconButton(
                                    onClick = { gestureConfigApp = focusedApp },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.swipe_up_alt_24px),
                                        contentDescription = stringResource(R.string.dock_swipe_up_title),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.drag_indicator_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.dock_rearrange_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = {
                                isRearranging = false
                                selectedRearrangeKey = null
                                bottomSheetManager.showConfigureDockSheet()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.dock_edit_apps),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                isRearranging = false
                                selectedRearrangeKey = null
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.action_done),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (dockApps.isEmpty()) {
                    Surface(
                        modifier = Modifier
                            .wrapContentWidth()
                            .clip(pillShape)
                            .combinedClickable(
                                onClick = { bottomSheetManager.showConfigureDockSheet() },
                                onLongClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    bottomSheetManager.showConfigureDockSheet()
                                },
                            ),
                        shape = pillShape,
                        color = activePillBase.copy(alpha = surfaceAlpha),
                        border = BorderStroke(
                            1.dp,
                            if (isDark) Color.White.copy(alpha = 0.09f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        tonalElevation = if (isDark) 0.dp else 2.dp,
                        shadowElevation = if (isDark) 0.dp else 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.add_20px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.dock_setup_action),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    return@BoxWithConstraints
                }

                val slotSize = (iconSize + 12).coerceIn(48, 88).dp
                val iconSpacing = 4.dp
                val pillHorizontalPadding = 12.dp
                val usableWidth = (maxWidth - pillHorizontalPadding * 2).coerceAtLeast(slotSize)
                val maxFitPerRow = ((usableWidth + iconSpacing) / (slotSize + iconSpacing))
                    .toInt()
                    .coerceAtLeast(1)
                // On unfolded screens use the full comfortable row width (up to 10 icons) instead
                // of clamping to the grid column count and stranding a 9th app on a 2nd row.
                val perRow = if (isUnfolded) {
                    maxFitPerRow.coerceAtMost(10)
                } else {
                    maxFitPerRow.coerceAtMost(gridSettings.columnCount.coerceAtLeast(1))
                }
                // A full dock grows for shortcuts: hiding one looks like adding it did not work
                val visibleApps = dockApps.take(
                    maxOf(perRow * dockRows, dockApps.indexOfLast { it is AppShortcut } + 1)
                )
                val rows = remember(visibleApps, perRow) {
                    if (visibleApps.size <= perRow) {
                        listOf(visibleApps)
                    } else {
                        // Balance multi-row docks (e.g. 5+5 instead of 8+2) so no lonely orphan sits on row 2.
                        val rowCount = (visibleApps.size + perRow - 1) / perRow
                        val balancedPerRow = (visibleApps.size + rowCount - 1) / rowCount
                        visibleApps.chunked(balancedPerRow)
                    }
                }
                val slotStepPx = with(LocalDensity.current) { (slotSize + iconSpacing).toPx() }

                Surface(
                    modifier = Modifier
                        .then(if (isUnfolded) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
                        .clip(pillShape)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                isRearranging = !isRearranging
                                if (!isRearranging) selectedRearrangeKey = null
                            },
                        ),
                    shape = pillShape,
                    color = pillColor,
                    border = pillBorder,
                    tonalElevation = if (!isDark && (showBackground || isRearranging)) 2.dp else 0.dp,
                    shadowElevation = if (!isDark && (showBackground || isRearranging)) 2.dp else 0.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = pillHorizontalPadding,
                            vertical = 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        for (rowApps in rows) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(iconSpacing),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (app in rowApps) {
                                    key(app.key) {
                                        val isBeingDragged = draggingKey == app.key
                                        val isSelectedInRearrange = isRearranging && selectedRearrangeKey == app.key
                                        val action = swipeActions[app.key] ?: DockIconSwipeAction.ShortcutsPopup

                                        DockAppIcon(
                                            app = app,
                                            slotSize = slotSize,
                                            iconSize = iconSize.dp,
                                            swipeAction = action,
                                            isRearranging = isRearranging,
                                            isSelected = isSelectedInRearrange,
                                            isDragging = isBeingDragged,
                                            dragOffsetX = if (isBeingDragged) dragOffsetX else 0f,
                                            iconService = iconService,
                                            badgeService = badgeService,
                                            onClick = { bounds ->
                                                if (isRearranging) {
                                                    selectedRearrangeKey = if (selectedRearrangeKey == app.key) null else app.key
                                                } else {
                                                    launchApplication(app, bounds)
                                                }
                                            },
                                            onLongClick = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (isRearranging) {
                                                    selectedRearrangeKey = app.key
                                                } else {
                                                    quickMenuApp = app
                                                }
                                            },
                                            onSwipeUp = { bounds ->
                                                executeSwipeUpAction(app, bounds)
                                            },
                                            onDragStart = {
                                                draggingKey = app.key
                                                selectedRearrangeKey = app.key
                                                dragOffsetX = 0f
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragDelta = { deltaX ->
                                                dragOffsetX += deltaX
                                                val threshold = slotStepPx * 0.58f
                                                if (abs(dragOffsetX) >= threshold) {
                                                    val dir = dragOffsetX.sign.toInt()
                                                    if (moveDockApp(app.key, dir)) {
                                                        dragOffsetX -= dir * slotStepPx
                                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    } else {
                                                        dragOffsetX = dragOffsetX.coerceIn(-threshold, threshold)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingKey = null
                                                dragOffsetX = 0f
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Popup on dock icon long-press or default swipe-up
        quickMenuApp?.let { app ->
            DockIconQuickPopup(
                app = app,
                currentSwipeAction = swipeActions[app.key],
                appsByKey = appsByKey,
                appShortcutRepository = appShortcutRepository,
                iconService = iconService,
                favoritesService = favoritesService,
                onDismiss = { quickMenuApp = null },
                onConfigureSwipeUp = {
                    quickMenuApp = null
                    gestureConfigApp = app as? Application
                },
                onRemoveShortcut = {
                    quickMenuApp = null
                    uiSettings.setDockApps(dockKeys - app.key)
                    favoritesService.reset(app)
                    scope.launch { (app as? AppShortcut)?.delete(context.applicationContext) }
                },
                onRearrangeDock = {
                    quickMenuApp = null
                    isRearranging = true
                    selectedRearrangeKey = app.key
                },
                onEditDockApps = {
                    quickMenuApp = null
                    bottomSheetManager.showConfigureDockSheet()
                },
                onOpenFullDetails = {
                    quickMenuApp = null
                    fullDetailsPopup = app to IntRect(0, 0, 1, 1)
                },
            )
        }

        // Standard Kvaesitso full AppItem popup when user picks "App details & options"
        fullDetailsPopup?.let { (app, origin) ->
            ItemPopup(
                origin = origin,
                searchable = app,
                onDismissRequest = { fullDetailsPopup = null },
            )
        }

        // Per-icon swipe-up gesture configuration sheet
        DockSwipeGestureSheet(
            app = gestureConfigApp,
            currentAction = gestureConfigApp?.let { swipeActions[it.key] },
            allApps = allApps,
            onSelect = { action ->
                gestureConfigApp?.let { app ->
                    uiSettings.setDockSwipeUpAction(app.key, action)
                }
            },
            onDismiss = { gestureConfigApp = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockAppIcon(
    app: SavableSearchable,
    slotSize: Dp,
    iconSize: Dp,
    swipeAction: DockIconSwipeAction,
    isRearranging: Boolean,
    isSelected: Boolean,
    isDragging: Boolean,
    dragOffsetX: Float,
    iconService: IconService,
    badgeService: BadgeService,
    onClick: (IntRect) -> Unit,
    onLongClick: () -> Unit,
    onSwipeUp: (IntRect) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val iconSizePx = iconSize.toPixels().toInt()
    val icon by remember(app, iconSizePx) {
        iconService.getIcon(app, iconSizePx)
    }.collectAsStateWithLifecycle(null)
    val badge by remember(app.key) {
        badgeService.getBadge(app)
    }.collectAsStateWithLifecycle(null)

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val triggerThresholdPx = with(density) { 32.dp.toPx() }
    val maxLiftPx = with(density) { 22.dp.toPx() }

    val swipeLiftY = remember(app.key) { Animatable(0f) }
    var bounds by remember { mutableStateOf(IntRect.Zero) }
    val windowSize = LocalWindowSize.current

    val latestOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    HandleEnterHomeTransition {
        val cn = (app as? Application)?.componentName
        if (
            cn != null &&
            it.componentName == cn &&
            bounds.right > 0f && bounds.left < windowSize.width &&
            bounds.bottom > 0f && bounds.top < windowSize.height
        ) {
            return@HandleEnterHomeTransition EnterHomeTransitionParams(bounds) { _, _ ->
                ShapedLauncherIcon(
                    size = iconSize,
                    icon = { icon },
                )
            }
        }
        return@HandleEnterHomeTransition null
    }

    val scale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.14f
            swipeLiftY.value < -4f -> 1.06f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "DockIconScale",
    )

    val gestureModifier = if (isRearranging) {
        Modifier.pointerInput(app.key, isRearranging) {
            detectDragGestures(
                onDragStart = { latestOnDragStart() },
                onDragEnd = { latestOnDragEnd() },
                onDragCancel = { latestOnDragEnd() },
                onDrag = { change, dragAmount ->
                    change.consume()
                    latestOnDragDelta(dragAmount.x)
                },
            )
        }
    } else if (swipeAction != DockIconSwipeAction.None) {
        Modifier.pointerInput(app.key, swipeAction, touchSlop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDx = 0f
                var totalDy = 0f
                var claimedSwipeUp = false
                var crossedThreshold = false

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (claimedSwipeUp) {
                            change.consume()
                            val shouldFire = crossedThreshold
                            scope.launch {
                                swipeLiftY.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                            if (shouldFire) {
                                latestOnSwipeUp(bounds)
                            }
                        }
                        break
                    }

                    val delta = change.positionChange()
                    totalDx += delta.x
                    totalDy += delta.y

                    if (!claimedSwipeUp) {
                        if (totalDy < -touchSlop && abs(totalDy) > abs(totalDx) * 1.15f) {
                            claimedSwipeUp = true
                        } else if (totalDy > touchSlop || abs(totalDx) > touchSlop) {
                            // Downward or horizontal swipe: yield cleanly to LauncherScaffold
                            break
                        }
                    }

                    if (claimedSwipeUp) {
                        change.consume()
                        val lift = (-totalDy * 0.45f).coerceIn(0f, maxLiftPx)
                        scope.launch { swipeLiftY.snapTo(-lift) }
                        val nowCrossed = -totalDy >= triggerThresholdPx
                        if (nowCrossed && !crossedThreshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        crossedThreshold = nowCrossed
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 10f else 0f)
            .size(slotSize)
            .graphicsLayer {
                translationX = dragOffsetX
                translationY = swipeLiftY.value
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isRearranging) {
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected || isDragging) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            }
                        )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = { onClick(bounds) },
                onLongClick = onLongClick,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            )
            .then(gestureModifier)
            .semantics {
                contentDescription = app.labelOverride ?: app.label
            },
        contentAlignment = Alignment.Center,
    ) {
        ShapedLauncherIcon(
            modifier = Modifier
                .padding(4.dp)
                .onGloballyPositioned {
                    bounds = it.boundsInWindow().roundToIntRect()
                },
            size = iconSize,
            badge = { badge },
            icon = { icon },
        )
    }
}

@Composable
private fun DockIconQuickPopup(
    app: SavableSearchable,
    currentSwipeAction: DockIconSwipeAction?,
    appsByKey: Map<String, Application>,
    appShortcutRepository: AppShortcutRepository,
    iconService: IconService,
    favoritesService: FavoritesService,
    onDismiss: () -> Unit,
    onConfigureSwipeUp: () -> Unit,
    onRemoveShortcut: () -> Unit,
    onRearrangeDock: () -> Unit,
    onEditDockApps: () -> Unit,
    onOpenFullDetails: () -> Unit,
) {
    val context = LocalContext.current
    val shortcuts by remember(app.key) {
        if (app !is Application) return@remember flowOf(emptyList<AppShortcut>())
        appShortcutRepository.findMany(
            componentName = app.componentName,
            user = app.user,
            manifest = true,
            dynamic = true,
            pinned = true,
            limit = 6,
        )
    }.collectAsState(emptyList())

    val appIconSizePx = 36.dp.toPixels().toInt()
    val shortcutIconSizePx = 28.dp.toPixels().toInt()
    val appIcon by remember(app, appIconSizePx) {
        iconService.getIcon(app, appIconSizePx)
    }.collectAsState(null)

    val swipeSummary = remember(currentSwipeAction, appsByKey) {
        describeDockSwipeAction(context, currentSwipeAction, appsByKey)
    }

    BackHandler(onBack = onDismiss)

    Overlay {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.34f))
                .systemBarsPadding()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                }
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            LauncherCard(
                elevation = 8.dp,
                backgroundOpacity = MaterialTheme.transparency.elevatedSurface,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures { /* consume taps inside card */ }
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    // Header: App icon + title + direct App Info icon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShapedLauncherIcon(
                            size = 36.dp,
                            icon = { appIcon },
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = app.labelOverride ?: app.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (app is Application) {
                            IconButton(onClick = {
                                onDismiss()
                                app.openAppDetails(context)
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.info_24px),
                                    contentDescription = stringResource(R.string.menu_app_info),
                                )
                            }
                        }
                    }

                    // App-specific shortcuts (if the app publishes any)
                    if (shortcuts.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                        for (shortcut in shortcuts) {
                            val shortcutIcon by remember(shortcut.key, shortcutIconSizePx) {
                                iconService.getIcon(shortcut, shortcutIconSizePx)
                            }.collectAsState(null)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        if (shortcut.launch(context, null)) {
                                            favoritesService.reportLaunch(shortcut)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ShapedLauncherIcon(
                                    size = 28.dp,
                                    shape = CircleShape,
                                    icon = { shortcutIcon },
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = shortcut.labelOverride ?: shortcut.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Dock actions
                    if (app is Application) {
                        DockQuickMenuRow(
                            icon = R.drawable.swipe_up_alt_24px,
                            title = stringResource(R.string.dock_swipe_up_title),
                            subtitle = swipeSummary,
                            onClick = onConfigureSwipeUp,
                        )
                    } else {
                        DockQuickMenuRow(
                            icon = R.drawable.delete_24px,
                            title = stringResource(R.string.dock_remove_shortcut),
                            onClick = onRemoveShortcut,
                        )
                    }
                    DockQuickMenuRow(
                        icon = R.drawable.drag_indicator_24px,
                        title = stringResource(R.string.dock_rearrange_title),
                        onClick = onRearrangeDock,
                    )
                    DockQuickMenuRow(
                        icon = R.drawable.edit_24px,
                        title = stringResource(R.string.dock_edit_apps),
                        onClick = onEditDockApps,
                    )
                    DockQuickMenuRow(
                        icon = R.drawable.tune_24px,
                        title = stringResource(R.string.dock_quick_menu_details),
                        onClick = onOpenFullDetails,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockQuickMenuRow(
    icon: Int,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.chevron_forward_24px),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
