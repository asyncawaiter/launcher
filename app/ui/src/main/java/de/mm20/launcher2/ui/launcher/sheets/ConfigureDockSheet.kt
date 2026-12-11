package de.mm20.launcher2.ui.launcher.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIcon
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.ktx.toPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class ConfigureDockSheetVM : ViewModel(), KoinComponent {
    private val uiSettings: UiSettings by inject()
    private val appRepository: AppRepository by inject()
    private val iconService: IconService by inject()

    val dockKeys = uiSettings.dockApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val dockShowBackground = uiSettings.dockShowBackground
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    val allApps = MutableStateFlow<List<Application>>(emptyList())
    val loading = MutableStateFlow(true)

    fun loadApps() {
        viewModelScope.launch(Dispatchers.Default) {
            loading.value = true
            val apps = appRepository.findMany().first { it.isNotEmpty() }.sorted()
            allApps.value = apps
            loading.value = false
        }
    }

    fun toggleApp(key: String) {
        val current = dockKeys.value.toMutableList()
        if (current.contains(key)) {
            current.remove(key)
        } else {
            current.add(key)
        }
        uiSettings.setDockApps(current)
    }

    fun moveLeft(index: Int) {
        val current = dockKeys.value.toMutableList()
        if (index <= 0 || index >= current.size) return
        val item = current.removeAt(index)
        current.add(index - 1, item)
        uiSettings.setDockApps(current)
    }

    fun moveRight(index: Int) {
        val current = dockKeys.value.toMutableList()
        if (index < 0 || index >= current.lastIndex) return
        val item = current.removeAt(index)
        current.add(index + 1, item)
        uiSettings.setDockApps(current)
    }

    fun removeKey(key: String) {
        val current = dockKeys.value.filter { it != key }
        uiSettings.setDockApps(current)
    }

    fun setDockShowBackground(show: Boolean) {
        uiSettings.setDockShowBackground(show)
    }

    fun getIcon(app: Application, size: Int): Flow<LauncherIcon?> {
        return iconService.getIcon(app, size)
    }
}

@Composable
fun ConfigureDockSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
) {
    DismissableBottomSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        val viewModel: ConfigureDockSheetVM = viewModel()
        val dockKeys by viewModel.dockKeys.collectAsStateWithLifecycle()
        val showBackground by viewModel.dockShowBackground.collectAsStateWithLifecycle()
        val allApps by viewModel.allApps.collectAsStateWithLifecycle()
        val loading by viewModel.loading.collectAsStateWithLifecycle()

        var query by remember { mutableStateOf("") }
        var focusedKey by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(expanded) {
            if (expanded) {
                viewModel.loadApps()
            }
        }

        val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
        val selectedApps = remember(dockKeys, appsByKey) {
            dockKeys.mapNotNull { appsByKey[it] }
        }
        val filteredApps = remember(allApps, query) {
            val q = query.trim()
            if (q.isEmpty()) allApps
            else allApps.filter { it.label.contains(q, ignoreCase = true) }
        }
        val selectedSet = remember(dockKeys) { dockKeys.toSet() }
        val previewIconSizePx = 44.dp.toPixels().toInt()
        val listIconSizePx = 36.dp.toPixels().toInt()

        LaunchedEffect(dockKeys) {
            if (focusedKey != null && focusedKey !in dockKeys) {
                focusedKey = null
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dock_configure_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.dock_selected_count, selectedApps.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }

            // Live dock preview & reorder bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(24.dp),
                color = if (showBackground) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    Color.Transparent
                },
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
            ) {
                if (selectedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.dock_empty_selection),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (app in selectedApps) {
                            val isFocused = focusedKey == app.key
                            val icon by remember(app.key, previewIconSizePx) {
                                viewModel.getIcon(app, previewIconSizePx)
                            }.collectAsState(null)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isFocused) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                },
                                border = if (isFocused) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        focusedKey = if (isFocused) null else app.key
                                    }
                            ) {
                                Box(modifier = Modifier.padding(6.dp)) {
                                    ShapedLauncherIcon(
                                        size = 44.dp,
                                        icon = { icon },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val focusedIndex = focusedKey?.let { key -> dockKeys.indexOf(key) }?.takeIf { it >= 0 }
            AnimatedVisibility(visible = focusedIndex != null) {
                if (focusedIndex != null) {
                    val key = dockKeys[focusedIndex]
                    val label = appsByKey[key]?.label.orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FilledTonalIconButton(
                            onClick = { viewModel.moveLeft(focusedIndex) },
                            enabled = focusedIndex > 0,
                        ) {
                            Icon(
                                painterResource(R.drawable.chevron_backward_24px),
                                contentDescription = stringResource(R.string.dock_move_left),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { viewModel.moveRight(focusedIndex) },
                            enabled = focusedIndex < dockKeys.lastIndex,
                        ) {
                            Icon(
                                painterResource(R.drawable.chevron_forward_24px),
                                contentDescription = stringResource(R.string.dock_move_right),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { viewModel.removeKey(key) },
                        ) {
                            Icon(
                                painterResource(R.drawable.delete_24px),
                                contentDescription = stringResource(R.string.menu_remove),
                            )
                        }
                    }
                }
            }

            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.dock_pill_background),
                    summary = stringResource(R.string.dock_pill_background_summary),
                    iconPadding = false,
                    value = showBackground,
                    onValueChanged = { viewModel.setDockShowBackground(it) },
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                placeholder = { Text(stringResource(R.string.dock_search_apps_hint)) },
                singleLine = true,
                leadingIcon = {
                    Icon(painterResource(R.drawable.search_24px), contentDescription = null)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.close_24px), contentDescription = null)
                        }
                    }
                } else null,
                shape = RoundedCornerShape(16.dp),
            )

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(filteredApps, key = { it.key }) { app ->
                        val isSelected = app.key in selectedSet
                        val icon by remember(app.key, listIconSizePx) {
                            viewModel.getIcon(app, listIconSizePx)
                        }.collectAsState(null)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.toggleApp(app.key) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShapedLauncherIcon(
                                size = 36.dp,
                                icon = { icon },
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { viewModel.toggleApp(app.key) },
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    }
                }
            }
        }
    }
}
