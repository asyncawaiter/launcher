package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import android.content.Context
import android.content.pm.LauncherApps
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.roundToIntRect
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
import de.mm20.launcher2.ui.launcher.scaffold.components.PageDots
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.abs
import kotlin.math.floor

/**
 * Where the icons of one dock page sit. Rows are balanced (5+5 instead of 8+2) so no lonely orphan
 * sits on row 2, and centred in [width] x [height]. All sizes are in pixels.
 */
internal class DockPageLayout(
    private val count: Int,
    perRow: Int,
    private val slot: Float,
    private val gap: Float,
    private val width: Float,
    private val height: Float,
) {
    private val rows = rowsFor(count, perRow)
    private val columns = columnsFor(count, perRow)

    private fun rowSize(row: Int) = minOf(columns, count - row * columns)
    private fun left(row: Int) = (width - (rowSize(row) * (slot + gap) - gap)) / 2
    private val top get() = (height - (rows * (slot + gap) - gap)) / 2

    fun offsetOf(index: Int): Offset {
        val row = index / columns
        return Offset(left(row) + index % columns * (slot + gap), top + row * (slot + gap))
    }

    /** The slot nearest to [point], also when the point is outside the dock. */
    fun indexAt(point: Offset): Int {
        val row = floor((point.y - top + gap / 2) / (slot + gap)).toInt().coerceIn(0, rows - 1)
        val column = floor((point.x - left(row) + gap / 2) / (slot + gap)).toInt()
            .coerceIn(0, rowSize(row) - 1)
        return row * columns + column
    }

    companion object {
        fun rowsFor(count: Int, perRow: Int) = (count + perRow - 1) / perRow
        fun columnsFor(count: Int, perRow: Int) = rowsFor(count, perRow).let { (count + it - 1) / it }
    }
}

/** Applies the new order of the [shown] keys to [all], leaving keys that are not shown in place. */
internal fun mergeDockOrder(all: List<String>, shown: List<String>): List<String> {
    val shownKeys = shown.toSet()
    val next = shown.filter { it in all }.iterator()
    return all.map { if (it in shownKeys) next.next() else it }
}

