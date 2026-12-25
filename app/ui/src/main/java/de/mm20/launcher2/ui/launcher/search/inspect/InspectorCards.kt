package de.mm20.launcher2.ui.launcher.search.inspect

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotAlertTier
import de.mm20.launcher2.ui.launcher.jot.JotScheduleLabels
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.jot.detailLines
import de.mm20.launcher2.ui.launcher.jot.icon
import de.mm20.launcher2.ui.launcher.jot.isOverdue
import de.mm20.launcher2.ui.launcher.jot.rememberLinkedText
import de.mm20.launcher2.ui.launcher.jot.schedule
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsIndex
import de.mm20.launcher2.ui.launcher.search.command.SystemToggleEngine
import de.mm20.launcher2.ui.launcher.search.command.ToggleStatus
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard
import de.mm20.launcher2.ui.launcher.search.deck.DeckIconButton
import de.mm20.launcher2.ui.launcher.search.results.AlertIcon
import de.mm20.launcher2.ui.launcher.search.results.rememberToggleStatus

@Composable
internal fun JotCard(
    task: JotTask,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val now = remember(task) { System.currentTimeMillis() }
    val twentyFourHours = remember { DateFormat.is24HourFormat(context) }
    val due = task.dueAt
    val completedAt = task.completedAt

    PaneHeader(
        overline = stringResource(R.string.search_inspect_jot),
        title = when {
            completedAt != null -> stringResource(
                R.string.search_inspect_jot_done_at,
                JotTimeParser.formatShortTime(completedAt, now, twentyFourHours = twentyFourHours),
            )

            due != null -> listOfNotNull(
                stringResource(R.string.search_jot_overdue).takeIf { task.isOverdue(now) },
                task.schedule?.let { JotScheduleLabels.whenLabel(it, now, twentyFourHours) },
            ).joinToString(" · ")

            else -> stringResource(R.string.search_inspect_jot_no_time)
        },
        subtitle = listOfNotNull(
            when (task.alertTier) {
                JotAlertTier.Alarm -> stringResource(R.string.search_inspect_jot_alarm)
                JotAlertTier.Nudge -> stringResource(R.string.search_inspect_jot_reminder)
                JotAlertTier.Passive -> null
            }.takeIf { due != null && completedAt == null },
            task.repeat?.let(JotScheduleLabels::repeat),
            stringResource(R.string.search_inspect_jot_pinned).takeIf { task.pinned },
            stringResource(R.string.search_inspect_jot_added, JotTimeParser.formatAge(task.createdAt, now)),
        ).joinToString(" · "),
        leading = {
            PaneBadge(if (completedAt != null) R.drawable.check_circle_24px_filled else task.alertTier.icon())
        },
        trailing = { close() },
    )
    PaneTile {
        Text(
            text = task.text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (completedAt != null) TextDecoration.LineThrough else null,
        )
    }
    if (task.detailLines.isNotEmpty()) {
        PaneTile {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                task.note?.let {
                    Text(
                        text = rememberLinkedText(it, LocalPaneColors.current.accent),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                task.checklist.forEach { item ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            painter = painterResource(
                                if (item.done) R.drawable.check_circle_24px_filled else R.drawable.circle_24px
                            ),
                            contentDescription = stringResource(R.string.search_jot_done).takeIf { item.done },
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = rememberLinkedText(item.text, LocalPaneColors.current.accent),
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
        }
    }
    PaneActions {
        PaneAction(
            icon = if (completedAt != null) R.drawable.undo_24px else R.drawable.check_circle_24px,
            label = stringResource(if (completedAt != null) R.string.search_jot_reopen else R.string.search_jot_done),
            primary = true,
            onClick = { viewModel.completeJot(task) },
        )
        PaneAction(
            icon = if (task.pinned) R.drawable.star_20px_filled else R.drawable.star_20px,
            label = stringResource(when {
                        task.pinned -> R.string.search_jot_unpin
                        task.hasActiveTrigger -> R.string.search_jot_keep_on_home
                        else -> R.string.search_jot_pin
                    }),
            onClick = { viewModel.togglePinJot(task) },
        )
        PaneAction(
            icon = R.drawable.edit_24px,
            label = stringResource(R.string.edit),
            onClick = { viewModel.editingJot.value = task },
        )
    }
    if (completedAt == null) {
        PaneSection(title = stringResource(R.string.search_inspect_snooze)) {
            PaneActions {
                PaneAction(
                    icon = R.drawable.snooze_24px,
                    label = stringResource(R.string.search_inspect_snooze_15m),
                    onClick = { viewModel.snoozeJot(task, minutes = 15) },
                )
                PaneAction(
                    icon = R.drawable.snooze_24px,
                    label = stringResource(R.string.search_inspect_snooze_1h),
                    onClick = { viewModel.snoozeJot(task, minutes = 60) },
                )
                PaneAction(
                    icon = R.drawable.schedule_24px,
                    label = stringResource(R.string.search_inspect_snooze_tonight),
                    onClick = { viewModel.snoozeJotUntil(task, JotTimeParser.tonightMillis()) },
                )
                PaneAction(
                    icon = R.drawable.light_mode_24px,
                    label = stringResource(R.string.search_inspect_snooze_morning),
                    onClick = { viewModel.snoozeJotUntil(task, JotTimeParser.nextMorningMillis()) },
                )
            }
        }
    }
}

@Composable
internal fun AlertCard(
    item: NotificationAlertItem,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val code = item.otpCode
    val time = remember(item.postTime) {
        DateUtils.getRelativeTimeSpanString(
            item.postTime,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }

    PaneHeader(
        overline = when (item.source) {
            AlertSource.Active -> item.appLabel
            AlertSource.Sms -> stringResource(R.string.search_inspect_alert_sms)
            AlertSource.Recent -> stringResource(R.string.search_inspect_alert_recent, item.appLabel)
        },
        title = item.title,
        subtitle = time,
        leading = { AlertIcon(item) },
        trailing = { close() },
    )
    if (code != null) {
        PaneTile(onClick = { copyToClipboard(context, code) }) {
            Text(
                text = code,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                fontSize = 34.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                color = LocalPaneColors.current.accent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    if (item.body.isNotBlank()) PaneBody(text = item.body)
    if (item.canReply) {
        InlineReply(
            hint = stringResource(R.string.search_reply_to, item.title),
            onSend = { viewModel.reply(context, item, it) },
        )
    }
    PaneActions {
        if (code != null) {
            PaneAction(
                icon = R.drawable.content_copy_24px,
                label = stringResource(R.string.search_inspect_copy_code),
                primary = true,
                onClick = { copyToClipboard(context, code) },
            )
        }
        PaneAction(
            icon = R.drawable.open_in_new_24px,
            label = stringResource(R.string.search_inspect_open),
            primary = code == null,
            onClick = { viewModel.openAlertSource(context, item) },
        )
        if (item.isClearable) {
            PaneAction(
                icon = R.drawable.close_20px,
                label = stringResource(R.string.search_inspect_dismiss),
                onClick = { viewModel.dismissNotification(item) },
            )
        }
    }
}

/** A reply box of the pane's own: what is typed here goes to the notification, not to Search. */
@Composable
private fun InlineReply(
    hint: String,
    onSend: (String) -> Unit,
) {
    val colors = LocalPaneColors.current
    var text by remember { mutableStateOf("") }
    val send = {
        if (text.isNotBlank()) {
            onSend(text)
            text = ""
        }
    }
    PaneTile {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.contentMuted,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.content),
                    maxLines = 4,
                    cursorBrush = SolidColor(colors.signal),
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Send,
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                )
            }
            Spacer(Modifier.width(4.dp))
            DeckIconButton(
                icon = R.drawable.send_24px,
                contentDescription = stringResource(R.string.search_reply_send),
                colors = colors,
                enabled = text.isNotBlank(),
                accent = true,
                onClick = send,
            )
        }
    }
}

@Composable
internal fun SettingCard(
    hit: SearchHit.Setting,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val entry = hit.entry
    val toggle = entry.toggle
    val status = rememberToggleStatus(toggle)
    val resolution = remember(entry.id) { SystemSettingsIndex.resolve(context, entry) }
    val note = remember(entry.id) { SystemSettingsIndex.destinationNote(context, entry) }
    val target = resolution.intent

    PaneHeader(
        overline = entry.category,
        title = entry.title,
        subtitle = entry.subtitle,
        leading = { PaneBadge(entry.iconRes) },
        trailing = { close() },
    )
    when (status) {
        is ToggleStatus.Ready -> PaneTile(onClick = { viewModel.launch(context, hit) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (status.on) R.string.search_inspect_on else R.string.search_inspect_off),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(checked = status.on, onCheckedChange = { viewModel.launch(context, hit) })
            }
        }

        is ToggleStatus.NeedsAccess -> PaneHint(stringResource(R.string.search_inspect_needs_access))

        else -> if (toggle?.adbOnly == true) {
            PaneHint(stringResource(R.string.search_inspect_adb_hint))
            PaneBody(text = SystemToggleEngine.grantCommand(context))
        }
    }
    PaneActions {
        if (status is ToggleStatus.NeedsAccess) {
            PaneAction(
                icon = R.drawable.lock_24px,
                label = stringResource(R.string.search_toggle_allow),
                primary = true,
                onClick = { context.tryStartActivity(status.grant) },
            )
        }
        if (target != null) {
            PaneAction(
                icon = R.drawable.open_in_new_24px,
                label = stringResource(R.string.search_inspect_open_settings),
                primary = status == null || status == ToggleStatus.Unavailable,
                onClick = {
                    viewModel.recordQuery()
                    entry.launch(context)
                },
            )
        }
        if (toggle?.adbOnly == true && status == ToggleStatus.Unavailable) {
            PaneAction(
                icon = R.drawable.content_copy_24px,
                label = stringResource(R.string.search_inspect_copy_command),
                onClick = { copyToClipboard(context, SystemToggleEngine.grantCommand(context)) },
            )
        }
    }
    if (target != null) {
        PaneSection(title = stringResource(R.string.search_inspect_target)) {
            PaneTile {
                PaneFact(
                    icon = R.drawable.settings_24px,
                    text = target.component?.shortClassName?.removePrefix(".") ?: target.action.orEmpty(),
                    label = listOfNotNull(target.component?.packageName ?: entry.packageName, note).joinToString(" · "),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
internal fun CommandCard(
    hit: SearchHit.Command,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val command = hit.command
    PaneHeader(
        overline = command.badge,
        title = command.title,
        titleLines = 3,
        subtitle = command.subtitle,
        leading = { PaneBadge(command.iconRes) },
        trailing = { close() },
    )
    PaneActions {
        PaneAction(
            icon = R.drawable.keyboard_return_24px,
            label = stringResource(R.string.search_inspect_run),
            primary = true,
            onClick = { viewModel.launch(context, hit) },
        )
    }
}

@Composable
internal fun SaveJotCard(
    hit: SearchHit.SaveJot,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val capture = hit.capture
    val label = remember(capture) { capture.timeLabel(twentyFourHours = DateFormat.is24HourFormat(context)) }
    PaneHeader(
        overline = stringResource(R.string.search_jot_save),
        title = label ?: stringResource(R.string.search_inspect_jot_no_time),
        leading = { PaneBadge(R.drawable.add_24px) },
        trailing = { close() },
    )
    PaneBody(text = capture.text)
    PaneActions {
        PaneAction(
            icon = R.drawable.add_24px,
            label = stringResource(R.string.search_jot_save),
            primary = true,
            onClick = { viewModel.saveJot(capture) },
        )
    }
}
