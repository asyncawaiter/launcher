package de.mm20.launcher2.ui.launcher.jot

import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.delay

/**
 * Translucent quick-add sheet launched via [JotWorldClockBridge.ACTION_ADD_JOT] (e.g. from
 * Zoneboard when the user dials a world time and taps "Set Jot alarm").
 *
 * Floats cleanly over the calling app, locks in the exact UTC timestamp + source city/timezone,
 * focuses the title field, and saves straight to [JotBoardRepository] with [JotAlarmScheduler].
 */
class JotQuickAddActivity : ComponentActivity() {

    private var requestState = mutableStateOf<JotWorldClockBridge.IncomingJotRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        JotBoardRepository.ensureLoaded(this)
        JotAlarmScheduler.ensureChannels(this)

        val request = JotWorldClockBridge.parseIncomingJotIntent(intent)
        if (request == null) {
            finish()
            return
        }

        if (request.autoSave && !request.text.isNullOrBlank()) {
            commitJot(
                request = request,
                text = request.text,
                tier = request.alertTier,
            )
            return
        }

        requestState.value = request

        setContent {
            val current = requestState.value
            if (current != null) {
                val twentyFourHours = remember { DateFormat.is24HourFormat(this@JotQuickAddActivity) }
                JotQuickAddSheet(
                    request = current,
                    twentyFourHours = twentyFourHours,
                    onCancel = { finish() },
                    onSave = { title, tier ->
                        commitJot(current, title, tier)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val request = JotWorldClockBridge.parseIncomingJotIntent(intent) ?: return
        if (request.autoSave && !request.text.isNullOrBlank()) {
            commitJot(request, request.text, request.alertTier)
            return
        }
        requestState.value = request
    }

    private fun commitJot(
        request: JotWorldClockBridge.IncomingJotRequest,
        text: String,
        tier: JotAlertTier,
    ) {
        val fallbackLabel = request.formattedLabel
            ?: JotWorldClockBridge.formatSourceZoneTag(
                dueAt = request.epochMs,
                sourceCity = request.cityName,
                sourceZoneId = request.zoneId,
                twentyFourHours = DateFormat.is24HourFormat(this),
            )
            ?: "World clock reminder"
        val finalText = text.trim().ifEmpty { fallbackLabel }
        JotBoardRepository.addTask(
            context = this,
            text = finalText,
            bucket = JotBucket.Now,
            dueAt = request.epochMs,
            alertTier = tier,
            sourceCity = request.cityName,
            sourceZoneId = request.zoneId,
        )
        val localTime = JotTimeParser.formatShortTime(
            targetMillis = request.epochMs,
            twentyFourHours = DateFormat.is24HourFormat(this),
        )
        val prefix = if (tier == JotAlertTier.Alarm) "Jot alarm set" else "Jot reminder set"
        val suffix = if (JotTimeParser.isBeyondHomeRollingWindow(request.epochMs)) {
            " · Upcoming"
        } else {
            ""
        }
        Toast.makeText(this, "$prefix · $localTime$suffix", Toast.LENGTH_SHORT).show()
        finish()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JotQuickAddSheet(
    request: JotWorldClockBridge.IncomingJotRequest,
    twentyFourHours: Boolean,
    onCancel: () -> Unit,
    onSave: (text: String, tier: JotAlertTier) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val nowMillis = remember(request.epochMs) { System.currentTimeMillis() }
    val draftState = rememberTextFieldState(initialText = request.text.orEmpty())
    var tier by remember(request.epochMs, request.alertTier) {
        mutableStateOf(
            if (request.alertTier == JotAlertTier.Passive) JotAlertTier.Alarm else request.alertTier
        )
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(request.epochMs) {
        delay(80)
        runCatching { focusRequester.requestFocus() }
    }

    val localTime = remember(request.epochMs, nowMillis, twentyFourHours) {
        JotTimeParser.formatShortTime(
            targetMillis = request.epochMs,
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
        )
    }
    val relativeDue = remember(request.epochMs, nowMillis) {
        JotTimeParser.formatRelativeDue(request.epochMs, nowMillis)
    }
    val worldTag = remember(request.epochMs, request.cityName, request.zoneId, request.formattedLabel, twentyFourHours) {
        JotWorldClockBridge.formatSourceZoneTag(
            dueAt = request.epochMs,
            sourceCity = request.cityName,
            sourceZoneId = request.zoneId,
            twentyFourHours = twentyFourHours,
        ) ?: request.formattedLabel
    }

    val isAlarm = tier == JotAlertTier.Alarm
    val accent = if (isAlarm) JotColors.Alarm else JotColors.Nudge
    val cardShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp)

    fun submit() {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onSave(draftState.text.toString(), tier)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA605070B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCancel,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .clip(cardShape)
                .background(Color(0xFA11141B))
                .border(1.dp, accent.copy(alpha = 0.35f), cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isAlarm) R.drawable.alarm_24px else R.drawable.notifications_24px
                            ),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = localTime,
                            color = JotColors.Ink,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = relativeDue,
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (!worldTag.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.public_20px),
                                contentDescription = null,
                                tint = JotColors.InkMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = worldTag,
                                color = JotColors.InkMuted,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Cancel",
                            onClick = onCancel,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close_20px),
                        contentDescription = "Cancel",
                        tint = JotColors.InkMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x14FFFFFF))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                val inputStyle = TextStyle(
                    color = JotColors.Ink,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (draftState.text.isEmpty()) {
                    Text(
                        text = "Add a note (optional)",
                        style = inputStyle,
                        color = JotColors.InkFaint,
                        fontWeight = FontWeight.Normal,
                    )
                }
                BasicTextField(
                    state = draftState,
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                    textStyle = inputStyle,
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { submit() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                JotChip(
                    label = "Full-screen alarm",
                    icon = R.drawable.alarm_24px,
                    selected = isAlarm,
                    accent = JotColors.Alarm,
                    onClick = { tier = JotAlertTier.Alarm },
                )
                JotChip(
                    label = "Nudge",
                    icon = R.drawable.notifications_24px,
                    selected = !isAlarm,
                    accent = JotColors.Nudge,
                    onClick = { tier = JotAlertTier.Nudge },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x12FFFFFF))
                        .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onCancel)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        color = JotColors.InkMuted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isAlarm) JotColors.Alarm else JotColors.Ink)
                        .clickable(role = Role.Button, onClick = ::submit),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isAlarm) R.drawable.alarm_24px else R.drawable.check_20px
                            ),
                            contentDescription = null,
                            tint = Color(0xFF0B0D12),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isAlarm) "Set Jot Alarm" else "Save to Jots",
                            color = Color(0xFF0B0D12),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
