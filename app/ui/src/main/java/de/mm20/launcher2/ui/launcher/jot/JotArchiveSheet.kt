package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet

/**
 * Dedicated Jots Vault interface:
 * - Upcoming: active reminders scheduled beyond the home screen's 1-week rolling window
 * - Archived: tasks parked off the home screen, restorable in one tap
 * - Done: cleared completed tasks
 */
@Composable
internal fun JotArchiveSheet(
    expanded: Boolean,
    upcomingTasks: List<JotTask>,
    archivedTasks: List<JotTask>,
    initialTab: JotVaultTab?,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onEditUpcoming: (JotTask) -> Unit,
    onDeleteUpcoming: (JotTask) -> Unit,
    onUnarchive: (JotTask) -> Unit,
    onDelete: (JotTask) -> Unit,
) {
    DismissableBottomSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        maxSheetWidth = 640.dp,
    ) {
        val scheme = MaterialTheme.colorScheme
        val typography = MaterialTheme.typography

        val parked = remember(archivedTasks) { archivedTasks.filter { !it.isCompleted } }
        val completed = remember(archivedTasks) { archivedTasks.filter { it.isCompleted } }
        var tab by remember(expanded, initialTab) {
            val defaultIndex = when (initialTab) {
                JotVaultTab.Upcoming -> 0
                JotVaultTab.Archived -> 1
                JotVaultTab.Done -> 2
                null -> when {
                    upcomingTasks.isNotEmpty() -> 0
                    parked.isNotEmpty() -> 1
                    completed.isNotEmpty() -> 2
                    else -> 1
                }
            }
            mutableIntStateOf(defaultIndex)
        }
        val filterState = rememberTextFieldState()
        val query = filterState.text.toString().trim()

        val activeSource = when (tab) {
            0 -> upcomingTasks
            1 -> parked
            else -> completed
        }
        val visibleItems = remember(activeSource, query) {
            if (query.isEmpty()) {
                activeSource
            } else {
                activeSource.filter { it.text.contains(query, ignoreCase = true) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (tab == 0) R.drawable.calendar_today_24px else R.drawable.archive_24px
                    ),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Upcoming & Archive",
                    style = typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Close sheet",
                            onClick = onDismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close_20px),
                        contentDescription = "Close",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            JotSegmented(
                modifier = Modifier.padding(horizontal = 20.dp),
                segments = listOf(
                    JotSegment(
                        label = "Upcoming (${upcomingTasks.size})",
                        selectedContainer = scheme.secondaryContainer,
                        selectedContent = scheme.onSecondaryContainer,
                    ),
                    JotSegment(
                        label = "Archived (${parked.size})",
                        selectedContainer = scheme.secondaryContainer,
                        selectedContent = scheme.onSecondaryContainer,
                    ),
                    JotSegment(
                        label = "Done (${completed.size})",
                        selectedContainer = scheme.secondaryContainer,
                        selectedContent = scheme.onSecondaryContainer,
                    ),
                ),
                selectedIndex = tab,
                onSelect = { tab = it },
            )

            if (tab == 0 && upcomingTasks.isNotEmpty()) {
                Text(
                    text = "Scheduled beyond 1 week. These appear on your home screen automatically 7 days before they're due.",
                    style = typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            if (activeSource.size > 4 || query.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerHighest)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.search_24px),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Filter archive",
                                style = typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            state = filterState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = typography.bodyMedium.copy(color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = { filterState.clearText() }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close_20px),
                                contentDescription = "Clear filter",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (visibleItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            query.isNotEmpty() -> "No jots match \"$query\"."
                            tab == 0 -> "No reminders scheduled beyond 1 week. Pick a later date from the calendar and it will stay here until 7 days before."
                            tab == 1 -> "Nothing archived yet. Swipe left on any jot on your home screen to park it here."
                            else -> "No cleared tasks yet."
                        },
                        style = typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 500.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items = visibleItems, key = { it.id }) { item ->
                        if (tab == 0) {
                            JotUpcomingCard(
                                task = item,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                                onEdit = { onEditUpcoming(item) },
                                onDelete = { onDeleteUpcoming(item) },
                            )
                        } else {
                            JotArchiveCard(
                                task = item,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                                onUnarchive = { onUnarchive(item) },
                                onDelete = { onDelete(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JotUpcomingCard(
    task: JotTask,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val due = task.dueAt
    val dueSummary = remember(due, nowMillis, twentyFourHours) {
        due?.let {
            JotTimeParser.formatLocalDueSummary(
                targetMillis = it,
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
            )
        }
    }
    val worldTag = remember(due, twentyFourHours, task.sourceCity, task.sourceZoneId) {
        due?.let {
            JotWorldClockBridge.formatSourceZoneTag(
                dueAt = it,
                sourceCity = task.sourceCity,
                sourceZoneId = task.sourceZoneId,
                twentyFourHours = twentyFourHours,
            )
        }
    }
    val tierColor = when (task.alertTier) {
        JotAlertTier.Alarm -> scheme.error
        JotAlertTier.Nudge -> scheme.primary
        JotAlertTier.Passive -> scheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClickLabel = "Edit upcoming jot", onClick = onEdit)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(task.alertTier.icon()),
                    contentDescription = null,
                    tint = tierColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = task.text,
                    style = typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            if (dueSummary != null) {
                JotDueLines(
                    localSummary = dueSummary,
                    worldTag = worldTag,
                    primaryColor = tierColor,
                    secondaryColor = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 26.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onEdit,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.edit_24px),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Edit",
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.height(44.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
            ) {
                Icon(
                    painter = painterResource(R.drawable.delete_24px),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Delete",
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun JotArchiveCard(
    task: JotTask,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onUnarchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val timestamp = task.archivedAt ?: task.completedAt ?: task.createdAt
    val ageLabel = remember(timestamp, nowMillis, task.isCompleted) {
        val verb = if (task.isCompleted) "Completed" else "Archived"
        "$verb ${JotTimeParser.formatAge(timestamp, nowMillis)}"
    }
    val futureDueSummary = remember(task.dueAt, nowMillis, twentyFourHours) {
        val due = task.dueAt
        if (due != null && due > nowMillis) {
            JotTimeParser.formatLocalDueSummary(
                targetMillis = due,
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
            )
        } else {
            null
        }
    }
    val worldTag = remember(task.dueAt, twentyFourHours, task.sourceCity, task.sourceZoneId, futureDueSummary) {
        val due = task.dueAt
        if (due != null && futureDueSummary != null) {
            JotWorldClockBridge.formatSourceZoneTag(
                dueAt = due,
                sourceCity = task.sourceCity,
                sourceZoneId = task.sourceZoneId,
                twentyFourHours = twentyFourHours,
            )
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = task.text,
                style = typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            Text(
                text = ageLabel,
                style = typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            if (futureDueSummary != null) {
                JotDueLines(
                    localSummary = futureDueSummary,
                    worldTag = worldTag,
                    primaryColor = scheme.primary,
                    secondaryColor = scheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onUnarchive,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.unarchive_24px),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Move to home",
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.height(44.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
            ) {
                Icon(
                    painter = painterResource(R.drawable.delete_24px),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Delete",
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
