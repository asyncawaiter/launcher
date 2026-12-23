package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.IdleShelf
import de.mm20.launcher2.ui.launcher.search.NowMeeting
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.launcher.search.files.RecentFilesSectionedCard
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.now.MeetingRow
import de.mm20.launcher2.ui.launcher.search.results.AlertRow
import kotlinx.coroutines.delay

private val ShelfPillHeight = 36.dp
private val ShelfPillGap = 4.dp
private const val MeetingTickMillis = 20_000L

/**
 * Resolves which zero-query shelf is actually visible, collapsing automatically if its backing
 * data disappeared (e.g., an OTP expired or the last alert was dismissed).
 */
internal fun resolveActiveIdleShelf(
    requested: IdleShelf?,
    hasRecents: Boolean,
    hasNow: Boolean,
    hasOtps: Boolean = false,
    dismissedAuto: Boolean = false,
): IdleShelf? = when (requested) {
    IdleShelf.Recents -> IdleShelf.Recents.takeIf { hasRecents }
    IdleShelf.Now -> IdleShelf.Now.takeIf { hasNow }
    null -> if (hasOtps && hasNow && !dismissedAuto) IdleShelf.Now else null
}

/**
 * Pure summary of what the collapsed Now pill should say, keeping it compact and unmistakable.
 */
internal enum class NowPillTone { Live, Signal }

internal data class NowPillSummary(
    val tone: NowPillTone,
    val liveMeeting: Boolean,
    val meetingMinutes: Int?,
    val otpCount: Int,
)

internal fun summarizeNowPill(
    otpCount: Int,
    meetingStartMillis: Long?,
    nowMillis: Long,
): NowPillSummary? {
    if (otpCount <= 0 && meetingStartMillis == null) return null
    val minutes = meetingStartMillis?.let { ((it - nowMillis + 59_999L) / 60_000L).toInt() }
    val live = minutes != null && minutes <= 0
    return NowPillSummary(
        tone = if (live) NowPillTone.Live else NowPillTone.Signal,
        liveMeeting = live,
        meetingMinutes = minutes,
        otpCount = otpCount,
    )
}

/**
 * The distraction-free zero-query surface for Search (both Cover and Unfolded).
 *
 * Emitted into a bottom-up (`reverseLayout = true`) [LazyColumn]:
 * - Item 0 is the collapsed pill bar resting right above the command deck (above the keyboard),
 *   containing only quiet smoked-glass pills for whatever exists right now (`Recent`, `Now`, `Paste`).
 * - Item 1 sits directly above the pill bar and smoothly expands upward only when the user taps
 *   a pill, keeping the rest of the search canvas completely clear at rest.
 */
