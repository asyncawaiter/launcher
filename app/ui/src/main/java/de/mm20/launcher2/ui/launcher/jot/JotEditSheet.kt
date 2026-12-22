package de.mm20.launcher2.ui.launcher.jot

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Everything about one jot: its text, its reminder, which list it lives in and whether it is
 * pinned. Follows the Material theme like the launcher's other sheets.
 */
@Composable
internal fun JotEditSheet(
    task: JotTask?,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onSave: (JotTask) -> Unit,
    onDelete: (JotTask) -> Unit,
    onPreviewAlarm: (JotTask) -> Unit,
    onArchive: ((JotTask) -> Unit)? = null,
) {
    DismissableBottomSheet(
        state = task,
        expanded = { it != null },
        onDismissRequest = onDismiss,
    ) { current ->
        current ?: return@DismissableBottomSheet

        val textState = remember(current) { TextFieldState(current.text) }
        val text = textState.text.toString()
        var bucket by remember(current) { mutableStateOf(current.bucket) }
        var dueAt by remember(current) { mutableStateOf(current.dueAt) }
        var tier by remember(current) { mutableStateOf(current.alertTier) }
        var pinned by remember(current) { mutableStateOf(current.pinned) }
        var sourceCity by remember(current) { mutableStateOf(current.sourceCity) }
        var sourceZoneId by remember(current) { mutableStateOf(current.sourceZoneId) }
        var showTimePicker by remember(current) { mutableStateOf(false) }

        val context = LocalContext.current
        val worldClockAvailable = remember(context) {
            JotWorldClockBridge.isZoneboardPickerAvailable(context)
        }
        val worldTimeLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val picked = JotWorldClockBridge.parsePickTimeResult(result.data)
                ?: return@rememberLauncherForActivityResult
            dueAt = picked.epochMs
            sourceCity = picked.cityName
            sourceZoneId = picked.zoneId
            if (tier == JotAlertTier.Passive) tier = JotAlertTier.Alarm
        }

        val scheme = MaterialTheme.colorScheme
        val typography = MaterialTheme.typography

        // A time without a tier would never fire, so picking a time implies at least a nudge.
        fun setTime(millis: Long) {
            dueAt = millis
            sourceCity = null
            sourceZoneId = null
            if (tier == JotAlertTier.Passive) tier = JotAlertTier.Nudge
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHighest)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                BasicTextField(
                    state = textState,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = typography.titleMedium.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reminder",
                        style = typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            onPreviewAlarm(
                                current.copy(
                                    text = text.trim().ifBlank { current.text },
                                    alertTier = JotAlertTier.Alarm,
                                )
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.play_arrow_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Preview alarm", maxLines = 1, softWrap = false)
                    }
                }

                JotSegmented(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    segments = listOf(
                        JotSegment("Off", scheme.secondaryContainer, scheme.onSecondaryContainer),
                        JotSegment("Nudge", scheme.tertiaryContainer, scheme.onTertiaryContainer),
                        JotSegment("Alarm", scheme.errorContainer, scheme.onErrorContainer),
                    ),
                    selectedIndex = when {
                        dueAt == null || tier == JotAlertTier.Passive -> 0
                        tier == JotAlertTier.Nudge -> 1
                        else -> 2
                    },
                    onSelect = { index ->
                        if (index == 0) {
                            tier = JotAlertTier.Passive
                            dueAt = null
                            sourceCity = null
                            sourceZoneId = null
                        } else {
                            if (dueAt == null) dueAt = System.currentTimeMillis() + 60 * 60_000L
                            tier = if (index == 1) JotAlertTier.Nudge else JotAlertTier.Alarm
                        }
                    },
                )

                dueAt?.let { due ->
                    val localSummary = remember(due, nowMillis, twentyFourHours) {
                        JotTimeParser.formatLocalDueSummary(
                            targetMillis = due,
                            nowMillis = nowMillis,
                            twentyFourHours = twentyFourHours,
                        )
                    }
                    val worldTag = remember(due, twentyFourHours, sourceCity, sourceZoneId) {
                        JotWorldClockBridge.formatSourceZoneTag(
                            dueAt = due,
                            sourceCity = sourceCity,
                            sourceZoneId = sourceZoneId,
                            twentyFourHours = twentyFourHours,
                        )
                    }
                    JotDueLines(
                        localSummary = localSummary,
                        worldTag = worldTag,
                        primaryColor = scheme.onSurface,
                        secondaryColor = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                    )
                }

                JotQuickTimeGrid(
                    worldClockAvailable = worldClockAvailable,
                    style = JotChipStyle.Sheet,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onSelectPreset = { preset ->
                        val now = System.currentTimeMillis()
                        setTime(preset.draftTime().resolve(now))
                    },
                    onPickTime = { showTimePicker = true },
                    onPickWorldTime = {
                        worldTimeLauncher.launch(
                            JotWorldClockBridge.buildPickTimeIntent(
                                initialEpochMs = dueAt,
                                initialZoneId = sourceZoneId,
                                promptText = text.ifBlank { current.text },
                            )
                        )
                    },
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "List",
                    style = typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                val buckets = JotBucket.entries
                JotSegmented(
                    segments = buckets.map {
                        val label = when (it) {
                            JotBucket.Now -> "Now"
                            JotBucket.Today -> "Today"
                            JotBucket.Morning -> "Morning"
                        }
                        JotSegment(label, scheme.secondaryContainer, scheme.onSecondaryContainer)
                    },
                    selectedIndex = buckets.indexOf(bucket),
                    onSelect = { bucket = buckets[it] },
                )
            }

            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .toggleable(
                        value = pinned,
                        role = Role.Switch,
                        onValueChange = { pinned = it },
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.keep_24px),
                    contentDescription = null,
                    tint = if (pinned) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = "Pin to top",
                    style = typography.bodyLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = pinned, onCheckedChange = null)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        onSave(
                            current.copy(
                                text = text.trim(),
                                bucket = bucket,
                                pinned = pinned,
                                dueAt = dueAt,
                                alertTier = if (dueAt == null) JotAlertTier.Passive else tier,
                                sourceCity = if (dueAt == null) null else sourceCity,
                                sourceZoneId = if (dueAt == null) null else sourceZoneId,
                            )
                        )
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = "Save",
                        style = typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onArchive != null && !current.isArchived) {
                        OutlinedButton(
                            onClick = { onArchive(current) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.archive_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Archive", maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedButton(
                        onClick = { onDelete(current) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.delete_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Delete", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (showTimePicker) {
            JotTimePickerDialog(
                initialMillis = dueAt ?: (System.currentTimeMillis() + 30 * 60_000L),
                twentyFourHours = twentyFourHours,
                onDismiss = { showTimePicker = false },
                onConfirm = { picked ->
                    setTime(picked)
                    showTimePicker = false
                },
            )
        }
    }
}

/**
 * Opposite-page inline editor for the Unfolded board: sits inside a matching dark glass panel so
 * the jot being edited stays highlighted and visible on the facing page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JotEditInlinePane(
    task: JotTask,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onSave: (JotTask) -> Unit,
    onDelete: (JotTask) -> Unit,
    onPreviewAlarm: (JotTask) -> Unit,
    onArchive: ((JotTask) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val textState = remember(task) { TextFieldState(task.text) }
    val text = textState.text.toString()
    var bucket by remember(task) { mutableStateOf(task.bucket) }
    var dueAt by remember(task) { mutableStateOf(task.dueAt) }
    var tier by remember(task) { mutableStateOf(task.alertTier) }
    var pinned by remember(task) { mutableStateOf(task.pinned) }
    var sourceCity by remember(task) { mutableStateOf(task.sourceCity) }
    var sourceZoneId by remember(task) { mutableStateOf(task.sourceZoneId) }
    var showTimePicker by remember(task) { mutableStateOf(false) }

    val context = LocalContext.current
    val worldClockAvailable = remember(context) {
        JotWorldClockBridge.isZoneboardPickerAvailable(context)
    }
    val worldTimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = JotWorldClockBridge.parsePickTimeResult(result.data)
            ?: return@rememberLauncherForActivityResult
        dueAt = picked.epochMs
        sourceCity = picked.cityName
        sourceZoneId = picked.zoneId
        if (tier == JotAlertTier.Passive) tier = JotAlertTier.Alarm
    }

    fun setTime(millis: Long) {
        dueAt = millis
        sourceCity = null
        sourceZoneId = null
        if (tier == JotAlertTier.Passive) tier = JotAlertTier.Nudge
    }

    val isAlarm = tier == JotAlertTier.Alarm

    Column(
        modifier = modifier
            .fillMaxWidth()
            .jotGlass(JotShapes.Panel)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Edit jot",
                color = JotColors.Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            JotCompactPillButton(
                label = "Preview",
                icon = R.drawable.play_arrow_24px,
                onClick = {
                    onPreviewAlarm(
                        task.copy(
                            text = text.trim().ifBlank { task.text },
                            alertTier = JotAlertTier.Alarm,
                        )
                    )
                },
            )
            Spacer(Modifier.width(4.dp))
            JotIconButton(
                icon = R.drawable.close_20px,
                contentDescription = "Close editor",
                tint = JotColors.InkMuted,
                onClick = onDismiss,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(JotColors.Field)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                state = textState,
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = JotColors.Ink,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(JotColors.Sky),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            )
        }

        dueAt?.let { due ->
            val shortTime = remember(due, nowMillis, twentyFourHours) {
                JotTimeParser.formatShortTime(due, nowMillis, twentyFourHours = twentyFourHours)
            }
            val rel = remember(due, nowMillis) {
                JotTimeParser.formatRelativeDue(due, nowMillis)
            }
            val worldTag = remember(due, twentyFourHours, sourceCity, sourceZoneId) {
                JotWorldClockBridge.formatSourceZoneTag(
                    dueAt = due,
                    sourceCity = sourceCity,
                    sourceZoneId = sourceZoneId,
                    twentyFourHours = twentyFourHours,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                JotTierBadge(isAlarm = isAlarm)
                Text(
                    text = shortTime,
                    color = JotColors.Ink,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                Text(
                    text = rel,
                    color = JotColors.InkMuted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (worldTag != null) {
                    JotWorldPill(label = worldTag)
                }
            }
        }

        // Row 1: quick durations + Pick time
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            JotQuickTime.entries.forEach { preset ->
                JotCompactPillButton(
                    label = preset.label,
                    onClick = { setTime(preset.draftTime().resolve(System.currentTimeMillis())) },
                    modifier = Modifier.weight(1f),
                )
            }
            JotCompactPillButton(
                label = "Pick time",
                onClick = { showTimePicker = true },
                modifier = Modifier.weight(1.25f),
            )
        }

        // Row 2: [ Nudge | Alarm ] + World clock + Clear
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            JotNudgeAlarmSwitch(
                isAlarm = isAlarm,
                onSelect = { nextAlarm ->
                    if (dueAt == null) {
                        dueAt = System.currentTimeMillis() + 60 * 60_000L
                    }
                    tier = if (nextAlarm) JotAlertTier.Alarm else JotAlertTier.Nudge
                },
            )
            if (worldClockAvailable) {
                JotCompactPillButton(
                    label = "World clock",
                    icon = R.drawable.public_20px,
                    onClick = {
                        worldTimeLauncher.launch(
                            JotWorldClockBridge.buildPickTimeIntent(
                                initialEpochMs = dueAt,
                                initialZoneId = sourceZoneId,
                                promptText = text.ifBlank { task.text },
                            )
                        )
                    },
                )
            }
            if (dueAt != null) {
                JotCompactPillButton(
                    label = "Clear",
                    onClick = {
                        dueAt = null
                        tier = JotAlertTier.Passive
                        sourceCity = null
                        sourceZoneId = null
                    },
                )
            }
        }

        // List bucket + Pin toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(14.dp))
                .toggleable(
                    value = pinned,
                    role = Role.Switch,
                    onValueChange = { pinned = it },
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.keep_24px),
                contentDescription = null,
                tint = if (pinned) JotColors.Nudge else JotColors.InkMuted,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = "Pin",
                color = JotColors.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = pinned, onCheckedChange = null)
        }

        // Action bar: Archive · Delete · Save
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onArchive != null && !task.isArchived) {
                JotCompactPillButton(
                    label = "Archive",
                    onClick = { onArchive(task) },
                    modifier = Modifier.weight(1f),
                )
            }
            JotCompactPillButton(
                label = "Delete",
                contentColor = JotColors.AlarmBadgeText,
                onClick = { onDelete(task) },
                modifier = Modifier.weight(1f),
            )
            JotCompactPillButton(
                label = "Save",
                containerColor = if (text.isNotBlank()) JotColors.Ink else JotColors.Chip,
                contentColor = if (text.isNotBlank()) Color(0xFF0B0D12) else JotColors.InkFaint,
                onClick = {
                    if (text.isBlank()) return@JotCompactPillButton
                    onSave(
                        task.copy(
                            text = text.trim(),
                            bucket = bucket,
                            pinned = pinned,
                            dueAt = dueAt,
                            alertTier = if (dueAt == null) JotAlertTier.Passive else tier,
                            sourceCity = if (dueAt == null) null else sourceCity,
                            sourceZoneId = if (dueAt == null) null else sourceZoneId,
                        )
                    )
                },
                modifier = Modifier.weight(1.1f),
            )
        }
    }

    if (showTimePicker) {
        JotTimePickerDialog(
            initialMillis = dueAt ?: (System.currentTimeMillis() + 30 * 60_000L),
            twentyFourHours = twentyFourHours,
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                setTime(picked)
                showTimePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JotTimePickerDialog(
    initialMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }
    val tomorrow = remember(today) { today.plusDays(1) }
    val initial = remember(initialMillis, zone) {
        Instant.ofEpochMilli(initialMillis).atZone(zone)
    }
    val pickerState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = twentyFourHours,
    )
    var selectedDate by remember(initialMillis, today) {
        val candidate = initial.toLocalDate()
        mutableStateOf(if (candidate.isBefore(today)) today else candidate)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val isCustomDate = selectedDate != today && selectedDate != tomorrow
    val dateBannerLabel = remember(selectedDate, today) {
        JotTimeParser.formatPickerDateLabel(
            date = selectedDate,
            nowMillis = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            zone = zone,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerHighest)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Choose date from calendar",
                            onClick = { showDatePicker = true },
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.calendar_today_24px),
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = dateBannerLabel,
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Change",
                        style = typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                JotSegmented(
                    segments = listOf(
                        JotSegment("Today", scheme.secondaryContainer, scheme.onSecondaryContainer),
                        JotSegment("Tomorrow", scheme.secondaryContainer, scheme.onSecondaryContainer),
                        JotSegment("Calendar", scheme.secondaryContainer, scheme.onSecondaryContainer),
                    ),
                    selectedIndex = when {
                        selectedDate == today -> 0
                        selectedDate == tomorrow -> 1
                        else -> 2
                    },
                    onSelect = { index ->
                        when (index) {
                            0 -> selectedDate = today
                            1 -> selectedDate = tomorrow
                            else -> showDatePicker = true
                        }
                    },
                )

                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        JotTimeParser.customDateTimeMillis(
                            date = selectedDate,
                            hour24 = pickerState.hour,
                            minute = pickerState.minute,
                            zone = zone,
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(if (isCustomDate) "Set reminder" else "Set time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        },
    )

    if (showDatePicker) {
        val todayUtcMillis = remember(today) { JotTimeParser.localDateToUtcPickerMillis(today) }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = JotTimeParser.localDateToUtcPickerMillis(selectedDate),
            selectableDates = remember(todayUtcMillis, today.year) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                        utcTimeMillis >= todayUtcMillis

                    override fun isSelectableYear(year: Int): Boolean =
                        year >= today.year
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            selectedDate = JotTimeParser.utcPickerMillisToLocalDate(utcMillis)
                        }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
