package de.mm20.launcher2.ui.launcher.widgets

import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.base.LocalAppWidgetHost
import de.mm20.launcher2.ui.component.Banner
import de.mm20.launcher2.ui.ktx.animateTo
import de.mm20.launcher2.ui.launcher.sheets.WidgetPickerSheet
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.Widget
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun WidgetColumn(
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    onEditModeChange: (Boolean) -> Unit,
    parentId: String,
    columns: Int = 1,
    columnSpacing: Dp = 8.dp,
    copyFromParentId: String? = null,
    pageCount: Int = 1,
    currentPageIndex: Int = 0,
    onMoveWidgetToPage: ((Widget, Int) -> Unit)? = null,
) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: WidgetsVM = viewModel(
        key = "widgets-column-$parentId",
        factory = WidgetsVM.Factory(parentId),
    )
    val snackbarHostState = LocalSnackbarHostState.current

    var addNewWidget by rememberSaveable { mutableStateOf(false) }
    val effectiveColumns = columns.coerceIn(1, 3)


    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        val scope = rememberCoroutineScope()
        val widgets by viewModel.widgets.collectAsState()

        if (widgets.isEmpty() && copyFromParentId != null && !editMode && currentPageIndex == 0) {
            Banner(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                text = stringResource(R.string.foldable_empty_unfolded_widgets),
                icon = R.drawable.dashboard_2_24px,
                primaryAction = {
                    OutlinedButton(
                        onClick = {
                            viewModel.copyBuiltInWidgetsFrom(copyFromParentId) { copied ->
                                scope.launch {
                                    val msg = if (copied > 0) {
                                        context.getString(R.string.preference_foldable_copy_widgets_done, copied)
                                    } else {
                                        context.getString(R.string.preference_foldable_copy_widgets_none)
                                    }
                                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.foldable_copy_from_cover))
                    }
                }
            )
        } else if (widgets.isEmpty() && pageCount > 1 && currentPageIndex > 0 && !editMode) {
            Banner(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                text = stringResource(R.string.widget_empty_page_hint),
                icon = R.drawable.widgets_add_24px,
                primaryAction = {
                    OutlinedButton(onClick = { addNewWidget = true }) {
                        Text(stringResource(R.string.widget_add_widget))
                    }
                }
            )
        }

        if (effectiveColumns > 1 && !editMode && widgets.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(columnSpacing),
            ) {
                for (col in 0 until effectiveColumns) {
                    Column(
                        modifier = Modifier.weight(1f),
                    ) {
                        var firstInCol = true
                        for ((i, widget) in widgets.withIndex()) {
                            if (i % effectiveColumns != col) continue
                            val isFirst = firstInCol
                            firstInCol = false
                            key(widget.id) {
                                val widgetHost = LocalAppWidgetHost.current
                                WidgetItem(
                                    widget = widget,
                                    editMode = false,
                                    onWidgetAdd = { newWidget, offset ->
                                        viewModel.addWidget(newWidget, i + offset)
                                    },
                                    onWidgetRemove = {
                                        lifecycleOwner.lifecycleScope.launch {
                                            viewModel.removeWidget(widget)
                                            val result = snackbarHostState.showSnackbar(
                                                message = context.getString(R.string.widget_removed),
                                                actionLabel = context.getString(R.string.action_undo),
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                viewModel.addWidget(widget, i)
                                            } else {
                                                if (widget is AppWidget) {
                                                    widgetHost.deleteAppWidgetId(widget.config.widgetId)
                                                }
                                            }
                                        }
                                    },
                                    onWidgetUpdate = {
                                        viewModel.updateWidget(it)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = if (!isFirst) 8.dp else 0.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column {
                val swapThresholds = remember(widgets) {
                    Array(widgets.size) { floatArrayOf(0f, 0f) }
                }
                val widgetsWithIndex = remember(widgets) { widgets.withIndex() }
                for ((i, widget) in widgetsWithIndex) {
                    key(widget.id) {
                        var dragOffsetAfterSwap = remember<Float?> { null }
                        val offsetY =
                            remember(widgets) { mutableFloatStateOf(dragOffsetAfterSwap ?: 0f) }

                        LaunchedEffect(widgets) {
                            dragOffsetAfterSwap = null
                        }

                        val widgetHost = LocalAppWidgetHost.current

                        WidgetItem(
                            widget = widget,
                            editMode = editMode,
                            onWidgetAdd = { widget, offset ->
                                viewModel.addWidget(widget, i + offset)
                            },
                            onWidgetRemove = {
                                lifecycleOwner.lifecycleScope.launch {
                                    viewModel.removeWidget(widget)
                                    val result = snackbarHostState.showSnackbar(
                                        message = context.getString(R.string.widget_removed),
                                        actionLabel = context.getString(R.string.action_undo),
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.addWidget(widget, i)
                                    } else {
                                        if (widget is AppWidget) {
                                            widgetHost.deleteAppWidgetId(widget.config.widgetId)
                                        }
                                    }
                                }
                            },
                            onWidgetUpdate = {
                                viewModel.updateWidget(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPlaced {
                                    swapThresholds[i][0] = it.positionInParent().y
                                    swapThresholds[i][1] = it.positionInParent().y + it.size.height
                                }
                                .padding(top = if (i > 0) 8.dp else 0.dp)
                                .offset {
                                    IntOffset(0, offsetY.value.toInt())
                                },
                            draggableState = rememberDraggableState {
                                scope.launch {
                                    val newOffset = offsetY.value + it
                                    offsetY.value = newOffset
                                    if (i > 0 && newOffset < (swapThresholds[i - 1][0] - swapThresholds[i - 1][1])) {
                                        if (dragOffsetAfterSwap == null) {
                                            dragOffsetAfterSwap =
                                                swapThresholds[i - 1][1] - swapThresholds[i - 1][0] + newOffset
                                            viewModel.moveUp(i)
                                        }
                                    }
                                    if (i < widgets.lastIndex && newOffset > (swapThresholds[i + 1][1] - swapThresholds[i + 1][0])) {
                                        if (dragOffsetAfterSwap == null) {
                                            dragOffsetAfterSwap =
                                                swapThresholds[i + 1][0] - swapThresholds[i + 1][1] + newOffset
                                            viewModel.moveDown(i)
                                        }
                                    }
                                }
                            },
                            onDragStopped = {
                                scope.launch {
                                    offsetY.animateTo(0f)
                                }
                            },
                            availablePages = pageCount,
                            currentPageIndex = currentPageIndex,
                            onMoveToPage = onMoveWidgetToPage?.let { move ->
                                { targetPage -> move(widget, targetPage) }
                            },
                        )
                    }
                }
            }
        }

        val editButton by viewModel.editButton.collectAsState()
        if (editMode || editButton == true) {
            val title = stringResource(
                if (editMode) R.string.widget_add_widget
                else R.string.menu_edit_widgets,
            )

            Button(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                onClick = {
                    if (!editMode) {
                        onEditModeChange(true)
                    } else {
                        addNewWidget = true
                    }
                },
            ) {
                Icon(
                    modifier = Modifier
                        .padding(end = ButtonDefaults.IconSpacing)
                        .size(ButtonDefaults.IconSize),
                    painter = painterResource(
                        if (editMode) R.drawable.add_20px else R.drawable.edit_20px,
                    ),
                    contentDescription = null,
                )
                Text(title)
            }

        }
    }

    WidgetPickerSheet(
        expanded = addNewWidget,
        onDismiss = { addNewWidget = false },
        onWidgetSelected = {
            viewModel.addWidget(it)
            addNewWidget = false
        },
    )
}
