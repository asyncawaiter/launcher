package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.launcher.drawer.AppDrawer
import de.mm20.launcher2.ui.launcher.drawer.AppDrawerVM
import de.mm20.launcher2.ui.launcher.drawer.DrawerFilter
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import kotlinx.coroutines.launch

/**
 * The app drawer: every app on a page of its own, beside the home screen.
 *
 * It only ever scrolls up and down, and claims nothing sideways outside its row of filters, so
 * the scaffold's own drag takes it back home from anywhere on the grid.
 */
internal class AppDrawerComponent : ScaffoldComponent() {

    // Kept here, not in the composition, so the page can be put back at its top once it is closed.
    private val gridState = LazyGridState()

    override val isAtTop: State<Boolean?> = derivedStateOf { !gridState.canScrollBackward }

    override val isAtBottom: State<Boolean?> = derivedStateOf { !gridState.canScrollForward }

    // The drawer has a header of its own, with its own way into Search.
    override val showSearchBar: Boolean = false

    override val ownsHeader: Boolean = true

    override val hasIme: Boolean = false

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState,
    ) {
        val viewModel: AppDrawerVM = viewModel()
        val scope = rememberCoroutineScope()

        // Every visit starts the same way: all apps, from the top.
        LaunchedEffect(isActive) {
            if (!isActive) {
                viewModel.select(DrawerFilter.All)
                gridState.requestScrollToItem(0)
            }
        }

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

        // The same obsidian as Search over the launcher's own page background. It is part of the
        // page, so it slides in with it.
        Box(
            modifier = modifier.background(deckColors().scrim),
            contentAlignment = Alignment.TopCenter,
        ) {
            AppDrawer(
                viewModel = viewModel,
                gridState = gridState,
                insets = insets,
                contentMaxWidth = contentMaxWidth,
                userScrollEnabled = !state.isDragged,
                onOpenSearch = {
                    // The same thing a tap on the home search bar does: Search, ready to type.
                    scope.launch { state.onSearchBarTap() }
                    state.isSearchBarFocused = true
                },
            )
        }
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        gridState.requestScrollToItem(0)
    }
}
