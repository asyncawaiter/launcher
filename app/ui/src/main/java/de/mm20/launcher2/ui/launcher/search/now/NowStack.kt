package de.mm20.launcher2.ui.launcher.search.now

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.search.NowMeeting
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.results.AlertRow
import de.mm20.launcher2.ui.launcher.search.results.CardRows
import de.mm20.launcher2.ui.launcher.search.results.HitMetaStyle
import de.mm20.launcher2.ui.launcher.search.results.HitRowButton
import de.mm20.launcher2.ui.launcher.search.results.RowIcon
import kotlinx.coroutines.delay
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

            is NowEntry.Jot -> JotRow(task = entry.task, highlight = false, viewModel = viewModel, textLines = 1)
        }
    }
}

private val MeetingTitleStyle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

/** How often the row looks at the clock again, so "in 3 min" counts down and turns into "now". */
private const val MeetingTickMillis = 20_000L

/**
 * The meeting that is on, or the next one. It says which of the two before it says anything else:
 *
 * - on now, a pulsing dot and NOW in the live colour, and a badge in it;
 * - still to come, how many minutes are left, in the signal colour.
 *
 * Under that is the meeting's name, and beside it the one thing the row is there for: Join, as a
 * solid pill. When the meeting has no link to join, the row opens the event.
 */
@Composable
internal fun MeetingRow(
    meeting: NowMeeting,
    onOpen: () -> Unit,
    onJoin: () -> Unit,
) {
    val context = LocalContext.current
    val colors = deckColors()
    val event = meeting.event
    val start = event.startTime ?: event.endTime
    val now by produceState(System.currentTimeMillis(), event.key) {
        while (true) {
            delay(MeetingTickMillis)
            value = System.currentTimeMillis()
        }
    }
    // Rounded up, so a meeting 20 seconds away is "in 1 min" and not already "now".
    val minutes = ((start - now + 59_999L) / 60_000L).toInt()
    val live = minutes <= 0
    val tone = if (live) colors.live else colors.signal
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val time = remember(start, event.endTime, event.location, meeting.joinUrl) {
        listOfNotNull(
            "${timeFormat.format(Date(start))} – ${timeFormat.format(Date(event.endTime))}",
            event.location?.takeIf { it.isNotBlank() && meeting.joinUrl == null },
        ).joinToString("  ·  ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 60.dp)
            .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(
            icon = if (meeting.joinUrl != null) R.drawable.videocam_24px else R.drawable.event_24px,
            size = 36.dp,
            tint = tone,
            // On now, the badge itself is lit. Before that it is the plain glass of any row.
            fill = if (live) colors.live.copy(alpha = 0.13f) else Color.Unspecified,
            rim = if (live) colors.live.copy(alpha = 0.30f) else Color.Unspecified,
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (live) {
                    LiveDot(color = colors.live)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = (
                        if (live) stringResource(R.string.search_now_meeting_now)
                        else stringResource(R.string.search_now_meeting_in, minutes)
                        ).uppercase(),
                    style = DeckEyebrowStyle,
                    color = tone,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = time,
                    modifier = Modifier.weight(1f),
                    style = HitMetaStyle,
                    color = colors.contentMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = event.label,
                modifier = Modifier.padding(top = 1.dp),
                style = MeetingTitleStyle,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (meeting.joinUrl != null) {
            Spacer(Modifier.width(8.dp))
            HitRowButton(onClick = onJoin, primary = true, height = 34.dp) {
                Text(
                    text = stringResource(R.string.search_now_join),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** How many times the live dot breathes each time Search comes to the front, before it rests. */
private const val LivePulses = 12

/**
 * The mark of something happening now: a 7dp dot inside a soft halo of its own colour that swells
 * and fades, slowly enough to read as breathing rather than blinking.
 *
 * It breathes for about twenty seconds each time the launcher comes to the front and then rests
 * with its halo still, so a meeting that runs for an hour does not keep the screen redrawing.
 */
@Composable
private fun LiveDot(color: Color) {
    val phase = remember { Animatable(1f) }
    var shown by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        shown++
        onPauseOrDispose { }
    }
    LaunchedEffect(shown) {
        repeat(LivePulses) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(1600, easing = LinearOutSlowInEasing))
        }
    }
    Box(modifier = Modifier.size(13.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .graphicsLayer {
                    val swell = phase.value
                    val scale = 0.55f + 0.45f * swell
                    scaleX = scale
                    scaleY = scale
                    alpha = 0.40f * (1f - swell) + 0.16f
                }
                .background(color, CircleShape),
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, CircleShape),
        )
    }
}