internal fun LazyListScope.ZeroQueryIdleShelf(
    expanded: IdleShelf?,
    dismissedAuto: Boolean = false,
    recentFiles: List<RecentMediaItem>,
    otps: List<NotificationAlertItem>,
    meeting: NowMeeting?,
    compact: Boolean,
    viewModel: SearchVM,
    onToggle: (IdleShelf) -> Unit,
    onPaste: (String) -> Unit,
) {
    val hasRecents = recentFiles.isNotEmpty()
    val hasNow = otps.isNotEmpty() || meeting != null
    val activeShelf = resolveActiveIdleShelf(
        requested = expanded,
        hasRecents = hasRecents,
        hasNow = hasNow,
        hasOtps = otps.isNotEmpty(),
        dismissedAuto = dismissedAuto,
    )

    item(key = "idle-shelf-bar", contentType = "idle-shelf-bar") {
        IdleShelfBar(
            activeShelf = activeShelf,
            hasRecents = hasRecents,
            otps = otps,
            meeting = meeting,
            onToggle = onToggle,
            onPaste = onPaste,
        )
    }

    item(key = "idle-shelf-content", contentType = "idle-shelf-content") {
        var lastShown by remember { mutableStateOf(activeShelf) }
        if (activeShelf != null) lastShown = activeShelf

        AnimatedVisibility(
            visible = activeShelf != null,
            enter = fadeIn(tween(150)) + expandVertically(tween(200), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Bottom),
        ) {
            val shelfToRender = activeShelf ?: lastShown ?: return@AnimatedVisibility
            AnimatedContent(
                targetState = shelfToRender,
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
                label = "idle shelf content",
            ) { shelf ->
                when (shelf) {
                    IdleShelf.Recents -> RecentFilesSectionedCard(
                        files = recentFiles,
                        compact = compact,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )

                    IdleShelf.Now -> NowShelfCard(
                        otps = otps,
                        meeting = meeting,
                        viewModel = viewModel,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleShelfBar(
    activeShelf: IdleShelf?,
    hasRecents: Boolean,
    otps: List<NotificationAlertItem>,
    meeting: NowMeeting?,
    onToggle: (IdleShelf) -> Unit,
    onPaste: (String) -> Unit,
) {
    val clipboard = rememberClipboardPeek()
    val hasPaste = clipboard.hasText
    val hasNow = otps.isNotEmpty() || meeting != null
    if (!hasRecents && !hasNow && !hasPaste) return

    val colors = deckColors()
    val haptics = LocalHapticFeedback.current

    val meetingStart = meeting?.let { it.event.startTime ?: it.event.endTime }
    val nowMillis by produceState(System.currentTimeMillis(), meetingStart) {
        if (meetingStart == null) return@produceState
        while (true) {
            delay(MeetingTickMillis)
            value = System.currentTimeMillis()
        }
    }
    val nowSummary = summarizeNowPill(
        otpCount = otps.size,
        meetingStartMillis = meetingStart,
        nowMillis = nowMillis,
    )

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ShelfPillGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasRecents) {
                ShelfTogglePill(
                    label = stringResource(R.string.search_recent_title),
                    expanded = activeShelf == IdleShelf.Recents,
                    colors = colors,
                    leadingIcon = R.drawable.history_24px,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggle(IdleShelf.Recents)
                    },
                )
            }

            if (nowSummary != null) {
                val isNowExpanded = activeShelf == IdleShelf.Now
                val singleOtpCode = otps.singleOrNull()?.otpCode
                val nowLabel = when {
                    nowSummary.otpCount > 0 && nowSummary.meetingMinutes != null ->
                        "${stringResource(R.string.search_now_title)} · ${nowSummary.otpCount + 1}"
                    nowSummary.otpCount == 1 && !isNowExpanded && singleOtpCode != null ->
                        singleOtpCode
                    nowSummary.otpCount == 1 ->
                        stringResource(R.string.search_now_code_pill)
                    nowSummary.otpCount > 1 ->
                        "${stringResource(R.string.search_now_code_pill)} · ${nowSummary.otpCount}"
                    nowSummary.liveMeeting ->
                        stringResource(R.string.search_now_meeting_now)
                    else ->
                        stringResource(R.string.search_now_meeting_in_short, nowSummary.meetingMinutes ?: 0)
                }
                ShelfTogglePill(
                    label = nowLabel,
                    expanded = isNowExpanded,
                    colors = colors,
                    dotColor = if (nowSummary.tone == NowPillTone.Live) colors.live else colors.signal,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggle(IdleShelf.Now)
                    },
                )
            }

            if (hasPaste) {
                ShelfActionPill(
                    icon = R.drawable.content_paste_24px,
                    label = stringResource(R.string.search_deck_paste),
                    colors = colors,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.read()?.let(onPaste)
                    },
                )
            }
        }
    }
}

@Composable
private fun ShelfTogglePill(
    label: String,
    expanded: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
    @DrawableRes leadingIcon: Int? = null,
    dotColor: Color? = null,
) {
    val fill by animateColorAsState(if (expanded) colors.accentTile else Color.Transparent, tween(140), label = "shelf fill")
    val ink by animateColorAsState(if (expanded) colors.content else colors.contentMuted, tween(140), label = "shelf ink")
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, tween(160), label = "shelf chevron")

    Row(
        modifier = Modifier
            .height(ShelfPillHeight)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = expanded }
            .padding(start = 12.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            dotColor != null -> {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(dotColor, CircleShape),
                )
                Spacer(Modifier.width(7.dp))
            }

            leadingIcon != null -> {
                Icon(
                    painter = painterResource(leadingIcon),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = ink,
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            painter = painterResource(R.drawable.keyboard_arrow_up_24px),
            contentDescription = null,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = chevronRotation },
            tint = ink,
        )
    }
}

@Composable
private fun ShelfActionPill(
    @DrawableRes icon: Int,
    label: String,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(ShelfPillHeight)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 11.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = colors.contentMuted,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun NowShelfCard(
    otps: List<NotificationAlertItem>,
    meeting: NowMeeting?,
    viewModel: SearchVM,
    modifier: Modifier = Modifier,
) {
    if (otps.isEmpty() && meeting == null) return
    val context = LocalContext.current
    val colors = deckColors()

    SearchGlassCard(modifier = modifier.fillMaxWidth()) {
        Column {
            otps.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        thickness = 0.5.dp,
                        color = colors.hairline,
                    )
                }
                AlertRow(
                    item = item,
                    highlight = false,
                    onClick = { viewModel.openAlert(context, item) },
                    onDismiss = { viewModel.dismissNotification(item) },
                    onReply = { viewModel.startReply(item) },
                )
            }
            if (meeting != null) {
                if (otps.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        thickness = 0.5.dp,
                        color = colors.hairline,
                    )
                }
                MeetingRow(
                    meeting = meeting,
                    onOpen = { viewModel.launch(context, SearchHit.Item(meeting.event, ResultKind.Event)) },
                    onJoin = { viewModel.joinMeeting(context, meeting) },
                )
            }
        }
    }
}
