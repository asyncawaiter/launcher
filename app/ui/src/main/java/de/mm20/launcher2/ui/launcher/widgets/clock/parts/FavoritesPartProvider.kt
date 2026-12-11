package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.launcher.search.common.grid.SearchResultGrid
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class FavoritesPartProvider : PartProvider, KoinComponent {

    private val favoritesService: FavoritesService by inject()
    private val widgetRepository: WidgetRepository by inject()
    private val uiSettings: UiSettings by inject()

    override fun getRanking(context: Context): Flow<Int> = flow {
        emit(Int.MAX_VALUE)
    }

    @Composable
    override fun Component(compactLayout: Boolean) {
        val gridSettings = LocalGridSettings.current
        val requestedColumns = gridSettings.columnCount
        val iconSize = gridSettings.iconSize
        val isUnfolded = LocalIsUnfolded.current
        val foldableSettings = LocalFoldableSettings.current
        val coverDockRows by uiSettings.dockRows.collectAsState(1)
        val dockRows = if (isUnfolded && foldableSettings.separateLayout) {
            foldableSettings.unfoldedHomeScreenDockRows
        } else {
            coverDockRows
        }
        val excludeCalendar by remember { widgetRepository.exists(CalendarWidget.Type) }.collectAsState(
            true
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            val minSlotDp = (iconSize + 12).coerceAtLeast(48).dp
            val maxFitColumns = (maxWidth / minSlotDp).toInt().coerceAtLeast(1)
            val columns = requestedColumns.coerceAtMost(maxFitColumns).coerceAtLeast(1)

            val favorites by remember(columns, dockRows, excludeCalendar) {
                favoritesService.getFavorites(
                    excludeTypes = if (excludeCalendar) listOf("calendar", "tag") else listOf("tag"),
                    minPinnedLevel = PinnedLevel.FrequentlyUsed,
                    limit = (columns * dockRows).coerceAtLeast(1)
                )
            }.collectAsState(emptyList())

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                if (favorites.isNotEmpty() && columns > 0) {
                    SearchResultGrid(
                        items = favorites,
                        showLabels = false,
                        columns = columns.coerceAtMost(favorites.size).coerceAtLeast(1),
                        transitionKey = null,
                    )
                }
            }
        }
    }
}