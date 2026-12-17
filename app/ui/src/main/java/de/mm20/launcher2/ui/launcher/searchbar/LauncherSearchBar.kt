package de.mm20.launcher2.ui.launcher.searchbar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.component.SearchBar
import de.mm20.launcher2.ui.component.SearchBarLevel

/**
 * The search bar shown on the home screen and on pages other than Search. It is the way into
 * Search, not where searching happens: putting the cursor in it calls [onFocus], which opens
 * Search, and the field docked in the deck takes the focus from there. That is why this bar never
 * holds a query, filter chips or results of its own.
 */
@Composable
fun LauncherSearchBar(
    modifier: Modifier = Modifier,
    style: SearchBarStyle,
    level: () -> SearchBarLevel,
    onFocus: () -> Unit,
    darkColors: Boolean = false,
    bottomSearchBar: Boolean = false,
    searchBarOffset: () -> Int = { 0 },
) {
    val focusRequester = remember { FocusRequester() }

    Box(modifier = modifier) {
        SearchBar(
            modifier = Modifier
                .align(if (bottomSearchBar) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .offset { IntOffset(0, searchBarOffset()) },
            style = style,
            level = level(),
            value = "",
            onValueChange = {},
            reverse = bottomSearchBar,
            darkColors = darkColors,
            menu = {
                SearchBarMenu(searchBarValue = "", onInputClear = {})
            },
            focusRequester = focusRequester,
            onFocus = onFocus,
        )
    }
}
