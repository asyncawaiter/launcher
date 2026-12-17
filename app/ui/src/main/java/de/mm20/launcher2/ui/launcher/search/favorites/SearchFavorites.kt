package de.mm20.launcher2.ui.launcher.search.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Tag
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.common.FavoritesTagSelector
import de.mm20.launcher2.ui.component.Banner
import de.mm20.launcher2.ui.launcher.search.common.grid.SearchResultGrid
import de.mm20.launcher2.ui.layout.BottomReversed
import de.mm20.launcher2.ui.theme.transparency.transparency

fun LazyListScope.SearchFavorites(
    favorites: List<SavableSearchable>,
    pinnedTags: List<Tag>,
    selectedTag: String?,
    compactTags: Boolean,
    tagsExpanded: Boolean,
    onExpandTags: (Boolean) -> Unit,
    onSelectTag: (String?) -> Unit,
    editButton: Boolean,
    reverse: Boolean,
    showFavoritesTab: Boolean = false,
) {
    if (!showFavoritesTab && pinnedTags.isEmpty() && !editButton) {
        item(key = "favorites") {}
        return
    }
    item(
        key = "favorites",
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .padding(
                        top = if (reverse) 8.dp else 0.dp,
                        bottom = if (reverse) 0.dp else 8.dp,
                    )
                    .background(
                        MaterialTheme.colorScheme.surface.copy(
                            MaterialTheme.transparency.surface
                        ),
                        MaterialTheme.shapes.medium
                    )
                    .padding(vertical = 4.dp),
                verticalArrangement = if (reverse) Arrangement.BottomReversed else Arrangement.Top
            ) {
                val tags: @Composable () -> Unit = {
                    if (pinnedTags.isNotEmpty() || editButton) {
                        // Chips and the edit button at 40dp, so the row is a heading, not a band.
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                            FavoritesTagSelector(
                                tags = pinnedTags,
                                selectedTag = selectedTag,
                                editButton = editButton,
                                reverse = false,
                                onSelectTag = onSelectTag,
                                scrollState = rememberScrollState(),
                                expanded = tagsExpanded,
                                compact = compactTags,
                                onExpand = onExpandTags,
                                showFavorites = showFavoritesTab,
                                dense = true,
                            )
                        }
                    }
                }
                // The tags pick what the grid shows, so they are its heading: above it when the
                // list runs top-down. (Bottom-up, the arrangement already puts the last child on
                // top.) They used to trail the grid, stranded under a half-empty last row.
                if (!reverse) tags()
                if (favorites.isNotEmpty()) {
                    SearchResultGrid(favorites, transitionKey = selectedTag, reverse = reverse)
                } else {
                    Banner(
                        modifier = Modifier.padding(16.dp),
                        text = stringResource(
                            when {
                                !showFavoritesTab && selectedTag == null -> R.string.favorites_empty_no_tags
                                selectedTag == null -> R.string.favorites_empty
                                else -> R.string.favorites_empty_tag
                            }
                        ),
                        icon = if (selectedTag == null && showFavoritesTab) R.drawable.star_24px else R.drawable.tag_24px,
                    )
                }
                if (reverse) tags()
            }
        }
    }
}