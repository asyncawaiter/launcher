package de.mm20.launcher2.ui.launcher.widgets.favorites

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.search.Tag
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.common.FavoritesTagSelector
import de.mm20.launcher2.ui.component.Banner
import de.mm20.launcher2.ui.launcher.search.common.grid.SearchResultGrid
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.widgets.AppsWidget

@Composable
fun AppsWidget(widget: AppsWidget) {
    val viewModel: AppsWidgetVM = viewModel(key = "favorites-widget-${widget.id}")
    val favorites by remember { viewModel.favorites }.collectAsState(emptyList())
    val pinnedTags by viewModel.pinnedTags.collectAsState(emptyList())
    val selectedTag by viewModel.selectedTag.collectAsState(null)

    val customTags = widget.config.customTags && widget.config.tagList.isNotEmpty()
    val favoritesEditButton = !customTags && widget.config.editButton

    val compactTags = widget.config.compactTags
    val tagsExpanded = widget.config.tagsMultiline

    val gridSettings = LocalGridSettings.current
    val requestedColumns = gridSettings.columnCount
    val iconSize = gridSettings.iconSize
    val isUnfolded = LocalIsUnfolded.current
    val foldableSettings = LocalFoldableSettings.current

    LaunchedEffect(widget) {
        viewModel.updateWidget(widget)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        val minSlotDp = (iconSize + 16).coerceAtLeast(52).dp
        val maxFitColumns = (maxWidth / minSlotDp).toInt().coerceAtLeast(1)
        val effectiveColumns = requestedColumns.coerceAtMost(maxFitColumns).coerceAtLeast(1)

        LaunchedEffect(effectiveColumns, isUnfolded, foldableSettings.separateLayout, foldableSettings.unfoldedFavoritesFrequentlyUsedRows) {
            viewModel.updateLayoutOverrides(
                columns = effectiveColumns,
                frequentlyUsedRows = if (isUnfolded && foldableSettings.separateLayout) {
                    foldableSettings.unfoldedFavoritesFrequentlyUsedRows
                } else {
                    null
                },
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (favorites.isNotEmpty()) {
                SearchResultGrid(
                    items = favorites,
                    columns = effectiveColumns,
                    transitionKey = selectedTag,
                )
            } else {
                Banner(
                    modifier = Modifier.padding(16.dp),
                    text = stringResource(
                        if (selectedTag == null) R.string.favorites_empty else R.string.favorites_empty_tag
                    ),
                    icon = if (selectedTag == null) R.drawable.star_24px else R.drawable.tag_24px,
                )
            }
            if (favoritesEditButton || (!customTags && pinnedTags.isNotEmpty()) || (customTags && widget.config.tagList.size > 1)) {
                FavoritesTagSelector(
                    tags = if (customTags) widget.config.tagList.map { Tag(it) } else pinnedTags,
                    selectedTag = selectedTag,
                    editButton = favoritesEditButton,
                    reverse = false,
                    onSelectTag = { viewModel.selectTag(it) },
                    scrollState = rememberScrollState(),
                    expanded = tagsExpanded,
                    compact = compactTags,
                    onExpand = { viewModel.setTagsExpanded(it) },
                    showFavorites = !customTags
                )
            }
        }
    }
}