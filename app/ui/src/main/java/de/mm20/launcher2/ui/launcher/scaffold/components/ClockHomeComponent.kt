package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.component.SearchBar
import de.mm20.launcher2.ui.component.SearchBarLevel
import de.mm20.launcher2.ui.launcher.jot.JotShapes
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.SearchBarPosition
import de.mm20.launcher2.ui.launcher.searchbar.SearchBarMenu
import de.mm20.launcher2.ui.launcher.widgets.clock.ClockWidget
import kotlinx.coroutines.launch

internal object ClockHomeComponent : ScaffoldComponent() {

    override val drawBackground: Boolean = false

    override val hasIme: Boolean = true

    // ClockWidget / JotBoard is inset below the status bar and search bar, so scrolling inside it
    // never passes behind the top bar and must not trigger the status bar scrim or raised bar pill.
    override val elevatesChromeOnScroll: Boolean = false

    private val _isAtTop = mutableStateOf<Boolean?>(true)
    override var isAtTop: State<Boolean?> = _isAtTop
    override var isAtBottom: State<Boolean?> = mutableStateOf(true)

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState,
    ) {
        val scope = rememberCoroutineScope()
        val embedHomeSearchBar = state.searchBarStyle != SearchBarStyle.Hidden &&
            state.searchBarPosition == SearchBarPosition.Top

        ClockWidget(
            modifier = modifier
                .padding(insets)
                .pointerInput(Unit) {},
            fillScreenHeight = true,
            onScrollAtTopChanged = { _isAtTop.value = it },
            homeSearchBar = if (embedHomeSearchBar) {
                {
                    SearchBar(
                        style = state.searchBarStyle,
                        level = SearchBarLevel.Resting,
                        value = "",
                        onValueChange = {},
                        darkColors = state.darkSearchBar,
                        shape = JotShapes.Panel,
                        menu = {
                            SearchBarMenu(searchBarValue = "", onInputClear = {})
                        },
                        onFocus = {
                            scope.launch { state.onSearchBarTap() }
                            state.isSearchBarFocused = true
                        },
                    )
                }
            } else {
                null
            },
        )
    }
}