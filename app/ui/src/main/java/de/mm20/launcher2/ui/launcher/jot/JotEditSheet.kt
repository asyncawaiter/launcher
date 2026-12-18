package de.mm20.launcher2.ui.launcher.jot

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import java.time.Instant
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
) {
    DismissableBottomSheet(
        state = task,
        expanded = { it != null },
        onDismissRequest = onDismiss,
    ) { current ->
        current ?: return@DismissableBottomSheet

        val textState = remember(current.id) { TextFieldState(current.text) }
        val text = textState.text.toString()
        var bucket by remember(current.id) { mutableStateOf(current.bucket) }
        var dueAt by remember(current.id) { mutableStateOf(current.dueAt) }
        var tier by remember(current.id) { mutableStateOf(current.alertTier) }
        var pinned by remember(current.id) { mutableStateOf(current.pinned) }
        var sourceCity by remember(current.id) { mutableStateOf(current.sourceCity) }
        var sourceZoneId by remember(current.id) { mutableStateOf(current.sourceZoneId) }
        var showTimePicker by remember(current.id) { mutableStateOf(false) }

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
                    val summary = remember(due, nowMillis, twentyFourHours, sourceCity, sourceZoneId) {
                        JotTimeParser.formatDueSummary(
                            targetMillis = due,
                            nowMillis = nowMillis,
                            twentyFourHours = twentyFourHours,
                            sourceCity = sourceCity,
                            sourceZoneId = sourceZoneId,
                        )
                    }
                    Text(
                        text = summary,
                        style = typography.bodyLarge,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    JotQuickTime.entries.forEach { preset ->
                        JotChip(
                            label = preset.label,
                            style = JotChipStyle.Sheet,
                            onClick = {
                                val now = System.currentTimeMillis()
                                setTime(preset.draftTime(now).resolve(now))
                                preset.bucketForExisting?.let { bucket = it }
                            },
                        )
                    }
                    JotChip(
                        label = "Pick time",
                        icon = R.drawable.schedule_24px,
                        style = JotChipStyle.Sheet,
                        onClick = { showTimePicker = true },
                    )
                    if (worldClockAvailable) {
                        JotChip(
                            label = "World time",
                            icon = R.drawable.public_20px,
                            style = JotChipStyle.Sheet,
                            onClick = {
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
                }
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
                    painter = painterResource(
                        if (pinned) R.drawable.star_20px_filled else R.drawable.star_20px
                    ),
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { onDelete(current) },
                    modifier = Modifier.height(56.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.delete_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Delete", maxLines = 1, softWrap = false)
                }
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
                        .weight(1f)
                        .height(56.dp),
                ) {
                    Text(
                        text = "Save",
                        style = typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JotTimePickerDialog(
    initialMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val initial = remember(initialMillis) {
        Instant.ofEpochMilli(initialMillis).atZone(ZoneId.systemDefault())
    }
    val pickerState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = twentyFourHours,
    )
    var tomorrow by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                JotSegmented(
                    segments = listOf(
                        JotSegment("Today", scheme.secondaryContainer, scheme.onSecondaryContainer),
                        JotSegment("Tomorrow", scheme.secondaryContainer, scheme.onSecondaryContainer),
                    ),
                    selectedIndex = if (tomorrow) 1 else 0,
                    onSelect = { tomorrow = it == 1 },
                )
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        JotTimeParser.customTimeMillis(
                            hour24 = pickerState.hour,
                            minute = pickerState.minute,
                            tomorrow = tomorrow,
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Set time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        },
    )
}
