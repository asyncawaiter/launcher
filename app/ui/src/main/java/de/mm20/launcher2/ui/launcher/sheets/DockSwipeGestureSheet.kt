package de.mm20.launcher2.ui.launcher.sheets

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.preferences.DockIconSwipeAction
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import org.koin.compose.koinInject

internal fun extractShortcutId(shortcut: AppShortcut): String {
    val pkg = shortcut.packageName ?: return shortcut.key
    val prefix = "shortcut://$pkg/"
    return if (shortcut.key.startsWith(prefix)) {
        shortcut.key.removePrefix(prefix).substringBefore(':')
    } else {
        shortcut.key
    }
}

internal fun describeDockSwipeAction(
    context: Context,
    action: DockIconSwipeAction?,
    appsByKey: Map<String, Application>,
): String {
    return when (action) {
        null, is DockIconSwipeAction.ShortcutsPopup ->
            context.getString(R.string.dock_swipe_up_shortcuts_popup_short)
        is DockIconSwipeAction.LaunchShortcut -> action.label
        is DockIconSwipeAction.LaunchApp -> {
            val targetName = appsByKey[action.appKey]?.let { it.labelOverride ?: it.label }
            if (targetName != null) {
                context.getString(R.string.dock_swipe_up_launch_app_value, targetName)
            } else {
                context.getString(R.string.dock_swipe_up_launch_app)
            }
        }
        is DockIconSwipeAction.OpenAppInfo ->
            context.getString(R.string.dock_swipe_up_open_app_info)
        is DockIconSwipeAction.None ->
            context.getString(R.string.dock_swipe_up_none)
    }
}

