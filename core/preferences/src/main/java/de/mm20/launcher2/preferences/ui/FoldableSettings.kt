package de.mm20.launcher2.preferences.ui

import de.mm20.launcher2.preferences.LauncherDataStore
import de.mm20.launcher2.preferences.WidgetScreenTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class FoldableSettingsData(
    val separateLayout: Boolean = true,
    val unfoldedGridColumnCount: Int = 9,
    val unfoldedGridIconSize: Int = 48,
    val unfoldedGridLabels: Boolean = true,
    val unfoldedHomeScreenDock: Boolean = true,
    val unfoldedHomeScreenDockRows: Int = 2,
    val unfoldedHomeScreenWidgets: Boolean = false,
    val unfoldedSplitHomeLayout: Boolean = true,
    val unfoldedWidgetColumns: Int = 2,
    val unfoldedSeparateWidgets: Boolean = true,
    val unfoldedWidgetDrawerPageCount: Int = 2,
    val unfoldedAllowRotation: Boolean = true,
    val unfoldedHingeMargin: Boolean = true,
    val unfoldedContentMaxWidth: Int = 0,
    val unfoldedFavoritesFrequentlyUsedRows: Int = 2,
)

class FoldableSettings internal constructor(
    private val dataStore: LauncherDataStore,
) : Flow<FoldableSettingsData> by (
    dataStore.data.map {
        FoldableSettingsData(
            separateLayout = it.foldableSeparateLayout,
            unfoldedGridColumnCount = it.unfoldedGridColumnCount,
            unfoldedGridIconSize = it.unfoldedGridIconSize,
            unfoldedGridLabels = it.unfoldedGridLabels,
            unfoldedHomeScreenDock = it.unfoldedHomeScreenDock,
            unfoldedHomeScreenDockRows = it.unfoldedHomeScreenDockRows.coerceIn(1, 2),
            unfoldedHomeScreenWidgets = it.unfoldedHomeScreenWidgets,
            unfoldedSplitHomeLayout = it.unfoldedSplitHomeLayout,
            unfoldedWidgetColumns = it.unfoldedWidgetColumns,
            unfoldedSeparateWidgets = it.unfoldedSeparateWidgets,
            unfoldedWidgetDrawerPageCount = it.unfoldedWidgetDrawerPageCount.coerceIn(
                WidgetScreenTarget.MIN_PAGES,
                WidgetScreenTarget.MAX_PAGES,
            ),
            unfoldedAllowRotation = it.unfoldedAllowRotation,
            unfoldedHingeMargin = it.unfoldedHingeMargin,
            unfoldedContentMaxWidth = it.unfoldedContentMaxWidth,
            unfoldedFavoritesFrequentlyUsedRows = it.unfoldedFavoritesFrequentlyUsedRows,
        )
    }.distinctUntilChanged()
) {
    fun setSeparateLayout(enabled: Boolean) {
        dataStore.update { it.copy(foldableSeparateLayout = enabled) }
    }

    fun setUnfoldedGridColumnCount(count: Int) {
        dataStore.update { it.copy(unfoldedGridColumnCount = count.coerceIn(4, 16)) }
    }

    fun setUnfoldedGridIconSize(size: Int) {
        dataStore.update { it.copy(unfoldedGridIconSize = size.coerceIn(32, 72)) }
    }

    fun setUnfoldedGridLabels(showLabels: Boolean) {
        dataStore.update { it.copy(unfoldedGridLabels = showLabels) }
    }

    fun setUnfoldedHomeScreenDock(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedHomeScreenDock = enabled) }
    }

    fun setUnfoldedHomeScreenDockRows(rows: Int) {
        dataStore.update { it.copy(unfoldedHomeScreenDockRows = rows.coerceIn(1, 2)) }
    }

    fun setUnfoldedHomeScreenWidgets(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedHomeScreenWidgets = enabled) }
    }

    fun setUnfoldedSplitHomeLayout(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedSplitHomeLayout = enabled) }
    }

    fun setUnfoldedWidgetColumns(columns: Int) {
        dataStore.update { it.copy(unfoldedWidgetColumns = columns.coerceIn(1, 3)) }
    }

    fun setUnfoldedSeparateWidgets(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedSeparateWidgets = enabled) }
    }

    fun setUnfoldedWidgetDrawerPageCount(count: Int) {
        dataStore.update {
            it.copy(
                unfoldedWidgetDrawerPageCount = count.coerceIn(
                    WidgetScreenTarget.MIN_PAGES,
                    WidgetScreenTarget.MAX_PAGES,
                )
            )
        }
    }

    fun setUnfoldedAllowRotation(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedAllowRotation = enabled) }
    }

    fun setUnfoldedHingeMargin(enabled: Boolean) {
        dataStore.update { it.copy(unfoldedHingeMargin = enabled) }
    }

    fun setUnfoldedContentMaxWidth(maxWidthDp: Int) {
        dataStore.update { it.copy(unfoldedContentMaxWidth = maxWidthDp) }
    }

    fun setUnfoldedFavoritesFrequentlyUsedRows(rows: Int) {
        dataStore.update { it.copy(unfoldedFavoritesFrequentlyUsedRows = rows.coerceIn(1, 6)) }
    }
}
