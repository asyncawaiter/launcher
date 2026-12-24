package de.mm20.launcher2.ui.launcher.jot

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R

/**
 * The board's one input, anchored at the bottom edge of the board, directly above the dock and
 * therefore directly above the keyboard once it opens.
 *
 * At rest it is a single quiet line. With focus or a draft it grows a strip of schedule chips
 * below the text. Times typed into the text ("in 2h", "8am !!", "tomorrow 9am") show up live as
 * the first chip; tapping that chip drops the time again.
 *
 * @param nowMillis the current time, quantized to the minute. Used for the live preview only;
 * the time that is saved is resolved against the real clock at the moment of saving.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JotCaptureBar(
    nowMillis: Long,
    twentyFourHours: Boolean,
    onAdd: (
        text: String,
        bucket: JotBucket,
        schedule: JotSchedule?,
        tier: JotAlertTier,
    ) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    inset: Boolean = false,
    trailingIdleAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Saved across activity recreation, so folding or unfolding mid-thought keeps the draft.
    val draftState = rememberTextFieldState()
    val draft = draftState.text.toString()
    var focused by remember { mutableStateOf(false) }
    // A time chosen with a chip. Wins over whatever the text says.
    var manualTime by remember { mutableStateOf<JotDraftTime?>(null) }
    var manualBucket by remember { mutableStateOf<JotBucket?>(null) }
    // null follows the text ("!!" or "alarm" arm a full alarm), otherwise the explicit choice.
    var alarmChoice by remember { mutableStateOf<Boolean?>(null) }
    // The time found in the text was dismissed; stays so until the draft is emptied.
    var parsedTimeDismissed by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val worldClockAvailable = remember(context) {
        JotWorldClockBridge.isZoneboardPickerAvailable(context)
    }
    val worldTimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = JotWorldClockBridge.parsePickTimeResult(result.data) ?: return@rememberLauncherForActivityResult
        parsedTimeDismissed = false
        manualTime = JotDraftTime.At(
            JotSchedule(picked.epochMs, sourceCity = picked.cityName, sourceZoneId = picked.zoneId)
        )
        manualBucket = null
        if (alarmChoice == null) alarmChoice = true
    }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val currentOnFocusChanged by rememberUpdatedState(onFocusChanged)

    BackHandler(enabled = focused) {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    // Swiping the keyboard away should also put the board back to rest, not leave a focused
    // field floating above the dock.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            imeWasVisible = false
            if (focused) focusManager.clearFocus()
        }
    }

    DisposableEffect(Unit) {
        onDispose { currentOnFocusChanged(false) }
    }

    val parsed = remember(draft, nowMillis) { JotTimeParser.parse(draft, nowMillis) }
    val manual = manualTime
    val preview: JotSchedule? = when {
        manual != null -> manual.resolve(nowMillis)
        parsedTimeDismissed -> null
        else -> parsed.dueAt?.let { JotSchedule(it) }
    }
    val isAlarm = preview != null &&
        (alarmChoice ?: (parsed.suggestedTier == JotAlertTier.Alarm))
    val previewTier = when {
        preview == null -> JotAlertTier.Passive
        isAlarm -> JotAlertTier.Alarm
        else -> JotAlertTier.Nudge
    }

    // An emptied draft forgets that a typed time was dismissed.
    LaunchedEffect(draft.isBlank()) {
        if (draft.isBlank()) parsedTimeDismissed = false
    }

    fun reset() {
        draftState.clearText()
        manualTime = null
        manualBucket = null
        alarmChoice = null
        parsedTimeDismissed = false
    }

    fun submit() {
        val now = System.currentTimeMillis()
        // Straight from the field, not from the last composition.
        val raw = draftState.text.toString()
        val fresh = JotTimeParser.parse(raw, now)
        val useTextTime = manual == null && !parsedTimeDismissed
        // Only strip the time phrase out of the text when that phrase is what sets the time.
        val text = (if (useTextTime) fresh.cleanText else raw).trim()
        if (text.isEmpty()) return
        val schedule = when {
            manual != null -> manual.resolve(now)
            parsedTimeDismissed -> null
            else -> fresh.dueAt?.let { JotSchedule(it) }
        }
        val tier = when {
            schedule == null -> JotAlertTier.Passive
            alarmChoice ?: (fresh.suggestedTier == JotAlertTier.Alarm) -> JotAlertTier.Alarm
            else -> JotAlertTier.Nudge
        }
        onAdd(
            text,
            manualBucket ?: fresh.suggestedBucket,
            schedule,
            tier,
        )
        reset()
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun dismissTime() {
        parsedTimeDismissed = parsed.dueAt != null
        manualTime = null
        manualBucket = null
        alarmChoice = null
    }

    val expanded = focused || draft.isNotBlank() || manual != null
    val textStyle = LocalTextStyle.current.merge(
        TextStyle(
            color = JotColors.Ink,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
        )
    )

    val barShape = if (inset) JotShapes.InsetField else JotShapes.Panel
    Column(
        modifier = modifier
            .fillMaxWidth()
            .jotGlass(
                shape = barShape,
                color = if (inset || expanded) JotColors.Field else JotColors.Glass,
                border = when {
                    isAlarm -> JotColors.Alarm.copy(alpha = 0.55f)
                    focused -> JotColors.HairlineFocused
                    inset -> JotColors.FieldHairline
                    else -> JotColors.Hairline
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "New jot",
                ) {
                    focusRequester.requestFocus()
                    keyboard?.show()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.add_24px),
                contentDescription = null,
                tint = if (focused) JotColors.Ink else JotColors.InkMuted,
                modifier = Modifier
                    .padding(start = 14.dp, end = 10.dp)
                    .size(19.dp),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "New jot",
                        style = textStyle,
                        color = JotColors.InkMuted,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                BasicTextField(
                    state = draftState,
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                    textStyle = textStyle,
                    cursorBrush = SolidColor(JotColors.Ink),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { submit() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            focused = it.isFocused
                            currentOnFocusChanged(it.isFocused)
                        },
                )
            }
            if (draft.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (isAlarm) "Add jot with alarm" else "Add jot",
                        ) { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(if (isAlarm) JotColors.Alarm else JotColors.Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.north_20px),
                            contentDescription = null,
                            tint = Color(0xFF0B0D12),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else if (trailingIdleAction != null) {
                trailingIdleAction()
            }
            Box(Modifier.size(width = 4.dp, height = 1.dp))
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(160)) + fadeIn(tween(120)),
            exit = shrinkVertically(tween(130)) + fadeOut(tween(90)),
        ) {
            val selectedPreset = remember(manual) {
                JotQuickTime.entries.firstOrNull { it.draftTime() == manual }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (preview != null) {
                    val localSummary = remember(preview, nowMillis, twentyFourHours) {
                        JotScheduleLabels.summary(preview, nowMillis, twentyFourHours)
                    }
                    val worldTag = remember(preview, twentyFourHours) {
                        JotWorldClockBridge.formatSourceZoneTag(
                            dueAt = preview.dueAt,
                            sourceCity = preview.sourceCity,
                            sourceZoneId = preview.sourceZoneId,
                            twentyFourHours = twentyFourHours,
                        )
                    }
                    val tierTint = previewTier.tint()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(tierTint.copy(alpha = 0.18f))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Clear reminder time",
                                    onClick = { dismissTime() },
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(previewTier.icon()),
                                contentDescription = null,
                                tint = tierTint,
                                modifier = Modifier.size(15.dp),
                            )
                            JotDueLines(
                                localSummary = localSummary,
                                worldTag = worldTag,
                                primaryColor = tierTint,
                                secondaryColor = tierTint.copy(alpha = 0.80f),
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                painter = painterResource(R.drawable.close_20px),
                                contentDescription = null,
                                tint = tierTint.copy(alpha = 0.75f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        JotChip(
                            label = "Alarm",
                            icon = R.drawable.alarm_24px,
                            selected = isAlarm,
                            accent = JotColors.Alarm,
                            onClick = { alarmChoice = !isAlarm },
                        )
                    }
                }

                JotQuickTimeGrid(
                    worldClockAvailable = worldClockAvailable,
                    selectedPreset = selectedPreset,
                    selectedAccent = previewTier.tint(),
                    onSelectPreset = { preset ->
                        parsedTimeDismissed = false
                        manualTime = preset.draftTime()
                        manualBucket = preset.bucket
                    },
                    onPickTime = { showTimePicker = true },
                    onPickWorldTime = {
                        worldTimeLauncher.launch(
                            JotWorldClockBridge.buildPickTimeIntent(
                                initialEpochMs = preview?.dueAt,
                                initialZoneId = preview?.sourceZoneId,
                                promptText = draft,
                            )
                        )
                    },
                )
            }
        }
    }

    if (showTimePicker) {
        JotScheduleDialog(
            initial = preview,
            initialAlarm = isAlarm,
            promptText = draft,
            twentyFourHours = twentyFourHours,
            onDismiss = { showTimePicker = false },
            onConfirm = { picked, alarm ->
                showTimePicker = false
                if (picked == null) {
                    dismissTime()
                } else {
                    parsedTimeDismissed = false
                    manualTime = JotDraftTime.At(picked)
                    manualBucket = null
                    alarmChoice = alarm
                }
            },
        )
    }
}