/** Keeps a swipe past the first or last dock page from opening the screen beside home. */
private object DockEdgeSwipes : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        available.copy(y = 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        available.copy(y = 0f)
}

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
        val dockRows = if (isUnfolded && foldableSettings.separateLayout) {
            foldableSettings.unfoldedHomeScreenDockRows
        } else {
            coverDockRows
        }

        val dockKeys by uiSettings.dockApps.collectAsState(emptyList())
        val showBackground by uiSettings.dockShowBackground.collectAsState(true)
        val swipeActions by uiSettings.dockSwipeUpActions.collectAsState(emptyMap())
        val allApps by remember { appRepository.findMany() }.collectAsState(emptyList())

        val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
        val dockShortcuts by remember(dockKeys) { appShortcutRepository.findByKeys(dockKeys) }
            .collectAsState(emptyList())
        val dockToggles = remember { DockToggle.all(context).associateBy { it.key } }
        val dockApps = remember(dockKeys, appsByKey, dockShortcuts) {
            val shortcutsByKey = dockShortcuts.associateBy { it.key }
            dockKeys.mapNotNull { appsByKey[it] ?: shortcutsByKey[it] ?: dockToggles[it] }
        }

        // Hold an icon to pick it up; moving drags it, lifting without moving opens its menu
        var heldKey by remember { mutableStateOf<String?>(null) }
        var dragKey by remember { mutableStateOf<String?>(null) }
        var dragOrder by remember { mutableStateOf<List<String>?>(null) }
        val dragCenter = remember { Animatable(Offset.Zero, Offset.VectorConverter) }

        var quickMenuApp by remember { mutableStateOf<SavableSearchable?>(null) }
        var fullDetailsPopup by remember { mutableStateOf<Pair<SavableSearchable, IntRect>?>(null) }
        var gestureConfigApp by remember { mutableStateOf<Application?>(null) }

        val currentDockKeys by rememberUpdatedState(dockKeys)

        // An app or shortcut that was just added may land on a page that is not showing
        var addedKey by remember { mutableStateOf<String?>(null) }
        var knownDockKeys by remember { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(dockKeys) {
            if (knownDockKeys.isNotEmpty()) {
                (dockKeys - knownDockKeys.toSet()).lastOrNull()?.let { addedKey = it }
            }
            knownDockKeys = dockKeys
        }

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
        val pillColor = if (showBackground || dragKey != null) {
            activePillBase.copy(alpha = surfaceAlpha)
        } else {
            Color.Transparent
        }
        val pillBorder = when {
            dragKey != null -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
            showBackground -> BorderStroke(
                1.dp,
                if (isDark) Color.White.copy(alpha = 0.09f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            else -> null
        }

        // Set by the layout below, which knows where the slots are
        var boxCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var fingerDown by remember { mutableStateOf(false) }
        var dragTo by remember { mutableStateOf<(Offset) -> Unit>({}) }
        var release by remember { mutableStateOf({}) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 12.dp)
                .onGloballyPositioned { boxCoordinates = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var heldAt: Offset? = null
                        fingerDown = true
                        try {
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (heldKey == null) continue
                                val from = heldAt ?: change.position.also { heldAt = it }
                                change.consume()
                                if (dragKey == null) {
                                    if ((change.position - from).getDistance() < viewConfiguration.touchSlop) continue
                                    dragKey = heldKey
                                }
                                dragTo(change.position)
                            }
                        } finally {
                            fingerDown = false
                            if (heldKey != null) release()
                        }
                    }
                },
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
            val rowSpacing = 4.dp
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
            val perPage = perRow * dockRows
            val shownApps = remember(dockApps, dragOrder) {
                val appsInDock = dockApps.associateBy { it.key }
                dragOrder?.mapNotNull { appsInDock[it] } ?: dockApps
            }
            val pages = remember(shownApps, perPage) { shownApps.chunked(perPage) }
            val pagerState = rememberPagerState { pages.size }
            val hasPages = pages.size > 1

            val addedPage = pages.indexOfFirst { page -> page.any { it.key == addedKey } }
            LaunchedEffect(addedKey, addedPage) {
                if (addedPage >= 0) {
                    pagerState.animateScrollToPage(addedPage)
                    addedKey = null
                }
            }

            // The first page is the tallest and widest one: keeps the dock from jumping between pages
            val firstRows = DockPageLayout.rowsFor(pages[0].size, perRow)
            val pagerHeight = slotSize * firstRows + rowSpacing * (firstRows - 1)
            val pagerWidth = if (isUnfolded) {
                val columns = pages.maxOf { DockPageLayout.columnsFor(it.size, perRow) }
                slotSize * columns + iconSpacing * (columns - 1)
            } else {
                usableWidth
            }
            val layouts = with(LocalDensity.current) {
                pages.map {
                    DockPageLayout(
                        it.size, perRow, slotSize.toPx(), iconSpacing.toPx(), pagerWidth.toPx(), pagerHeight.toPx(),
                    )
                }
            }
            val slotCenter = with(LocalDensity.current) { Offset(slotSize.toPx() / 2, slotSize.toPx() / 2) }
            val edgePx = with(LocalDensity.current) { 8.dp.toPx() }
            var pagerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
            var edge by remember { mutableIntStateOf(0) }

            fun pagerOrigin(): Offset {
                val box = boxCoordinates?.takeIf { it.isAttached } ?: return Offset.Zero
                val pager = pagerCoordinates?.takeIf { it.isAttached } ?: return Offset.Zero
                return box.localPositionOf(pager, Offset.Zero)
            }

            /** Moves the dragged icon to the slot under the finger; the others make room. */
            fun makeRoom(finger: Offset) {
                if (pagerState.isScrollInProgress) return
                val page = pagerState.currentPage
                val keys = shownApps.map { it.key }
                val from = keys.indexOf(dragKey)
                val to = page * perPage + (layouts.getOrNull(page) ?: return).indexAt(finger - pagerOrigin())
                if (from < 0 || from == to) return
                dragOrder = keys.toMutableList().apply { add(to, removeAt(from)) }
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            // Not ::makeRoom, which equals its older versions and would never update
            val latestMakeRoom by rememberUpdatedState { finger: Offset -> makeRoom(finger) }
            val latestSlotOf by rememberUpdatedState { key: String? ->
                val index = shownApps.indexOfFirst { it.key == key }
                layouts.getOrNull(index / perPage)?.takeIf { index >= 0 }
                    ?.let { it.offsetOf(index % perPage) + slotCenter + pagerOrigin() }
            }

            SideEffect {
                dragTo = { finger ->
                    scope.launch { dragCenter.snapTo(finger) }
                    val x = finger.x - pagerOrigin().x
                    edge = when {
                        x < edgePx -> -1
                        x > (pagerCoordinates?.size?.width ?: 0) - edgePx -> 1
                        else -> 0
                    }
                    makeRoom(finger)
                }
                release = {
                    val key = heldKey
                    heldKey = null
                    edge = 0
                    if (dragKey == null) {
                        quickMenuApp = dockApps.find { it.key == key }
                    } else {
                        scope.launch {
                            // Let go while the page turns: it belongs on the page that comes in
                            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                            latestMakeRoom(dragCenter.value)
                            val order = dragOrder?.let { mergeDockOrder(currentDockKeys, it) }
                            if (order != null) uiSettings.setDockApps(order)
                            withFrameNanos { }
                            latestSlotOf(key)?.let { dragCenter.animateTo(it, tween(140)) }
                            dragKey = null
                            // Showing the saved order before it is there would flash the old one
                            withTimeoutOrNull(1000) { snapshotFlow { currentDockKeys }.first { it == order } }
                            if (dragKey == null) dragOrder = null
                        }
                    }
                }
            }

            // Holding an icon at the side turns the page
            LaunchedEffect(edge) {
                while (edge != 0) {
                    delay(450)
                    val page = pagerState.currentPage + edge
                    if (page !in 0 until pagerState.pageCount) break
                    scope.launch { pagerState.animateScrollToPage(page) }.join()
                    latestMakeRoom(dragCenter.value)
                }
            }

            Surface(
                modifier = Modifier
                    .then(if (isUnfolded) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
                    .clip(pillShape)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            bottomSheetManager.showConfigureDockSheet()
                        },
                    ),
                shape = pillShape,
                color = pillColor,
                border = pillBorder,
                tonalElevation = if (!isDark && (showBackground || dragKey != null)) 2.dp else 0.dp,
                shadowElevation = if (!isDark && (showBackground || dragKey != null)) 2.dp else 0.dp,
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = pillHorizontalPadding,
                        vertical = 8.dp,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        // Off for a single page, so a swipe there still opens the screen beside home
                        userScrollEnabled = hasPages,
                        modifier = Modifier
                            .size(pagerWidth, pagerHeight)
                            .onGloballyPositioned { pagerCoordinates = it }
                            .then(if (hasPages) Modifier.nestedScroll(DockEdgeSwipes) else Modifier),
                    ) { pageIndex ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            pages.getOrNull(pageIndex)?.forEachIndexed { index, app ->
                                key(app.key) {
                                    val slot by animateIntOffsetAsState(
                                        targetValue = layouts[pageIndex].offsetOf(index).round(),
                                        animationSpec = tween(160),
                                        label = "DockIconSlot",
                                    )
                                    DockAppIcon(
                                        modifier = Modifier
                                            .absoluteOffset { slot }
                                            .alpha(if (dragKey == app.key) 0f else 1f),
                                        app = app,
                                        slotSize = slotSize,
                                        iconSize = iconSize.dp,
                                        swipeAction = swipeActions[app.key] ?: DockIconSwipeAction.ShortcutsPopup,
                                        isHeld = heldKey == app.key,
                                        iconService = iconService,
                                        badgeService = badgeService,
                                        onClick = { bounds -> launchApplication(app, bounds) },
                                        onLongClick = {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            // Screen readers long press without a finger that could lift
                                            if (fingerDown) heldKey = app.key else quickMenuApp = app
                                        },
                                        onSwipeUp = { bounds -> executeSwipeUpAction(app, bounds) },
                                        onMoveBy = { delta -> moveDockApp(app.key, delta) },
                                    )
                                }
                            }
                        }
                    }
                    if (hasPages) {
                        PageDots(
                            pageCount = pages.size,
                            currentPage = pagerState.currentPage,
                            onPageSelected = { scope.launch { pagerState.animateScrollToPage(it) } },
                        )
                    }
                }
            }

            // The icon under the finger, above the pill so that nothing cuts it off
            shownApps.find { it.key == dragKey }?.let { app ->
                val iconPx = iconSize.dp.toPixels().toInt()
                val icon by remember(app, iconPx) { iconService.getIcon(app, iconPx) }.collectAsState(null)
                DockItemIcon(
                    item = app,
                    modifier = Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset { (dragCenter.value - Offset(iconPx / 2f, iconPx / 2f)).round() }
                        .scale(1.14f),
                    size = iconSize.dp,
                    icon = icon,
                )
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
                    if (app is AppShortcut) {
                        favoritesService.reset(app)
                        scope.launch { app.delete(context.applicationContext) }
                    }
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
    isHeld: Boolean,
    iconService: IconService,
    badgeService: BadgeService,
    onClick: (IntRect) -> Unit,
    onLongClick: () -> Unit,
    onSwipeUp: (IntRect) -> Unit,
    onMoveBy: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconSizePx = iconSize.toPixels().toInt()
    val icon by remember(app, iconSizePx) {
        iconService.getIcon(app, iconSizePx)
    }.collectAsStateWithLifecycle(null)
    val badge by remember(app.key) {
        badgeService.getBadge(app)
    }.collectAsStateWithLifecycle(null)

    val moveLeft = stringResource(R.string.dock_move_left)
    val moveRight = stringResource(R.string.dock_move_right)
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
            isHeld -> 1.14f
            swipeLiftY.value < -4f -> 1.06f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "DockIconScale",
    )

    val gestureModifier = if (swipeAction != DockIconSwipeAction.None) {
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
        modifier = modifier
            .size(slotSize)
            .graphicsLayer {
                translationY = swipeLiftY.value
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                onClick = { onClick(bounds) },
                onLongClick = onLongClick,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            )
            .then(gestureModifier)
            .semantics {
                contentDescription = app.labelOverride ?: app.label
                customActions = listOf(
                    CustomAccessibilityAction(moveLeft) { onMoveBy(-1); true },
                    CustomAccessibilityAction(moveRight) { onMoveBy(1); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        DockItemIcon(
            item = app,
            modifier = Modifier
                .padding(4.dp)
                .onGloballyPositioned {
                    bounds = it.boundsInWindow().roundToIntRect()
                },
            size = iconSize,
            badge = { badge },
            icon = icon,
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
                        DockItemIcon(
                            item = app,
                            size = 36.dp,
                            icon = appIcon,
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
                        icon = R.drawable.edit_24px,
                        title = stringResource(R.string.dock_edit_apps),
                        onClick = onEditDockApps,
                    )
                    if (app !is DockToggle) {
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
