package de.mm20.launcher2.ui.launcher.widgets

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppsWidget
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.NotesWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

class WidgetsVM(
    private val parentId: UUID?,
) : ViewModel(), KoinComponent {
    private val widgetRepository: WidgetRepository by inject()

    private val uiSettings: UiSettings by inject()

    val editButton = uiSettings.widgetEditButton
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val widgets = widgetRepository.get(parent = parentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    fun addWidget(widget: Widget, index: Int? = null) {
        val widgets = widgets.value.toMutableList()
        if (index == null) {
            widgets.add(widget)
        } else {
            widgets.add(index.coerceAtMost(widgets.size), widget)
        }
        widgetRepository.set(widgets, parentId)
    }

    fun removeWidget(widget: Widget) {
        widgetRepository.delete(widget)
    }

    fun updateWidget(widget: Widget) {
        widgetRepository.update(widget)
    }

    fun moveUp(index: Int) {
        val widgets = widgets.value.toMutableList()
        val widget = widgets.removeAt(index)
        widgets.add(index - 1, widget)
        widgetRepository.set(widgets, parentId)
    }

    fun moveDown(index: Int) {
        val widgets = widgets.value.toMutableList()
        val widget = widgets.removeAt(index)
        widgets.add(index + 1, widget)
        widgetRepository.set(widgets, parentId)
    }

    fun moveWidgetToParent(widget: Widget, targetParentId: UUID, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            widgetRepository.moveWidget(widget, targetParentId)
            onDone()
        }
    }

    fun copyBuiltInWidgetsFrom(sourceParentId: String, onDone: (Int) -> Unit = {}) {
        val sourceId = try {
            UUID.fromString(sourceParentId)
        } catch (e: IllegalArgumentException) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            val sourceWidgets = widgetRepository.get(parent = sourceId).first()
            val copies = sourceWidgets.mapNotNull { widget ->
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
                val current = widgets.value
                widgetRepository.set(current + copies, parentId)
            }
            onDone(copies.size)
        }
    }

    companion object : KoinComponent {
        fun Factory(parentId: String) = viewModelFactory {
            initializer {
                val id = try {
                    UUID.fromString(parentId)
                } catch (e: IllegalArgumentException) {
                    Log.e("WidgetsVM", "Invalid parentId: $parentId", e)
                    null
                }
                WidgetsVM(id)
            }
        }
    }
}