@Composable
fun DockSwipeGestureSheet(
    app: Application?,
    currentAction: DockIconSwipeAction?,
    allApps: List<Application>,
    onSelect: (DockIconSwipeAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val expanded = app != null
    DismissableBottomSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        if (app == null) return@DismissableBottomSheet

        val appShortcutRepository: AppShortcutRepository = koinInject()
        val iconService: IconService = koinInject()

        val shortcuts by remember(app.key) {
            appShortcutRepository.findMany(
                componentName = app.componentName,
                user = app.user,
                manifest = true,
                dynamic = true,
                pinned = true,
                limit = 12,
            )
        }.collectAsState(emptyList())

        val effectiveAction = currentAction ?: DockIconSwipeAction.ShortcutsPopup
        val iconSizePx = 32.dp.toPixels().toInt()
        val headerIconSizePx = 36.dp.toPixels().toInt()
        val appIcon by remember(app, headerIconSizePx) {
            iconService.getIcon(app, headerIconSizePx)
        }.collectAsState(null)

        var pickingApp by remember(app.key) { mutableStateOf(false) }
        var appQuery by remember(app.key) { mutableStateOf("") }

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
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pickingApp) {
                    IconButton(onClick = { pickingApp = false }) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back_24px),
                            contentDescription = stringResource(R.string.menu_back),
                        )
                    }
                } else {
                    ShapedLauncherIcon(
                        size = 36.dp,
                        icon = { appIcon },
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pickingApp) {
                            stringResource(R.string.dock_swipe_up_pick_app)
                        } else {
                            stringResource(R.string.dock_swipe_up_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!pickingApp) {
                        Text(
                            text = stringResource(
                                R.string.dock_swipe_up_summary,
                                app.labelOverride ?: app.label,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }

            AnimatedContent(targetState = pickingApp, label = "DockSwipeGestureMode") { isPickingApp ->
                if (isPickingApp) {
                    val filteredApps = remember(allApps, appQuery) {
                        val q = appQuery.trim()
                        if (q.isEmpty()) allApps
                        else allApps.filter { (it.labelOverride ?: it.label).contains(q, ignoreCase = true) }
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = appQuery,
                            onValueChange = { appQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            placeholder = { Text(stringResource(R.string.dock_search_apps_hint)) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(painterResource(R.drawable.search_24px), contentDescription = null)
                            },
                            trailingIcon = if (appQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { appQuery = "" }) {
                                        Icon(painterResource(R.drawable.close_24px), contentDescription = null)
                                    }
                                }
                            } else null,
                            shape = RoundedCornerShape(16.dp),
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 360.dp),
                        ) {
                            items(filteredApps, key = { it.key }) { candidate ->
                                val isSelected = effectiveAction is DockIconSwipeAction.LaunchApp &&
                                    effectiveAction.appKey == candidate.key
                                val candidateIcon by remember(candidate.key, iconSizePx) {
                                    iconService.getIcon(candidate, iconSizePx)
                                }.collectAsState(null)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onSelect(DockIconSwipeAction.LaunchApp(candidate.key))
                                            onDismiss()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShapedLauncherIcon(
                                        size = 32.dp,
                                        icon = { candidateIcon },
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = candidate.labelOverride ?: candidate.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            onSelect(DockIconSwipeAction.LaunchApp(candidate.key))
                                            onDismiss()
                                        },
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Section 1: App-specific shortcuts
                        Text(
                            text = stringResource(R.string.dock_swipe_up_section_shortcuts),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            if (shortcuts.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.dock_swipe_up_no_shortcuts,
                                            app.labelOverride ?: app.label,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    shortcuts.forEachIndexed { index, shortcut ->
                                        if (index > 0) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                            )
                                        }
                                        val isSelected = effectiveAction is DockIconSwipeAction.LaunchShortcut &&
                                            effectiveAction.shortcutKey == shortcut.key
                                        val shortcutIcon by remember(shortcut.key, iconSizePx) {
                                            iconService.getIcon(shortcut, iconSizePx)
                                        }.collectAsState(null)
                                        val shortcutLabel = shortcut.labelOverride ?: shortcut.label
                                        val pkg = shortcut.packageName ?: app.componentName.packageName
                                        val actionObj = DockIconSwipeAction.LaunchShortcut(
                                            packageName = pkg,
                                            shortcutId = extractShortcutId(shortcut),
                                            shortcutKey = shortcut.key,
                                            label = shortcutLabel,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelect(actionObj)
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ShapedLauncherIcon(
                                                size = 32.dp,
                                                shape = CircleShape,
                                                icon = { shortcutIcon },
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = shortcutLabel,
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = {
                                                    onSelect(actionObj)
                                                    onDismiss()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: General & secondary app actions
                        Text(
                            text = stringResource(R.string.dock_swipe_up_section_other),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Default: Shortcuts Popup
                                SwipeActionOptionRow(
                                    icon = R.drawable.swipe_up_alt_24px,
                                    label = stringResource(R.string.dock_swipe_up_shortcuts_popup),
                                    selected = effectiveAction is DockIconSwipeAction.ShortcutsPopup,
                                    onClick = {
                                        onSelect(DockIconSwipeAction.ShortcutsPopup)
                                        onDismiss()
                                    },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                                // Launch another app
                                val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
                                val launchAppSub = if (effectiveAction is DockIconSwipeAction.LaunchApp) {
                                    appsByKey[effectiveAction.appKey]?.let { it.labelOverride ?: it.label }
                                } else null
                                SwipeActionOptionRow(
                                    icon = R.drawable.open_in_new_24px,
                                    label = stringResource(R.string.dock_swipe_up_launch_app),
                                    subtitle = launchAppSub,
                                    selected = effectiveAction is DockIconSwipeAction.LaunchApp,
                                    onClick = { pickingApp = true },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                                // Open App Info
                                SwipeActionOptionRow(
                                    icon = R.drawable.info_24px,
                                    label = stringResource(R.string.dock_swipe_up_open_app_info),
                                    selected = effectiveAction is DockIconSwipeAction.OpenAppInfo,
                                    onClick = {
                                        onSelect(DockIconSwipeAction.OpenAppInfo)
                                        onDismiss()
                                    },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                                // None
                                SwipeActionOptionRow(
                                    icon = R.drawable.close_24px,
                                    label = stringResource(R.string.dock_swipe_up_none),
                                    selected = effectiveAction is DockIconSwipeAction.None,
                                    onClick = {
                                        onSelect(DockIconSwipeAction.None)
                                        onDismiss()
                                    },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeActionOptionRow(
    icon: Int,
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        RadioButton(
            selected = selected,
            onClick = onClick,
        )
    }
}
