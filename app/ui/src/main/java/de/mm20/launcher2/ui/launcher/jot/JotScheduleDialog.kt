package de.mm20.launcher2.ui.launcher.jot

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.mm20.launcher2.ui.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private enum class SchedulePanel { Reminder, Repeat }

private enum class ClockTarget { Start, End }

/**
 * The one place a jot is scheduled from, used by the capture bar, the row strip and the editor:
 * a date or a duration, its time zone, how early it reminds and how it repeats. Everything is
 * reachable by scrolling down; Clear and OK always stay in view.
 *
 * @param onConfirm gets null when the schedule was cleared.
 */
@Composable
internal fun JotScheduleDialog(
    initial: JotSchedule?,
    initialAlarm: Boolean,
    promptText: String,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (schedule: JotSchedule?, alarm: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val localZone = remember { ZoneId.systemDefault() }
    val nowMillis = remember { System.currentTimeMillis() }
    val opened = remember { JotScheduleDraft.from(initial, nowMillis, localZone) }
    var draft by remember { mutableStateOf(opened) }
    var alarm by remember { mutableStateOf(initialAlarm) }
    // In duration mode the calendar sets either end.
    var pickingEnd by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.from(opened.start)) }
    var panel by remember { mutableStateOf<SchedulePanel?>(null) }
    var clockTarget by remember { mutableStateOf<ClockTarget?>(null) }
    var pickingZone by remember { mutableStateOf(false) }

    val worldClockAvailable = remember(context) { JotWorldClockBridge.isZoneboardPickerAvailable(context) }
    val worldTimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = JotWorldClockBridge.parsePickTimeResult(result.data) ?: return@rememberLauncherForActivityResult
        draft = draft.withInstant(picked.epochMs, picked.zoneId, picked.cityName)
        month = YearMonth.from(draft.start)
    }

    JotSheetTheme {
        val scheme = MaterialTheme.colorScheme
        val typography = MaterialTheme.typography
        // An untouched draft gives back exactly what came in, seconds included.
        val schedule = if (draft == opened && initial != null) initial else draft.toSchedule(localZone)
        val timeFormat = remember(twentyFourHours) {
            DateTimeFormatter.ofPattern(if (twentyFourHours) "HH:mm" else "h:mm a", Locale.getDefault())
        }

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .systemBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        JotSegmented(
                            segments = listOf("Date", "Duration").map {
                                JotSegment(it, scheme.secondaryContainer, scheme.onSecondaryContainer)
                            },
                            selectedIndex = if (draft.duration) 1 else 0,
                            onSelect = {
                                draft = draft.copy(duration = it == 1)
                                pickingEnd = false
                            },
                        )

                        if (draft.duration) {
                            JotDurationFields(
                                draft = draft,
                                pickingEnd = pickingEnd,
                                timeFormat = timeFormat,
                                onPickDate = { end ->
                                    pickingEnd = end
                                    month = YearMonth.from(if (end) draft.end else draft.start)
                                },
                                onPickTime = { clockTarget = it },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .toggleable(
                                        value = draft.allDay,
                                        role = Role.Switch,
                                        onValueChange = { draft = draft.copy(allDay = it) },
                                    )
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "All day",
                                    fontSize = 13.sp,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(checked = draft.allDay, onCheckedChange = null)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                JotDatePreset.entries.forEach { preset ->
                                    JotPresetButton(
                                        preset = preset,
                                        onClick = {
                                            draft = draft.withPreset(preset, nowMillis)
                                            month = YearMonth.from(draft.start)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        JotMonthGrid(
                            month = month,
                            today = remember(draft.zone) {
                                JotScheduleMath.localDateTime(nowMillis, draft.zone).toLocalDate()
                            },
                            first = draft.start.toLocalDate(),
                            last = draft.lastDate,
                            onMonthChange = { month = it },
                            onPick = { date ->
                                draft = if (draft.duration && pickingEnd) draft.withEndDate(date) else draft.withStartDate(date)
                            },
                        )

                        HorizontalDivider(thickness = 0.75.dp, color = scheme.outlineVariant)

                        if (!draft.duration) {
                            JotScheduleRow(
                                icon = R.drawable.schedule_24px,
                                label = "Time",
                                value = draft.start.format(timeFormat),
                                onClick = { clockTarget = ClockTarget.Start },
                            )
                        }
                        if (!draft.isAllDay) {
                            val offset = JotZones.offset(draft.zone, schedule.dueAt)
                            JotScheduleRow(
                                icon = R.drawable.public_24px,
                                label = "Time zone",
                                value = "${draft.city ?: JotZones.city(draft.zone.id)}, $offset",
                                onClick = { pickingZone = true },
                            )
                            if (draft.zone.id != localZone.id) {
                                Text(
                                    text = "Here that is " +
                                        JotScheduleLabels.whenLabel(schedule, nowMillis, twentyFourHours, localZone),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(start = 32.dp, bottom = 2.dp),
                                )
                            }
                            if (worldClockAvailable) {
                                JotChip(
                                    label = "Pick in World Clock",
                                    icon = R.drawable.public_20px,
                                    style = JotChipStyle.Sheet,
                                    onClick = {
                                        runCatching {
                                            worldTimeLauncher.launch(
                                                JotWorldClockBridge.buildPickTimeIntent(
                                                    initialEpochMs = schedule.dueAt,
                                                    initialZoneId = draft.zone.id,
                                                    promptText = promptText,
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.padding(start = 30.dp),
                                )
                            }
                        }

                        JotScheduleRow(
                            icon = R.drawable.alarm_24px,
                            label = "Reminder",
                            value = JotScheduleLabels.lead(schedule.remindBeforeMinutes, draft.isAllDay),
                            expanded = panel == SchedulePanel.Reminder,
                            onClick = {
                                panel = if (panel == SchedulePanel.Reminder) null else SchedulePanel.Reminder
                            },
                        )
                        JotSchedulePanel(visible = panel == SchedulePanel.Reminder) {
                            JotReminderChoices(
                                minutes = schedule.remindBeforeMinutes,
                                allDay = draft.isAllDay,
                                onPick = { draft = draft.copy(remindBeforeMinutes = it) },
                            )
                        }
                        JotSegmented(
                            segments = listOf(
                                JotSegment("Nudge", scheme.tertiaryContainer, scheme.onTertiaryContainer),
                                JotSegment("Alarm", scheme.errorContainer, scheme.onErrorContainer),
                            ),
                            selectedIndex = if (alarm) 1 else 0,
                            onSelect = { alarm = it == 1 },
                        )

                        JotScheduleRow(
                            icon = R.drawable.autorenew_24px,
                            label = "Repeat",
                            value = draft.repeat?.let(JotScheduleLabels::repeat) ?: "Never",
                            expanded = panel == SchedulePanel.Repeat,
                            onClick = { panel = if (panel == SchedulePanel.Repeat) null else SchedulePanel.Repeat },
                        )
                        JotSchedulePanel(visible = panel == SchedulePanel.Repeat) {
                            JotRepeatChoices(
                                rule = draft.repeat,
                                start = draft.start.toLocalDate(),
                                onPick = {
                                    draft = draft.withRepeat(it)
                                    month = YearMonth.from(draft.start)
                                },
                            )
                        }

                        val preview = remember(schedule) { JotTask(alertTier = JotAlertTier.Nudge).withSchedule(schedule) }
                        if (JotScheduleMath.nextAlertAt(preview, nowMillis) == null) {
                            Text(
                                text = "This time has already passed, so it will not ring.",
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = scheme.error,
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.75.dp, color = scheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { if (initial == null) onDismiss() else onConfirm(null, false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = if (initial == null) "Cancel" else "Clear",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Button(
                            onClick = { onConfirm(schedule, alarm) },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = "OK",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        clockTarget?.let { target ->
            JotClockDialog(
                initial = (if (target == ClockTarget.End) draft.end else draft.start).toLocalTime(),
                twentyFourHours = twentyFourHours,
                onDismiss = { clockTarget = null },
                onConfirm = { time ->
                    clockTarget = null
                    draft = if (target == ClockTarget.End) draft.withEndTime(time) else draft.withStartTime(time)
                },
            )
        }

        if (pickingZone) {
            JotZoneDialog(
                selected = draft.zone,
                localZone = localZone,
                atMillis = schedule.dueAt,
                timeFormat = timeFormat,
                onDismiss = { pickingZone = false },
                onPick = { zone, city ->
                    pickingZone = false
                    // The clock time stays: "2 PM, but in Tokyo".
                    draft = draft.copy(zone = zone, city = city)
                },
            )
        }
    }
}

@Composable
private fun JotPresetButton(preset: JotDatePreset, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            painter = painterResource(
                when (preset) {
                    JotDatePreset.Today -> R.drawable.light_mode_24px
                    JotDatePreset.Tomorrow -> R.drawable.today_24px
                    JotDatePreset.NextWeek -> R.drawable.event_24px
                    JotDatePreset.Tonight -> R.drawable.dark_mode_24px
                }
            ),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = preset.label,
            color = scheme.onSurface,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun JotDurationFields(
    draft: JotScheduleDraft,
    pickingEnd: Boolean,
    timeFormat: DateTimeFormatter,
    onPickDate: (end: Boolean) -> Unit,
    onPickTime: (ClockTarget) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }
    val dateYearFormat = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }
    ClockTarget.entries.forEach { target ->
        val isEnd = target == ClockTarget.End
        val value = if (isEnd) draft.end else draft.start
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (isEnd) "End" else "Start",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.widthIn(min = 38.dp),
            )
            JotFieldBox(
                text = value.format(if (value.year == LocalDate.now().year) dateFormat else dateYearFormat),
                selected = pickingEnd == isEnd,
                onClickLabel = if (isEnd) "Set the end day in the calendar" else "Set the start day in the calendar",
                onClick = { onPickDate(isEnd) },
                modifier = Modifier.weight(1.2f),
            )
            if (!draft.allDay) {
                JotFieldBox(
                    text = value.format(timeFormat),
                    selected = false,
                    onClickLabel = if (isEnd) "Change the end time" else "Change the start time",
                    onClick = { onPickTime(target) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun JotFieldBox(
    text: String,
    selected: Boolean,
    onClickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(scheme.surfaceContainerHighest)
            .border(1.5.dp, if (selected) scheme.primary else Color.Transparent, shape)
            .clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = scheme.onSurface, fontSize = 12.5.sp, textAlign = TextAlign.Center)
    }
}

/** Six weeks, always, so the rows below never jump between months. */
@Composable
private fun JotMonthGrid(
    month: YearMonth,
    today: LocalDate,
    first: LocalDate,
    last: LocalDate,
    onMonthChange: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = remember { Locale.getDefault() }
    val weekStart = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val title = remember(month, locale) { month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)) }
    val spoken = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val gridStart = remember(month, weekStart) {
        val firstDay = month.atDay(1)
        firstDay.minusDays(((firstDay.dayOfWeek.value - weekStart.value + 7) % 7).toLong())
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
            )
            JotIconButton(
                icon = R.drawable.chevron_backward_24px,
                contentDescription = "Previous month",
                tint = scheme.onSurfaceVariant,
                buttonSize = 32.dp,
                iconSize = 17.dp,
                onClick = { onMonthChange(month.minusMonths(1)) },
            )
            JotIconButton(
                icon = R.drawable.today_24px,
                contentDescription = "Back to this month",
                tint = scheme.onSurfaceVariant,
                buttonSize = 32.dp,
                iconSize = 17.dp,
                onClick = { onMonthChange(YearMonth.from(today)) },
            )
            JotIconButton(
                icon = R.drawable.chevron_forward_24px,
                contentDescription = "Next month",
                tint = scheme.onSurfaceVariant,
                buttonSize = 32.dp,
                iconSize = 17.dp,
                onClick = { onMonthChange(month.plusMonths(1)) },
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            for (offset in 0L..6L) {
                Text(
                    text = weekStart.plus(offset).getDisplayName(TextStyle.NARROW, locale),
                    color = scheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for (week in 0L..5L) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (day in 0L..6L) {
                    val date = gridStart.plusDays(week * 7 + day)
                    val isEdge = date == first || date == last
                    val inRange = !date.isBefore(first) && !date.isAfter(last)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(31.dp)
                            .selectable(
                                selected = inRange,
                                role = Role.RadioButton,
                                onClick = { onPick(date) },
                            )
                            .semantics { contentDescription = date.format(spoken) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isEdge -> scheme.primary
                                        inRange -> scheme.secondaryContainer
                                        date == today -> scheme.surfaceContainerHighest
                                        else -> Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                color = when {
                                    isEdge -> scheme.onPrimary
                                    inRange -> scheme.onSecondaryContainer
                                    date == today -> scheme.primary
                                    YearMonth.from(date) != month -> scheme.onSurface.copy(alpha = 0.36f)
                                    else -> scheme.onSurface
                                },
                                fontSize = 12.5.sp,
                                fontWeight = if (isEdge || date == today) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A labelled value that opens something. The value wraps under itself rather than being cut. */
@Composable
private fun JotScheduleRow(
    @DrawableRes icon: Int,
    label: String,
    value: String,
    onClick: () -> Unit,
    expanded: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Text(text = label, fontSize = 13.sp, color = scheme.onSurface)
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(
                if (expanded) R.drawable.keyboard_arrow_up_24px else R.drawable.chevron_forward_24px
            ),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun JotSchedulePanel(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible = visible) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JotReminderChoices(minutes: Int, allDay: Boolean, onPick: (Int) -> Unit) {
    val choices = if (allDay) JotScheduleLabels.AllDayLeadChoices else JotScheduleLabels.LeadChoices
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 2.dp),
    ) {
        // A lead set elsewhere, such as 15 minutes from the command line, stays on offer.
        (choices + minutes).distinct().sorted().forEach { choice ->
            JotChip(
                label = JotScheduleLabels.lead(choice, allDay),
                selected = choice == minutes,
                style = JotChipStyle.Sheet,
                onClick = { onPick(choice) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JotRepeatChoices(rule: JotRepeat?, start: LocalDate, onPick: (JotRepeat?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val weekday = JotScheduleLabels.weekday(start.dayOfWeek.value)
    val monthDay = remember(start) { start.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) }
    val presets = listOf(
        "Never" to null,
        "Daily" to JotRepeat(JotRepeatUnit.Day),
        "Weekly ($weekday)" to JotRepeat(JotRepeatUnit.Week),
        "Monthly (day ${rule?.monthDay ?: start.dayOfMonth})" to JotRepeat(JotRepeatUnit.Month),
        "Yearly ($monthDay)" to JotRepeat(JotRepeatUnit.Year),
        "Every weekday (Mon to Fri)" to JotRepeat.EveryWeekday,
    )
    // The anchor day is a detail of the rule, not a different choice.
    val plain = rule?.copy(monthDay = null)
    var custom by remember { mutableStateOf(presets.none { it.second == plain }) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 2.dp),
    ) {
        presets.forEach { (label, preset) ->
            JotChip(
                label = label,
                selected = !custom && preset == plain,
                style = JotChipStyle.Sheet,
                onClick = {
                    custom = false
                    if (preset != plain) onPick(preset)
                },
            )
        }
        JotChip(
            label = "Custom",
            selected = custom,
            style = JotChipStyle.Sheet,
            onClick = {
                custom = true
                if (rule == null) onPick(JotRepeat(JotRepeatUnit.Day))
            },
        )
    }

    if (!custom || rule == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Every",
            fontSize = 13.sp,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        JotIconButton(
            icon = R.drawable.keyboard_arrow_down_24px,
            contentDescription = "Lower",
            tint = scheme.onSurfaceVariant,
            buttonSize = 32.dp,
            iconSize = 18.dp,
            onClick = { if (rule.interval > 1) onPick(rule.copy(interval = rule.interval - 1)) },
        )
        Text(
            text = rule.interval.toString(),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 32.dp),
        )
        JotIconButton(
            icon = R.drawable.keyboard_arrow_up_24px,
            contentDescription = "Higher",
            tint = scheme.onSurfaceVariant,
            buttonSize = 32.dp,
            iconSize = 18.dp,
            onClick = { if (rule.interval < JotRepeat.MAX_INTERVAL) onPick(rule.copy(interval = rule.interval + 1)) },
        )
    }
    JotSegmented(
        segments = JotRepeatUnit.entries.map {
            JotSegment(
                label = if (rule.interval == 1) it.name else "${it.name}s",
                selectedContainer = scheme.secondaryContainer,
                selectedContent = scheme.onSecondaryContainer,
            )
        },
        selectedIndex = rule.unit.ordinal,
        onSelect = { index ->
            val unit = JotRepeatUnit.entries[index]
            val days = if (unit == JotRepeatUnit.Week) listOf(start.dayOfWeek.value) else emptyList()
            if (unit != rule.unit) onPick(JotRepeat(unit, rule.interval, days))
        },
    )
    if (rule.unit == JotRepeatUnit.Week) {
        val chosen = rule.weekdays.ifEmpty { listOf(start.dayOfWeek.value) }
        val weekStart = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) {
            for (offset in 0L..6L) {
                val day = weekStart.plus(offset).value
                val on = day in chosen
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .toggleable(
                            value = on,
                            role = Role.Checkbox,
                            // At least one day has to stay.
                            enabled = !on || chosen.size > 1,
                            onValueChange = {
                                val next = if (on) chosen - day else chosen + day
                                onPick(rule.copy(weekdays = next.sorted()))
                            },
                        )
                        .semantics { contentDescription = JotScheduleLabels.weekday(day, TextStyle.FULL) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (on) scheme.primary else scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = JotScheduleLabels.weekday(day, TextStyle.NARROW),
                            color = if (on) scheme.onPrimary else scheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JotClockDialog(
    initial: LocalTime,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
    confirmLabel: (LocalTime) -> String = { "Set time" },
) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = twentyFourHours,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            ) { Text(confirmLabel(LocalTime.of(state.hour, state.minute)), fontSize = 13.sp) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(36.dp)) {
                Text("Cancel", fontSize = 13.sp)
            }
        },
    )
}

/** Every city Android has a zone for. Works without the World Clock app. */
@Composable
private fun JotZoneDialog(
    selected: ZoneId,
    localZone: ZoneId,
    atMillis: Long,
    timeFormat: DateTimeFormatter,
    onDismiss: () -> Unit,
    onPick: (ZoneId, city: String?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val filter = rememberTextFieldState()
    val query = filter.text.toString()
    val places = remember(query) { JotZones.search(query, atMillis) }

    @Composable
    fun ZoneRow(zone: ZoneId, name: String, isSelected: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) scheme.secondaryContainer else Color.Transparent)
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, fontSize = 13.5.sp, lineHeight = 17.sp, color = scheme.onSurface)
                Text(
                    text = JotZones.offset(zone, atMillis),
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                text = JotScheduleMath.localDateTime(atMillis, zone).format(timeFormat),
                fontSize = 13.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = scheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceContainerHighest)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text("City, country or +5:30", fontSize = 13.5.sp, color = scheme.onSurfaceVariant)
                    }
                    BasicTextField(
                        state = filter,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    if (query.isBlank()) {
                        item(key = "local") {
                            ZoneRow(
                                zone = localZone,
                                name = "Here (${JotZones.city(localZone.id)})",
                                isSelected = selected.id == localZone.id,
                                onClick = { onPick(localZone, null) },
                            )
                        }
                    }
                    items(places, key = { "${it.zoneId}|${it.city}" }) { place ->
                        val zone = remember(place.zoneId) { ZoneId.of(place.zoneId) }
                        ZoneRow(
                            zone = zone,
                            name = place.city,
                            isSelected = selected.id == place.zoneId && place.zoneId != localZone.id,
                            onClick = { onPick(zone, place.city) },
                        )
                    }
                }
                if (places.isEmpty()) {
                    Text(
                        text = "No city matches \"$query\".",
                        fontSize = 12.5.sp,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(34.dp),
                ) { Text("Cancel", fontSize = 13.sp) }
            }
        }
    }
}
