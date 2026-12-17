package de.mm20.launcher2.ui.launcher.search.now

import android.text.format.DateFormat
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.search.NowMeeting
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.results.AlertRow
import de.mm20.launcher2.ui.launcher.search.results.CardRows
import de.mm20.launcher2.ui.launcher.search.results.HitRow
import de.mm20.launcher2.ui.launcher.search.results.RowIcon
import java.util.Date

private sealed interface NowEntry {
    val id: String

    data class Otp(val item: NotificationAlertItem) : NowEntry {
        override val id: String = "otp-${item.key}"
    }

    data class Meeting(val meeting: NowMeeting) : NowEntry {
        override val id: String = "meeting-${meeting.event.key}"
    }

    data class Jot(val task: JotTask) : NowEntry {
        override val id: String = "jot-${task.id}"
    }
}

/**
 * What needs attention right now, shown before anything is typed: a code that just arrived, the
 * meeting about to start, and jots that are overdue or pinned. A part with nothing to show is left
 * out, and with nothing at all the stack is not there.
 */
fun LazyListScope.NowStack(
    otps: List<NotificationAlertItem>,
    meeting: NowMeeting?,
    jots: List<JotTask>,
    reverse: Boolean,
    viewModel: SearchVM,
) {
    val entries = buildList {
        otps.forEach { add(NowEntry.Otp(it)) }
        meeting?.let { add(NowEntry.Meeting(it)) }
        jots.forEach { add(NowEntry.Jot(it)) }
    }
    if (entries.isEmpty()) return

    CardRows(key = "now", ids = entries.map { it.id }, reverse = reverse) { index ->
        val context = LocalContext.current
        when (val entry = entries[index]) {
            is NowEntry.Otp -> AlertRow(
                item = entry.item,
                highlight = false,
                onClick = { viewModel.openAlert(context, entry.item) },
                onDismiss = { viewModel.dismissNotification(entry.item) },
                onReply = { viewModel.startReply(entry.item) },
            )

            is NowEntry.Meeting -> MeetingRow(
                meeting = entry.meeting,
                onOpen = { viewModel.launch(context, SearchHit.Item(entry.meeting.event, ResultKind.Event)) },
                onJoin = { viewModel.joinMeeting(context, entry.meeting) },
            )

            is NowEntry.Jot -> JotRow(task = entry.task, highlight = false, viewModel = viewModel)
        }
    }
}

@Composable
internal fun MeetingRow(
    meeting: NowMeeting,
    onOpen: () -> Unit,
    onJoin: () -> Unit,
) {
    val context = LocalContext.current
    val event = meeting.event
    val start = event.startTime ?: event.endTime
    val now = remember(event.key) { System.currentTimeMillis() }
    val minutes = ((start - now) / 60_000L).toInt()
    val timeFormat = remember { DateFormat.getTimeFormat(context) }

    HitRow(
        title = event.label,
        overline = if (minutes <= 0) stringResource(R.string.search_now_meeting_now)
        else stringResource(R.string.search_now_meeting_in, minutes),
        subtitle = listOfNotNull(
            "${timeFormat.format(Date(start))} – ${timeFormat.format(Date(event.endTime))}",
            event.location?.takeIf { it.isNotBlank() && meeting.joinUrl == null },
        ).joinToString(" · "),
        highlight = false,
        onClick = onOpen,
        leading = {
            RowIcon(
                icon = if (meeting.joinUrl != null) R.drawable.videocam_24px else R.drawable.event_24px,
                background = MaterialTheme.colorScheme.tertiaryContainer,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        },
        trailing = {
            if (meeting.joinUrl != null) {
                FilledTonalButton(
                    onClick = onJoin,
                    modifier = Modifier.padding(end = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.search_now_join),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
    )
}
