package de.mm20.launcher2.ui.settings.foldable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.FoldableSettings
import de.mm20.launcher2.preferences.ui.FoldableSettingsData
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppsWidget
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.NotesWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.util.UUID

class FoldableSettingsScreenVM(
    private val foldableSettings: FoldableSettings,
    private val widgetRepository: WidgetRepository,
) : ViewModel() {

    val settings = foldableSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), FoldableSettingsData())

    fun setSeparateLayout(enabled: Boolean) = foldableSettings.setSeparateLayout(enabled)
    fun setUnfoldedGridColumnCount(count: Int) = foldableSettings.setUnfoldedGridColumnCount(count)
    fun setUnfoldedGridIconSize(size: Int) = foldableSettings.setUnfoldedGridIconSize(size)
    fun setUnfoldedGridLabels(showLabels: Boolean) = foldableSettings.setUnfoldedGridLabels(showLabels)
    fun setUnfoldedHomeScreenDock(enabled: Boolean) = foldableSettings.setUnfoldedHomeScreenDock(enabled)
    fun setUnfoldedHomeScreenDockRows(rows: Int) = foldableSettings.setUnfoldedHomeScreenDockRows(rows)
    fun setUnfoldedHomeScreenWidgets(enabled: Boolean) = foldableSettings.setUnfoldedHomeScreenWidgets(enabled)
    fun setUnfoldedSplitHomeLayout(enabled: Boolean) = foldableSettings.setUnfoldedSplitHomeLayout(enabled)
    fun setUnfoldedWidgetColumns(columns: Int) = foldableSettings.setUnfoldedWidgetColumns(columns)
    fun setUnfoldedSeparateWidgets(enabled: Boolean) = foldableSettings.setUnfoldedSeparateWidgets(enabled)
    fun setUnfoldedWidgetDrawerPageCount(count: Int) = foldableSettings.setUnfoldedWidgetDrawerPageCount(count)
    fun setUnfoldedAllowRotation(enabled: Boolean) = foldableSettings.setUnfoldedAllowRotation(enabled)
    fun setUnfoldedHingeMargin(enabled: Boolean) = foldableSettings.setUnfoldedHingeMargin(enabled)
    fun setUnfoldedContentMaxWidth(maxWidthDp: Int) = foldableSettings.setUnfoldedContentMaxWidth(maxWidthDp)
    fun setUnfoldedFavoritesFrequentlyUsedRows(rows: Int) =
        foldableSettings.setUnfoldedFavoritesFrequentlyUsedRows(rows)

    fun copyCoverWidgetsToUnfolded(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var copiedTotal = 0
            for (target in WidgetScreenTarget.entries) {
                for (page in 0 until WidgetScreenTarget.MAX_PAGES) {
                    val coverParent = target.idForPostureAndPage(false, false, page)
                    val unfoldedParent = target.idForPostureAndPage(true, true, page)
                    val coverWidgets = widgetRepository.get(parent = coverParent).first()
                    val copies = coverWidgets.mapNotNull { widget ->
                        when (widget) {
                            is WeatherWidget -> widget.copy(id = UUID.randomUUID())
                            is MusicWidget -> widget.copy(id = UUID.randomUUID())
                            is CalendarWidget -> widget.copy(id = UUID.randomUUID())
                            is AppsWidget -> widget.copy(id = UUID.randomUUID())
                            is NotesWidget -> widget.copy(id = UUID.randomUUID())
                            is AppWidget -> null
                        }
                    }
                    if (copies.isNotEmpty()) {
                        val existing = widgetRepository.get(parent = unfoldedParent).first()
                        widgetRepository.set(existing + copies, unfoldedParent)
                        copiedTotal += copies.size
                    }
                }
            }
            onDone(copiedTotal)
        }
    }

    companion object : KoinComponent {
        val Factory = viewModelFactory {
            initializer {
                FoldableSettingsScreenVM(
                    foldableSettings = get(),
                    widgetRepository = get(),
                )
            }
        }
    }
}
