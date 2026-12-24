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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet

/**
 * Everything about one jot on a sheet that opens at its full height: title, note, checklist,
 * schedule and list. Follows the Material theme like the launcher's other sheets. Closing it in
 * any way saves.
 *
 * @param onCommit writes the difference between two versions of the jot, see [mergeJotEdit].
 */
@Composable
internal fun JotEditSheet(
    draft: JotEditDraft?,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onCommit: (base: JotTask, edited: JotTask) -> JotTask?,
    onDelete: (JotTask) -> Unit,
    onPreviewAlarm: (JotTask) -> Unit,
    onArchive: (JotTask) -> Unit,
) {
    DismissableBottomSheet(
        state = draft,
        expanded = { it != null },
        onDismissRequest = onDismiss,
        skipPartiallyExpanded = true,
        containerColor = jotSheetContainerColor(),
    ) { current ->
        current ?: return@DismissableBottomSheet
        JotEditor(
            draft = current,
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
            onDismiss = onDismiss,
            onCommit = onCommit,
            onDelete = onDelete,
            onPreviewAlarm = onPreviewAlarm,
            onArchive = onArchive,
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

/**
 * The same editor for the Unfolded board: sits inside a dark glass panel on the opposite page, so
 * the jot being edited stays highlighted and visible on the facing one. It grows with the note up
 * to the full height of the page.
 */
@Composable
internal fun JotEditInlinePane(
    draft: JotEditDraft,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onCommit: (base: JotTask, edited: JotTask) -> JotTask?,
    onDelete: (JotTask) -> Unit,
    onPreviewAlarm: (JotTask) -> Unit,
    onArchive: (JotTask) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnFocusChanged by rememberUpdatedState(onFocusChanged)
    DisposableEffect(Unit) {
        onDispose { currentOnFocusChanged(false) }
    }
    JotEditor(
        draft = draft,
        nowMillis = nowMillis,
        twentyFourHours = twentyFourHours,
        onDismiss = onDismiss,
        onCommit = onCommit,
        onDelete = onDelete,
        onPreviewAlarm = onPreviewAlarm,
        onArchive = onArchive,
        glass = true,
        modifier = modifier
            .jotGlass(JotShapes.Panel)
            .onFocusChanged { currentOnFocusChanged(it.hasFocus) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JotEditor(
    draft: JotEditDraft,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onCommit: (base: JotTask, edited: JotTask) -> JotTask?,
    onDelete: (JotTask) -> Unit,
    onPreviewAlarm: (JotTask) -> Unit,
    onArchive: (JotTask) -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val currentOnCommit by rememberUpdatedState(onCommit)
    var scheduling by remember(draft) { mutableStateOf(false) }

    // Nothing typed is ever lost: leaving the editor saves, and so does leaving the launcher.
    DisposableEffect(draft) {
        onDispose { draft.commit(currentOnCommit) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { draft.commit(currentOnCommit) }

    // With the keyboard gone the note is being read, which is when its links can be tapped.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeWasVisible && !imeVisible) focusManager.clearFocus()
        imeWasVisible = imeVisible
    }

    val worldClockAvailable = remember(context) { JotWorldClockBridge.isZoneboardPickerAvailable(context) }
    val worldTimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        JotWorldClockBridge.parsePickTimeResult(result.data)?.let(draft::remindAt)
    }

    JotSheetTheme(forceBoardPalette = glass) {
        val scheme = MaterialTheme.colorScheme

        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = if (glass) 6.dp else 0.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val schedule = draft.schedule
                val scheduleTint = when {
                    schedule == null -> scheme.onSurfaceVariant
                    draft.tier == JotAlertTier.Alarm -> scheme.onErrorContainer
                    draft.tier == JotAlertTier.Nudge -> scheme.onTertiaryContainer
                    else -> scheme.primary
                }
                val scheduleBg = when {
                    schedule == null -> scheme.surfaceContainerHighest
                    draft.tier == JotAlertTier.Alarm -> scheme.errorContainer
                    draft.tier == JotAlertTier.Nudge -> scheme.tertiaryContainer
                    else -> scheme.surfaceContainerHighest
                }
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheduleBg)
                            .clickable(role = Role.Button, onClick = { scheduling = true })
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.calendar_today_24px),
                            contentDescription = null,
                            tint = scheduleTint,
                            modifier = Modifier.size(15.dp),
                        )
                        // Wraps cleanly when a duration needs two lines.
                        Text(
                            text = if (schedule == null) {
                                "Date & reminder"
                            } else {
                                JotScheduleLabels.whenLabel(schedule, nowMillis, twentyFourHours)
                            },
                            color = scheduleTint,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                JotIconButton(
                    icon = R.drawable.keep_24px,
                    contentDescription = if (draft.pinned) "Unpin" else "Pin to top",
                    tint = if (draft.pinned) scheme.primary else scheme.onSurfaceVariant,
                    buttonSize = 36.dp,
                    iconSize = 18.dp,
                    onClick = { draft.pinned = !draft.pinned },
                )
                JotIconButton(
                    icon = R.drawable.close_20px,
                    contentDescription = "Save and close",
                    tint = scheme.onSurfaceVariant,
                    buttonSize = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                JotScheduleFacts(draft, nowMillis, twentyFourHours, Modifier.padding(horizontal = 2.dp))
                JotLinkTextField(
                    state = draft.title,
                    placeholder = "Title",
                    style = TextStyle(
                        color = scheme.onSurface,
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                JotLinkTextField(
                    state = draft.note,
                    placeholder = "Note",
                    style = TextStyle(
                        color = scheme.onSurface,
                        fontSize = 13.5.sp,
                        lineHeight = 18.5.sp,
                    ),
                    modifier = Modifier.padding(horizontal = 2.dp),
                    // Compact tap target at rest; grows naturally with multi-line notes.
                    fieldModifier = Modifier.heightIn(min = if (draft.items.isEmpty()) 38.dp else 24.dp),
                )
                JotChecklistEditor(
                    draft = draft,
                    trailingAction = if (draft.items.isNotEmpty() || draft.note.text.isNotBlank()) {
                        {
                            val toNote = draft.items.isNotEmpty()
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) {
                                        focusManager.clearFocus()
                                        if (toNote) draft.checklistToNote() else draft.noteToChecklist()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (toNote) R.drawable.notes_24px else R.drawable.checklist_24px
                                    ),
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (toNote) "To note" else "To checklist",
                                    color = scheme.primary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    } else {
                        null
                    },
                )

                HorizontalDivider(thickness = 0.75.dp, color = scheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Reminder",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    onPreviewAlarm(draft.edited().copy(alertTier = JotAlertTier.Alarm))
                                }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.alarm_24px),
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Preview alarm",
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = scheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    JotSegmented(
                        segments = listOf(
                            JotSegment("Off", scheme.secondaryContainer, scheme.onSecondaryContainer),
                            JotSegment("Nudge", scheme.tertiaryContainer, scheme.onTertiaryContainer),
                            JotSegment("Alarm", scheme.errorContainer, scheme.onErrorContainer),
                        ),
                        selectedIndex = when {
                            draft.schedule == null || draft.tier == JotAlertTier.Passive -> 0
                            draft.tier == JotAlertTier.Nudge -> 1
                            else -> 2
                        },
                        onSelect = { index ->
                            val next = draft.schedule ?: JotSchedule(System.currentTimeMillis() + 60 * 60_000L)
                            draft.schedule(next.takeIf { index > 0 }, alarm = index == 2)
                        },
                    )
                    // "In 15 minutes" would shift a whole series; those are changed in the scheduler.
                    if (draft.schedule?.repeat == null) {
                        JotQuickTimeGrid(
                            worldClockAvailable = worldClockAvailable,
                            style = JotChipStyle.Sheet,
                            onSelectPreset = { draft.remindAt(it.draftTime().resolve(System.currentTimeMillis()).dueAt) },
                            onPickTime = { scheduling = true },
                            onPickWorldTime = {
                                runCatching {
                                    worldTimeLauncher.launch(
                                        JotWorldClockBridge.buildPickTimeIntent(
                                            initialEpochMs = draft.schedule?.dueAt,
                                            initialZoneId = draft.schedule?.sourceZoneId,
                                            promptText = draft.edited().text,
                                        )
                                    )
                                }
                            },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "List",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariant,
                    )
                    JotSegmented(
                        segments = JotBucket.entries.map {
                            JotSegment(it.name, scheme.secondaryContainer, scheme.onSecondaryContainer)
                        },
                        selectedIndex = draft.bucket.ordinal,
                        onSelect = { draft.bucket = JotBucket.entries[it] },
                    )
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = scheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                JotIconButton(
                    icon = R.drawable.delete_24px,
                    contentDescription = "Delete",
                    tint = scheme.error,
                    buttonSize = 36.dp,
                    iconSize = 18.dp,
                    onClick = {
                        // Saved first, so that Undo brings back what was just typed as well.
                        draft.commit(onCommit)
                        draft.isSettled = true
                        onDelete(draft.base)
                    },
                )
                if (!draft.isArchived) {
                    JotIconButton(
                        icon = R.drawable.archive_24px,
                        contentDescription = "Archive",
                        tint = scheme.onSurfaceVariant,
                        buttonSize = 36.dp,
                        iconSize = 18.dp,
                        onClick = {
                            draft.commit(onCommit)
                            draft.isSettled = true
                            onArchive(draft.base)
                        },
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.height(34.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "Done",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    // Outside the glass theme: a dialog brings its own opaque surface.
    if (scheduling) {
        JotScheduleDialog(
            initial = draft.schedule,
            initialAlarm = draft.tier == JotAlertTier.Alarm,
            promptText = draft.edited().text,
            twentyFourHours = twentyFourHours,
            onDismiss = { scheduling = false },
            onConfirm = { schedule, alarm ->
                scheduling = false
                draft.schedule(schedule, alarm)
            },
        )
    }
}

/** What the date button leaves out: how long until then, repeats, early reminder, zone, snooze. */
@Composable
private fun JotScheduleFacts(
    draft: JotEditDraft,
    nowMillis: Long,
    twentyFourHours: Boolean,
    modifier: Modifier = Modifier,
) {
    val schedule = draft.schedule ?: return
    val snoozed = draft.snoozedUntil?.takeIf { it > nowMillis && schedule == draft.base.schedule }
    JotDueLines(
        localSummary = listOfNotNull(
            JotScheduleLabels.relative(schedule, nowMillis),
            schedule.repeat?.let(JotScheduleLabels::repeat),
            schedule.remindBeforeMinutes.takeIf { it > 0 }?.let { JotScheduleLabels.lead(it, schedule.allDay) },
            snoozed?.let { "Snoozed to " + JotTimeParser.formatShortTime(it, nowMillis, twentyFourHours = twentyFourHours) },
        ).joinToString(" · "),
        worldTag = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = schedule.dueAt,
            sourceCity = schedule.sourceCity,
            sourceZoneId = schedule.sourceZoneId,
            twentyFourHours = twentyFourHours,
        ),
        primaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
        secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

