package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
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
import de.mm20.launcher2.ui.launcher.search.isSearchSplit
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * The page of Search.
 *
 * On one column, the results are laid out from the bottom up while something is typed: the best
 * result rests right above the command deck and the others stack upward from it. With nothing
 * typed, and on the unfolded screen beside the inspector, they run from the top down as ever.
 *
 * What a swipe does follows from where the results are, in either layout:
 *
 * - While there are results further up, a swipe down brings them into view, and that is all it
 *   does. Once the list has moved in a gesture, that gesture never closes Search, however far it
 *   goes and however hard it is flung.
 * - When there is nothing further up, because the results fit or because the list is at its top,
 *   a swipe down has nothing to scroll, and closes Search.
 * - A swipe up never closes Search.
 * - A swipe down on the command deck always closes Search, wherever the list is.
 * - Opening Search, typing and clearing the query all put the list back at its resting edge:
 *   the best result above the deck while typing, the top of the page otherwise.
 *
 * @param reverse lays the results out from the bottom up whatever is typed. It was for a search
 * bar at the bottom of the screen, and is kept for that.
 */
internal class SearchComponent(
    private val reverse: Boolean = false,
    private val openKeyboard: Boolean = true,
) : ScaffoldComponent() {

    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)

    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    /** Whether the results are laid out from the bottom up right now. */
    private var reversed: Boolean by mutableStateOf(reverse)

    override val reverseScrolling: Boolean
        get() = reversed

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

        // Item 0 is the resting edge either way: the top of the page, or the row above the deck.
        // The layout flips when the first character is typed and when the last one is cleared,
        // which changes the query too, and when the screen is folded or unfolded mid-query.
        SideEffect(searchVM.searchQuery.value, searchVM.scope.value, reversed) {
            if (state.currentProgress > 0f && state.currentProgress < 1f) return@SideEffect
            lazyListState.requestScrollToItem(0, 0)
        }

        // "Forward" is towards the end of the list, which is down the screen in a list that runs
        // down and up the screen in one that runs up. The top is where a swipe down has nothing
        // left to bring into view: that, and only that, is where it may close Search.
        SideEffect(lazyListState.canScrollForward, lazyListState.canScrollBackward, reversed) {
            isAtBottom.value = if (reversed) !lazyListState.canScrollBackward else !lazyListState.canScrollForward
            isAtTop.value = if (reversed) !lazyListState.canScrollForward else !lazyListState.canScrollBackward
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
                            // the bottom of results or sideways in horizontal strips (recent files,
                            // quick access, hero chips) never leaks to the outer scaffold.
                            if (!scrolledDuringGesture && isAtTop.value == true && available.y > 0f) {
                                pullDownPx += available.y
                                if (pullDownPx >= dismissThresholdPx) {
                                    pullDownPx = 0f
                                    dismissToHome()
                                }
                            } else if (available.y < 0f) {
                                pullDownPx = 0f
                            }
                            return available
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
                        available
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
        BoxWithConstraints(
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
            // Zero-query All anchors its collapsed shelf right above the command deck on both
            // screens; one column also grows upward while typing. Specific lenses and split results
            // read from the top.
            val split = isSearchSplit(isUnfolded, minOf(maxWidth, contentMaxWidth))
            val isZeroQueryAll = searchVM.searchQuery.value.isBlank() && searchVM.scope.value.lens == SearchLens.All
            val bottomUp = reverse || isZeroQueryAll || (!split && searchVM.searchQuery.value.isNotBlank())
            SideEffect { reversed = bottomUp }

            SearchColumn(
                modifier = Modifier
                    .nestedScroll(scrollConnection)
                    .widthIn(max = contentMaxWidth)
                    .fillMaxHeight(),
                paddingValues = insets,
                state = lazyListState,
                reverse = bottomUp,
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