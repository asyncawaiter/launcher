package de.mm20.launcher2.ui.launcher.searchbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.searchactions.actions.SearchAction
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.SearchBar
import de.mm20.launcher2.ui.component.SearchBarLevel
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.CommandScope
import de.mm20.launcher2.ui.launcher.search.filters.toggleApps
import de.mm20.launcher2.ui.launcher.search.filters.toggleArticles
import de.mm20.launcher2.ui.launcher.search.filters.toggleContacts
import de.mm20.launcher2.ui.launcher.search.filters.toggleEvents
import de.mm20.launcher2.ui.launcher.search.filters.toggleFiles
import de.mm20.launcher2.ui.launcher.search.filters.togglePlaces
import de.mm20.launcher2.ui.launcher.search.filters.toggleShortcuts
import de.mm20.launcher2.ui.launcher.search.filters.toggleTools
import de.mm20.launcher2.ui.launcher.search.filters.toggleWebsites
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalIsUnfolded

@Composable
fun LauncherSearchBar(
    modifier: Modifier = Modifier,
    style: SearchBarStyle,
    level: () -> SearchBarLevel,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    actions: List<SearchAction>,
    highlightedAction: SearchAction? = null,
    isSearchOpen: Boolean = false,
    darkColors: Boolean = false,
    bottomSearchBar: Boolean = false,
    showStockFilterButton: Boolean = true,
    searchBarOffset: () -> Int = { 0 },
    onKeyboardActionGo: (KeyboardActionScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val isUnfolded = LocalIsUnfolded.current

    val searchVM: SearchVM = viewModel()
    val hiddenItemsButtonEnabled by searchVM.hiddenResultsButton.collectAsState(false)
    val hiddenItems = searchVM.hiddenResults
    val activeScope by searchVM.activeScope
    val currentFilters by searchVM.filters

    val sheetManager = LocalBottomSheetManager.current

    LaunchedEffect(focused) {
        if (focused) focusRequester.requestFocus()
        else focusManager.clearFocus()
    }

    val value by searchVM.searchQuery

    val activeFilterChips = remember(activeScope, currentFilters) {
        if (activeScope != CommandScope.All || currentFilters.allCategoriesEnabled) {
            emptyList()
        } else {
            buildList {
                if (currentFilters.apps) add(Triple("Apps", R.drawable.apps_20px) { currentFilters.toggleApps() })
                if (currentFilters.shortcuts) add(Triple("Shortcuts", R.drawable.mobile_arrow_up_right_20px) { currentFilters.toggleShortcuts() })
                if (currentFilters.contacts) add(Triple("People", R.drawable.person_20px) { currentFilters.toggleContacts() })
                if (currentFilters.events) add(Triple("Cal", R.drawable.today_20px) { currentFilters.toggleEvents() })
                if (currentFilters.files) add(Triple("Files", R.drawable.description_20px) { currentFilters.toggleFiles() })
                if (currentFilters.articles) add(Triple("Wiki", R.drawable.wikipedia) { currentFilters.toggleArticles() })
                if (currentFilters.websites) add(Triple("Web", R.drawable.public_20px) { currentFilters.toggleWebsites() })
                if (currentFilters.places) add(Triple("Places", R.drawable.location_on_20px) { currentFilters.togglePlaces() })
                if (currentFilters.tools) add(Triple("Tools", R.drawable.handyman_20px) { currentFilters.toggleTools() })
            }
        }
    }

    Box(modifier = modifier) {
        SearchBar(
            modifier = Modifier
                .align(if (bottomSearchBar) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .offset { IntOffset(0, searchBarOffset()) },
            style = style, level = level(), value = value, onValueChange = {
                searchVM.search(it)
            },
            reverse = bottomSearchBar,
            darkColors = darkColors,
            leadingBadge = {
                AnimatedVisibility(
                    visible = isSearchOpen && (activeScope != CommandScope.All || activeFilterChips.isNotEmpty()),
                    enter = fadeIn(tween(80)) + expandHorizontally(tween(100)),
                    exit = fadeOut(tween(65)) + shrinkHorizontally(tween(80)),
                ) {
                    val chipShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier.padding(end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (activeScope != CommandScope.All) {
                            Surface(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .clickable {
                                        searchVM.setScope(CommandScope.All, context)
                                    },
                                shape = chipShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(activeScope.iconRes),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isUnfolded) activeScope.unfoldedLabelRes else activeScope.labelRes
                                        ),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.close_20px),
                                        contentDescription = stringResource(R.string.action_clear),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else if (activeFilterChips.size <= (if (isUnfolded) 3 else 2)) {
                            activeFilterChips.forEach { (label, iconRes, toggleFn) ->
                                Surface(
                                    modifier = Modifier
                                        .clip(chipShape)
                                        .clickable {
                                            searchVM.applyCustomFilters(toggleFn())
                                        },
                                    shape = chipShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(iconRes),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Icon(
                                            painter = painterResource(R.drawable.close_20px),
                                            contentDescription = stringResource(R.string.action_clear),
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .clickable {
                                        searchVM.resetFilters()
                                    },
                                shape = chipShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.tune_24px),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "${activeFilterChips.size} filters",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.close_20px),
                                        contentDescription = stringResource(R.string.action_clear),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            menu = {
                AnimatedVisibility(
                    hiddenItemsButtonEnabled && isSearchOpen && hiddenItems.isNotEmpty(),
                    enter = scaleIn(tween(75)),
                    exit = scaleOut(tween(65))
                ) {
                    IconToggleButton(
                        checked = sheetManager.hiddenItemsSheetShown.value,
                        onCheckedChange = { if (it) sheetManager.showHiddenItemsSheet() },
                    ) {
                        Icon(
                            painter = painterResource(
                                if (sheetManager.hiddenItemsSheetShown.value) R.drawable.visibility_off_24px_filled
                                else R.drawable.visibility_off_24px
                            ),
                            contentDescription = null
                        )
                    }
                }
                AnimatedVisibility(
                    isSearchOpen && showStockFilterButton,
                    enter = scaleIn(tween(75)),
                    exit = scaleOut(tween(65))
                ) {
                    IconToggleButton(
                        checked = searchVM.showFilters.value,
                        onCheckedChange = {
                            searchVM.showFilters.value = it
                        },
                    ) {
                        Box {
                            Icon(
                                painter = painterResource(
                                    if (searchVM.showFilters.value) R.drawable.filter_alt_24px_filled
                                    else R.drawable.filter_alt_24px
                                ),
                                contentDescription = stringResource(
                                    if (searchVM.showFilters.value) R.string.menu_hide_filters else R.string.menu_show_filters
                                )
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                !searchVM.filters.value.allCategoriesEnabled,
                                enter = scaleIn(tween(75)),
                                exit = scaleOut(tween(65)),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(-3.dp, -3.dp)
                            ) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
                SearchBarMenu(searchBarValue = value, onInputClear = {
                    searchVM.reset()
                })
            },
            actions = {
                if (actions.isNotEmpty()) {
                    SearchBarActions(
                        actions = actions,
                        reverse = bottomSearchBar,
                        highlightedAction = highlightedAction
                    )
                }
            },
            focusRequester = focusRequester,
            onFocus = { onFocusChange(true) },
            onUnfocus = { onFocusChange(false) },
            onKeyboardActionGo = onKeyboardActionGo
        )
    }
}