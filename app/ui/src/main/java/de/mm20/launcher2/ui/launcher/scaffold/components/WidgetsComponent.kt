package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.FoldableSettings
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.base.LocalAppWidgetHost
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.widgets.WidgetColumn
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

internal class WidgetsComponent(
    private val target: WidgetScreenTarget,
    private val multiPage: Boolean = false,
) : ScaffoldComponent() {

    companion object {
        /**
         * Cache for widget component instances.
         * Components are created lazily only when needed.
         */
        private val componentCache = mutableMapOf<Pair<WidgetScreenTarget, Boolean>, WidgetsComponent>()

        /**
         * Get or create a WidgetsComponent for the given target and paging mode.
         * Multi-page horizontal swiping is enabled only when opened via Swipe Up.
         */
        fun forTarget(
            target: WidgetScreenTarget,
            multiPage: Boolean = false,
        ): WidgetsComponent {
            return componentCache.getOrPut(target to multiPage) {
                WidgetsComponent(target, multiPage)
            }
        }
    }

    private val pageScrollStates = mutableStateMapOf<Int, ScrollState>()
    private var activePageIndex by mutableIntStateOf(0)
    private var resetPageSignal by mutableIntStateOf(0)

    private fun scrollStateFor(page: Int): ScrollState {
        return pageScrollStates.getOrPut(page) { ScrollState(0) }
    }

    override val isAtTop: State<Boolean?> = derivedStateOf {
        val state = pageScrollStates[activePageIndex] ?: return@derivedStateOf true
        !state.canScrollBackward
    }

    override val isAtBottom: State<Boolean?> = derivedStateOf {
        val state = pageScrollStates[activePageIndex] ?: return@derivedStateOf true
        !state.canScrollForward
    }

    // In note widget
    override val hasIme: Boolean = true

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState
    ) {
        val uiSettings: UiSettings = koinInject()
        val foldableSettingsRepo: FoldableSettings = koinInject()
        val widgetRepository: WidgetRepository = koinInject()
        val widgetHost = LocalAppWidgetHost.current
        val snackbarHostState = LocalSnackbarHostState.current
        val context = LocalContext.current

        var editMode by rememberSaveable { mutableStateOf(false) }
        var pendingScrollToPage by remember { mutableStateOf<Int?>(null) }
        var confirmDeletePage by remember { mutableStateOf<Pair<Int, Int>?>(null) } // (pageIndex, widgetCount)

        val scope = rememberCoroutineScope()
        val topPadding by animateDpAsState(if (editMode) 64.dp else 0.dp)

        val scrollConnection = remember(state) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    val delta = consumed.y
                    if (!editMode) {
                        state.onComponentScroll(-delta)
                    }
                    return super.onPostScroll(consumed, available, source)
                }
            }
        }

        val isUnfolded = LocalIsUnfolded.current
        val foldableSettings = LocalFoldableSettings.current
        val useUnfoldedLayout = isUnfolded && foldableSettings.separateLayout
        val widgetColumns = if (useUnfoldedLayout) foldableSettings.unfoldedWidgetColumns else 1
        val columnSpacing = if (useUnfoldedLayout && foldableSettings.unfoldedHingeMargin && widgetColumns == 2) {
            16.dp
        } else {
            8.dp
        }
        val maxWidth = if (useUnfoldedLayout) {
            if (foldableSettings.unfoldedContentMaxWidth > 0) foldableSettings.unfoldedContentMaxWidth.dp else Dp.Infinity
        } else {
            900.dp
        }
        val separateWidgets = useUnfoldedLayout && foldableSettings.unfoldedSeparateWidgets

        val coverPageCount by uiSettings.widgetDrawerPageCount.collectAsState(initial = 2)
        val pageCount = if (multiPage) {
            (if (separateWidgets) foldableSettings.unfoldedWidgetDrawerPageCount else coverPageCount)
                .coerceIn(WidgetScreenTarget.MIN_PAGES, WidgetScreenTarget.MAX_PAGES)
        } else {
            1
        }

        val pagerState = rememberPagerState(
            initialPage = 0,
            pageCount = { pageCount },
        )

        LaunchedEffect(pagerState.currentPage) {
            activePageIndex = pagerState.currentPage
            val currentScroll = scrollStateFor(pagerState.currentPage)
            if (!currentScroll.canScrollBackward && !editMode) {
                state.resetSearchBarOffset()
            }
        }

        LaunchedEffect(pageCount, pendingScrollToPage) {
            val targetPage = pendingScrollToPage
            if (targetPage != null && targetPage in 0 until pageCount) {
                pendingScrollToPage = null
                pagerState.animateScrollToPage(targetPage)
            } else if (pagerState.currentPage >= pageCount) {
                pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
            }
        }

        LaunchedEffect(resetPageSignal) {
            if (resetPageSignal > 0 && !editMode && pagerState.currentPage != 0) {
                pagerState.scrollToPage(0)
            }
        }

        fun updatePageCount(newCount: Int) {
            val clamped = newCount.coerceIn(WidgetScreenTarget.MIN_PAGES, WidgetScreenTarget.MAX_PAGES)
            if (separateWidgets) {
                foldableSettingsRepo.setUnfoldedWidgetDrawerPageCount(clamped)
            } else {
                uiSettings.setWidgetDrawerPageCount(clamped)
            }
        }

        fun addPage() {
            if (pageCount >= WidgetScreenTarget.MAX_PAGES) return
            val nextCount = pageCount + 1
            pendingScrollToPage = nextCount - 1
            updatePageCount(nextCount)
        }

        fun performRemovePage(pageToDelete: Int) {
            if (pageCount <= WidgetScreenTarget.MIN_PAGES) return
            val parentIds = List(pageCount) { idx ->
                target.idForPostureAndPage(isUnfolded, separateWidgets, idx)
            }
            scope.launch {
                val deleted = widgetRepository.deletePageAndShift(parentIds, pageToDelete)
                for (w in deleted) {
                    if (w is AppWidget) {
                        widgetHost.deleteAppWidgetId(w.config.widgetId)
                    }
                }
                val newCount = (pageCount - 1).coerceAtLeast(WidgetScreenTarget.MIN_PAGES)
                val nextPage = pageToDelete.coerceAtMost(newCount - 1)
                pendingScrollToPage = nextPage
                updatePageCount(newCount)
            }
        }

        fun requestRemoveCurrentPage() {
            if (pageCount <= WidgetScreenTarget.MIN_PAGES) return
            val currentPage = pagerState.currentPage
            val currentParentId = target.idForPostureAndPage(isUnfolded, separateWidgets, currentPage)
            scope.launch {
                val widgetsOnPage = widgetRepository.get(parent = currentParentId).first()
                if (widgetsOnPage.isEmpty()) {
                    performRemovePage(currentPage)
                } else {
                    confirmDeletePage = currentPage to widgetsOnPage.size
                }
            }
        }

        val showPageIndicator = multiPage && (pageCount > 1 || editMode)

        Box(modifier = modifier.fillMaxSize()) {
            if (multiPage) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    key = { page ->
                        "${target.name}-${if (separateWidgets) "unfolded" else "cover"}-$page"
                    },
                ) { page ->
                    val pageScrollState = remember(page) { scrollStateFor(page) }
                    val activeParentId = target.idForPostureAndPage(isUnfolded, separateWidgets, page).toString()
                    val copySourceId = if (separateWidgets) {
                        target.idForPostureAndPage(false, false, page).toString()
                    } else {
                        null
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(scrollConnection)
                            .verticalScroll(pageScrollState)
                            .padding(horizontal = 8.dp)
                            .padding(top = topPadding)
                            .padding(insets)
                            .padding(bottom = if (showPageIndicator) 44.dp else 0.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        WidgetColumn(
                            modifier = Modifier
                                .widthIn(max = maxWidth)
                                .fillMaxHeight(),
                            editMode = editMode,
                            onEditModeChange = {
                                scope.launch { state.lock(hideSearchBar = true) }
                                editMode = it
                            },
                            parentId = activeParentId,
                            columns = widgetColumns,
                            columnSpacing = columnSpacing,
                            copyFromParentId = copySourceId,
                            pageCount = pageCount,
                            currentPageIndex = page,
                            onMoveWidgetToPage = { widget, destinationPage ->
                                val targetParent = target.idForPostureAndPage(
                                    isUnfolded,
                                    separateWidgets,
                                    destinationPage,
                                )
                                scope.launch {
                                    widgetRepository.moveWidget(widget, targetParent)
                                    snackbarHostState.showSnackbar(
                                        message = context.getString(
                                            R.string.widget_moved_to_page,
                                            destinationPage + 1,
                                        ),
                                        duration = SnackbarDuration.Short,
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                val pageScrollState = remember { scrollStateFor(0) }
                val activeParentId = target.idForPosture(isUnfolded, separateWidgets).toString()
                val copySourceId = if (separateWidgets) target.id.toString() else null

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollConnection)
                        .verticalScroll(pageScrollState)
                        .padding(horizontal = 8.dp)
                        .padding(top = topPadding)
                        .padding(insets),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    WidgetColumn(
                        modifier = Modifier
                            .widthIn(max = maxWidth)
                            .fillMaxHeight(),
                        editMode = editMode,
                        onEditModeChange = {
                            scope.launch { state.lock(hideSearchBar = true) }
                            editMode = it
                        },
                        parentId = activeParentId,
                        columns = widgetColumns,
                        columnSpacing = columnSpacing,
                        copyFromParentId = copySourceId,
                    )
                }
            }

            AnimatedVisibility(
                visible = showPageIndicator,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = insets.calculateBottomPadding() + 8.dp)
                    .zIndex(5f),
                enter = fadeIn(tween(90)),
                exit = fadeOut(tween(75)),
            ) {
                WidgetPageIndicator(
                    pageCount = pageCount,
                    currentPage = pagerState.currentPage,
                    onPageSelected = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                    showAddButton = editMode && pageCount < WidgetScreenTarget.MAX_PAGES,
                    onAddPage = { addPage() },
                )
            }

            if (editMode) {
                BackHandler {
                    editMode = false
                    scope.launch { state.unlock() }
                }
            }

            AnimatedVisibility(
                editMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f),
                enter = fadeIn(tween(90)) + expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween(75)),
            ) {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.menu_edit_widgets))
                            if (multiPage && pageCount > 1) {
                                Text(
                                    text = stringResource(
                                        R.string.widget_page_counter,
                                        pagerState.currentPage + 1,
                                        pageCount,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                editMode = false
                                scope.launch { state.unlock() }
                            }
                        ) {
                            Icon(
                                painterResource(R.drawable.arrow_back_24px),
                                stringResource(R.string.action_done)
                            )
                        }
                    },
                    actions = {
                        if (multiPage && pageCount < WidgetScreenTarget.MAX_PAGES) {
                            IconButton(onClick = { addPage() }) {
                                Icon(
                                    painterResource(R.drawable.add_24px),
                                    contentDescription = stringResource(R.string.widget_page_add),
                                )
                            }
                        }
                        if (multiPage && pageCount > WidgetScreenTarget.MIN_PAGES) {
                            IconButton(onClick = { requestRemoveCurrentPage() }) {
                                Icon(
                                    painterResource(R.drawable.delete_24px),
                                    contentDescription = stringResource(R.string.widget_page_remove),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            }
        }

        confirmDeletePage?.let { (pageToDelete, widgetCount) ->
            AlertDialog(
                onDismissRequest = { confirmDeletePage = null },
                title = {
                    Text(stringResource(R.string.widget_page_remove_confirm_title, pageToDelete + 1))
                },
                text = {
                    Text(stringResource(R.string.widget_page_remove_confirm_message, widgetCount))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDeletePage = null
                            performRemovePage(pageToDelete)
                        }
                    ) {
                        Text(stringResource(R.string.widget_page_remove))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeletePage = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        pageScrollStates.values.forEach { it.scrollTo(0) }
        resetPageSignal += 1
    }
}

@Composable
internal fun PageDots(
    pageCount: Int,
    currentPage: Int,
    onPageSelected: (Int) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (index in 0 until pageCount) {
            val isSelected = index == currentPage
            val dotWidth by animateDpAsState(
                targetValue = if (isSelected) 20.dp else 8.dp,
                label = "widgetPageDotWidth",
            )
            val dotColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                },
                label = "widgetPageDotColor",
            )
            val pageDescription = stringResource(R.string.widget_page_label, index + 1)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onPageSelected(index) },
                    )
                    .semantics { contentDescription = pageDescription }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@Composable
private fun WidgetPageIndicator(
    pageCount: Int,
    currentPage: Int,
    onPageSelected: (Int) -> Unit,
    showAddButton: Boolean,
    onAddPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PageDots(pageCount, currentPage, onPageSelected)
            if (showAddButton) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = onAddPage,
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add_20px),
                        contentDescription = stringResource(R.string.widget_page_add),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
