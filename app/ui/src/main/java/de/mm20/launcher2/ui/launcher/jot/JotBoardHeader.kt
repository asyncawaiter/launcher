package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Time and date set straight onto the wallpaper. The only chrome is the next-reminder pill,
 * which exists only while something is armed, and the overflow menu.
 *
 * @param large roomier type for the unfolded screen.
 */
@Composable
internal fun JotBoardHeader(
    nowMillis: Long,
    twentyFourHours: Boolean,
    large: Boolean,
    nextAlert: JotTask?,
    completedCount: Int,
    upcomingCount: Int = 0,
    archivedCount: Int,
    showDone: Boolean,
    showClock: Boolean = true,
    onToggleShowClock: ((Boolean) -> Unit)? = null,
    onOpenClockApp: () -> Unit,
    onOpenNextAlert: () -> Unit,
    onOpenUpcoming: (() -> Unit)? = null,
    onOpenArchive: () -> Unit,
    onToggleShowDone: () -> Unit,
    onClearDone: () -> Unit,
    onSwitchToClassicClock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (timeText, dateText) = remember(nowMillis, twentyFourHours, large) {
        val now = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
        val locale = Locale.getDefault()
        val time = DateTimeFormatter.ofPattern(if (twentyFourHours) "HH:mm" else "h:mm", locale)
        // The cover screen has to share this line with the reminder pill and the menu.
        val date = DateTimeFormatter.ofPattern(if (large) "EEEE, MMM d" else "EEE, MMM d", locale)
        now.format(time) to now.format(date)
    }
    val onWallpaper = LocalTextStyle.current.copy(shadow = JotWallpaperShadow)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Weighted, so the pill and the menu are measured first and always keep their size.
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open clock",
                        onClick = onOpenClockApp,
                    )
                    .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            ) {
                Text(
                    text = timeText,
                    color = JotColors.Ink,
                    fontSize = if (large) 56.sp else 44.sp,
                    lineHeight = if (large) 60.sp else 48.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = (-1).sp,
                    maxLines = 1,
                    softWrap = false,
                    style = onWallpaper,
                )
                Text(
                    text = dateText,
                    color = JotColors.Ink.copy(alpha = 0.90f),
                    fontSize = if (large) 16.sp else 15.sp,
                    fontWeight = FontWeight.Medium,
                    style = onWallpaper,
                )
            }
        }

        Row(
            modifier = Modifier.padding(top = if (large) 6.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dueAt = nextAlert?.dueAt
            if (nextAlert != null && dueAt != null) {
                val label = remember(nextAlert, nowMillis, twentyFourHours) {
                    if (nextAlert.allDay) {
                        JotTimeParser.formatDay(dueAt, nowMillis)
                    } else {
                        JotTimeParser.formatShortTime(dueAt, nowMillis, twentyFourHours = twentyFourHours)
                    }
                }
                NextAlertPill(
                    label = label,
                    tier = nextAlert.alertTier,
                    onClick = onOpenNextAlert,
                )
            }
            JotBoardMenu(
                completedCount = completedCount,
                upcomingCount = upcomingCount,
                archivedCount = archivedCount,
                showDone = showDone,
                showClock = showClock,
                onToggleShowClock = onToggleShowClock,
                onOpenUpcoming = onOpenUpcoming,
                onOpenArchive = onOpenArchive,
                onToggleShowDone = onToggleShowDone,
                onClearDone = onClearDone,
                onOpenClockApp = onOpenClockApp,
                onSwitchToClassicClock = onSwitchToClassicClock,
            )
        }
    }
}

@Composable
private fun NextAlertPill(
    label: String,
    tier: JotAlertTier,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(32.dp)
            .jotGlass(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Open next reminder", onClick = onClick)
            .padding(start = 9.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            painter = painterResource(tier.icon()),
            contentDescription = null,
            tint = tier.tint(),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = JotColors.Ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun JotBoardMenu(
    completedCount: Int,
    upcomingCount: Int = 0,
    archivedCount: Int,
    showDone: Boolean,
    showClock: Boolean = false,
    onToggleShowClock: ((Boolean) -> Unit)? = null,
    onOpenUpcoming: (() -> Unit)? = null,
    onOpenArchive: () -> Unit,
    onToggleShowDone: () -> Unit,
    onClearDone: () -> Unit,
    onOpenClockApp: () -> Unit,
    onSwitchToClassicClock: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        JotIconButton(
            icon = R.drawable.more_vert_24px,
            contentDescription = "Jot board options",
            tint = JotColors.Ink.copy(alpha = 0.78f),
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (upcomingCount > 0 && onOpenUpcoming != null) {
                DropdownMenuItem(
                    text = { Text("Upcoming ($upcomingCount)") },
                    onClick = {
                        expanded = false
                        onOpenUpcoming()
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(if (archivedCount > 0) "Archive ($archivedCount)" else "Archive")
                },
                onClick = {
                    expanded = false
                    onOpenArchive()
                },
            )
            if (completedCount > 0) {
                DropdownMenuItem(
                    text = { Text(if (showDone) "Hide done" else "Show done ($completedCount)") },
                    onClick = {
                        expanded = false
                        onToggleShowDone()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Clear done") },
                    onClick = {
                        expanded = false
                        onClearDone()
                    },
                )
            }
            if (onToggleShowClock != null) {
                DropdownMenuItem(
                    text = { Text(if (showClock) "Hide clock" else "Show clock") },
                    onClick = {
                        expanded = false
                        onToggleShowClock(!showClock)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Open Clock & Alarms") },
                onClick = {
                    expanded = false
                    onOpenClockApp()
                },
            )
            DropdownMenuItem(
                text = { Text("Hide JotBoard") },
                onClick = {
                    expanded = false
                    onSwitchToClassicClock()
                },
            )
        }
    }
}

/**
 * Shown only while an armed nudge or alarm cannot actually fire. One line, one action; the
 * action walks through whichever permission is missing first.
 */
@Composable
internal fun JotPermissionBanner(
    label: String,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .jotGlass(JotShapes.Card, border = JotColors.Nudge.copy(alpha = 0.35f))
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.warning_20px),
            contentDescription = null,
            tint = JotColors.Nudge,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = JotColors.Ink,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(JotColors.Nudge)
                .clickable(role = Role.Button, onClick = onAllow)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Allow",
                color = JotColors.Glass.copy(alpha = 1f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
