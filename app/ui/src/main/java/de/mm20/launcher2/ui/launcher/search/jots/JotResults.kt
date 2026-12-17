package de.mm20.launcher2.ui.launcher.search.jots

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotAlertTier
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.jot.icon
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.common.ShowAllButton
import de.mm20.launcher2.ui.launcher.search.results.CardRows
import de.mm20.launcher2.ui.launcher.search.results.EnterBadge
import de.mm20.launcher2.ui.launcher.search.results.HitRow
import de.mm20.launcher2.ui.launcher.search.results.RowIcon

private const val ShowAllId = "show-all"

/**
 * Jots as a card of rows that can be finished, snoozed and pinned without leaving Search.
 *
 * @param enterId the id of the hit Enter runs, to badge the matching row.
 * @param limit show at most this many, with a "show all" row after them.
 */
fun LazyListScope.JotResults(
    jots: List<JotTask>,
    enterId: String?,
    reverse: Boolean,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((JotTask) -> Unit)? = null,
) {
    if (jots.isEmpty()) return
    val shown = jots.take(limit)
    val truncated = jots.size > shown.size
    val ids = shown.map { it.id } + listOfNotNull(ShowAllId.takeIf { truncated })
    CardRows(key = "jot", ids = ids, reverse = reverse) { index ->
        val task = shown.getOrNull(index)
        if (task == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            JotRow(
                task = task,
                highlight = enterId == "jot:${task.id}",
                viewModel = viewModel,
                onLongClick = onInspect?.let { { it(task) } },
            )
        }
    }
}

/** One jot with its due time, and Done, Snooze and Pin on the row itself. Tapping it opens it. */
@Composable
internal fun JotRow(
    task: JotTask,
    highlight: Boolean,
    viewModel: SearchVM,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val now = remember(task) { System.currentTimeMillis() }
    val twentyFourHours = remember { DateFormat.is24HourFormat(context) }
    val due = task.dueAt
    val overdue = !task.isCompleted && due != null && due <= now
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val background by animateColorAsState(
        if (highlight) MaterialTheme.colorScheme.surfaceVariant
        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { viewModel.completeJot(task) },
            modifier = Modifier
                .padding(start = 4.dp)
                .size(48.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (task.isCompleted) R.drawable.check_circle_24px_filled else R.drawable.circle_24px
                ),
                contentDescription = stringResource(
                    if (task.isCompleted) R.string.search_jot_reopen else R.string.search_jot_done
                ),
                tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else muted,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(onClick = { viewModel.editingJot.value = task }, onLongClick = onLongClick)
                .padding(vertical = 8.dp),
        ) {
            // A jot is the user's own sentence: two lines, then it is cut. Nothing else is.
            Text(
                text = task.text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (task.isCompleted) muted else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (due != null && !task.isCompleted) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (overdue) MaterialTheme.colorScheme.error else muted
                    Icon(
                        painter = painterResource(task.alertTier.icon()),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = tint,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = dueLabel(task, due, now, overdue, twentyFourHours),
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (highlight) {
            Spacer(Modifier.width(8.dp))
            EnterBadge()
        }
        if (!task.isCompleted) {
            IconButton(
                onClick = { viewModel.snoozeJot(task) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.snooze_24px),
                    contentDescription = stringResource(R.string.search_jot_snooze_hour_description),
                    modifier = Modifier.size(22.dp),
                    tint = muted,
                )
            }
        }
        IconButton(
            onClick = { viewModel.togglePinJot(task) },
            modifier = Modifier
                .padding(end = 4.dp)
                .size(48.dp),
        ) {
            Icon(
                painter = painterResource(if (task.pinned) R.drawable.star_20px_filled else R.drawable.star_20px),
                contentDescription = stringResource(
                    if (task.pinned) R.string.search_jot_unpin else R.string.search_jot_pin
                ),
                modifier = Modifier.size(22.dp),
                tint = if (task.pinned) MaterialTheme.colorScheme.primary else muted,
            )
        }
    }
}

@Composable
private fun dueLabel(task: JotTask, due: Long, now: Long, overdue: Boolean, twentyFourHours: Boolean): String {
    val time = JotTimeParser.formatShortTime(due, now, twentyFourHours = twentyFourHours)
    val tier = when (task.alertTier) {
        JotAlertTier.Alarm -> "Alarm"
        JotAlertTier.Nudge -> "Reminder"
        JotAlertTier.Passive -> null
    }
    val head = if (overdue) "${stringResource(R.string.search_jot_overdue)} · $time" else time
    return listOfNotNull(head, tier).joinToString(" · ")
}

/** The row that saves what is typed as a new jot, with the time it would be due. */
@Composable
internal fun SaveJotRow(
    capture: JotCapture,
    highlight: Boolean,
    onSave: () -> Unit,
) {
    val context = LocalContext.current
    val label = remember(capture) {
        capture.timeLabel(twentyFourHours = DateFormat.is24HourFormat(context))
    }
    HitRow(
        title = capture.text,
        overline = stringResource(R.string.search_jot_save),
        subtitle = label,
        highlight = highlight,
        onClick = onSave,
        leading = {
            RowIcon(
                icon = R.drawable.add_24px,
                background = MaterialTheme.colorScheme.primaryContainer,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    )
}
