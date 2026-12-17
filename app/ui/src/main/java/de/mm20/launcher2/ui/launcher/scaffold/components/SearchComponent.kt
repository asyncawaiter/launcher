package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.search.SearchColumn
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

internal class SearchComponent(
    private val reverse: Boolean = false,
    private val openKeyboard: Boolean = true,
) : ScaffoldComponent() {

    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)

    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    override val reverseScrolling: Boolean = reverse

    override val hasIme: Boolean = true

    override var isSticky: Boolean by mutableStateOf(false)

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState
    ) {
        val searchVM = viewModel<SearchVM>()
        val lazyListState = rememberLazyListState()

        SideEffect(isActive) {
            if (!isActive) {
                searchVM.reset()
                lazyListState.requestScrollToItem(0, 0)
            }
        }

        // Recent files, text-message codes and the call log change while Search is away.
        LaunchedEffect(isActive) {
            if (isActive) searchVM.refreshSources()
        }

        SideEffect(searchVM.searchQuery.value, searchVM.scope.value) {
            if (state.currentProgress > 0f && state.currentProgress < 1f) return@SideEffect
            lazyListState.requestScrollToItem(0, 0)
        }

        SideEffect(lazyListState.canScrollForward, lazyListState.canScrollBackward) {
            isAtBottom.value =
                !lazyListState.canScrollForward && !reverse || !lazyListState.canScrollBackward && reverse
            isAtTop.value =
                !lazyListState.canScrollForward && reverse || !lazyListState.canScrollBackward && !reverse
        }


        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val haptic = LocalHapticFeedback.current
        val dismissThresholdPx = with(density) { 56.dp.toPx() }
        val quickSwipeMinPx = with(density) { 20.dp.toPx() }
        val quickSwipeVelocityPx = with(density) { 220.dp.toPx() }

        var isDismissing by remember(state) { mutableStateOf(false) }
        LaunchedEffect(state.isSettledOnSecondaryPage) {
            if (state.isSettledOnSecondaryPage) {
                isDismissing = false
            }
        }

        fun dismissToHome() {
            if (isDismissing || !state.isSettledOnSecondaryPage) return
            isDismissing = true
            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            scope.launch {
                state.navigateBack(fast = true)
            }
        }

        val scrollConnection = remember(state, dismissThresholdPx, quickSwipeMinPx, quickSwipeVelocityPx) {
            object : NestedScrollConnection {
                private var pullDownPx = 0f
                private var scrolledDuringGesture = false
                private var lastDragTimeMs = 0L

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput) {
                        val now = System.currentTimeMillis()
                        if (now - lastDragTimeMs > 350L) {
                            pullDownPx = 0f
                            scrolledDuringGesture = false
                        }
                        lastDragTimeMs = now

                        if (consumed.y.absoluteValue > 0f) {
                            state.isSearchBarFocused = false
                            scrolledDuringGesture = true
                            pullDownPx = 0f
                        }

                        if (state.isSettledOnSecondaryPage) {
                            // Swipe down while already at top closes Search; scrolling up/past
                            // the bottom of results never closes Search.
                            if (!scrolledDuringGesture && isAtTop.value == true && available.y > 0f) {
                                pullDownPx += available.y
                                if (pullDownPx >= dismissThresholdPx) {
                                    pullDownPx = 0f
                                    dismissToHome()
                                }
                            } else if (available.y < 0f) {
                                pullDownPx = 0f
                            }
                            return Offset(0f, available.y)
                        }
                    }
                    return super.onPostScroll(consumed, available, source)
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity {
                    if (
                        state.isSettledOnSecondaryPage &&
                        !scrolledDuringGesture &&
                        isAtTop.value == true &&
                        pullDownPx >= quickSwipeMinPx &&
                        available.y >= quickSwipeVelocityPx
                    ) {
                        dismissToHome()
                    }
                    pullDownPx = 0f
                    scrolledDuringGesture = false
                    return if (state.isSettledOnSecondaryPage) {
                        Velocity(0f, available.y)
                    } else {
                        super.onPostFling(consumed, available)
                    }
                }
            }
        }

        var marginPullDownPx by remember(state) { mutableStateOf(0f) }

        val isUnfolded = LocalIsUnfolded.current
        val foldableSettings = LocalFoldableSettings.current
        val contentMaxWidth = if (isUnfolded && foldableSettings.separateLayout) {
            if (foldableSettings.unfoldedContentMaxWidth > 0) {
                foldableSettings.unfoldedContentMaxWidth.dp
            } else {
                Dp.Infinity
            }
        } else {
            916.dp
        }

        // The page behind the results: the deck's own obsidian over the launcher's background,
        // so the cards sit on one even tone instead of a wallpaper-tinted haze. It is part of
        // the page, and fades and moves with it.
        Box(
            modifier = modifier.background(deckColors().scrim).draggable(
                state = rememberDraggableState { delta ->
                    if (!state.isSettledOnSecondaryPage || isAtTop.value != true) return@rememberDraggableState
                    if (delta > 0f) {
                        marginPullDownPx += delta
                        if (marginPullDownPx >= dismissThresholdPx) {
                            marginPullDownPx = 0f
                            dismissToHome()
                        }
                    } else {
                        marginPullDownPx = 0f
                    }
                },
                orientation = Orientation.Vertical,
                enabled = state.isSettledOnSecondaryPage && isAtTop.value == true,
                onDragStarted = { marginPullDownPx = 0f },
                onDragStopped = { velocity ->
                    if (marginPullDownPx >= quickSwipeMinPx && velocity >= quickSwipeVelocityPx) {
                        dismissToHome()
                    }
                    marginPullDownPx = 0f
                },
            ),
            contentAlignment = Alignment.Center
        ) {

            SearchColumn(
                modifier = Modifier
                    .nestedScroll(scrollConnection)
                    .widthIn(max = contentMaxWidth)
                    .fillMaxHeight(),
                paddingValues = insets,
                state = lazyListState,
                reverse = reverse,
                userScrollEnabled = !state.isDragged,
                onHideKeyboard = {
                    state.isSearchBarFocused = false
                }
            )
        }
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
    }

    override fun onPreActivate(state: LauncherScaffoldState) {
        super.onPreActivate(state)
        if (openKeyboard) {
            state.isSearchBarFocused = true
        }
    }

    override fun onPreDismiss(state: LauncherScaffoldState) {
        super.onPreDismiss(state)
        state.isSearchBarFocused = false
    }
}