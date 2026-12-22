package de.mm20.launcher2.ui.launcher.jot

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R

/**
 * Fixed palette for everything JotBoard draws on the wallpaper. The board always sits on a dark
 * smoked glass, so these do not follow the light/dark theme. Sheets and dialogs use the Material
 * theme instead.
 */
internal object JotColors {
    val Glass = Color(0xFF0B0D12).copy(alpha = 0.84f)
    val GlassDim = Color(0xFF0B0D12).copy(alpha = 0.60f)
    val Field = Color(0xFF222732).copy(alpha = 0.94f)
    val FieldHairline = Color.White.copy(alpha = 0.16f)
    val Chip = Color.White.copy(alpha = 0.11f)
    val Hairline = Color.White.copy(alpha = 0.09f)
    val Divider = Color.White.copy(alpha = 0.10f)
    val HairlineFocused = Color.White.copy(alpha = 0.30f)
    val RailLine = Color.White.copy(alpha = 0.24f)
    val RailDotted = Color.White.copy(alpha = 0.36f)
    val EditingHighlight = Color(0xFF7DC8FF).copy(alpha = 0.13f)
    val ActiveRowHighlight = Color.White.copy(alpha = 0.055f)

    val Ink = Color.White
    val InkMuted = Color.White.copy(alpha = 0.70f)
    val InkFaint = Color.White.copy(alpha = 0.50f)
    val CountdownOnPill = Color(0xFF14110A)

    val Alarm = Color(0xFFFF8078)
    val AlarmBadgeBg = Color(0xFFFF6B63).copy(alpha = 0.24f)
    val AlarmBadgeText = Color(0xFFFFAAA4)
    val AlarmBand = Color(0xFFFF6B63).copy(alpha = 0.15f)
    val AlarmHalo = Color(0xFFFF6B63).copy(alpha = 0.24f)

    val Nudge = Color(0xFFFFC56B)
    val NudgeBg = Color(0xFFFFC56B).copy(alpha = 0.22f)
    val NudgeBand = Color(0xFFFFC56B).copy(alpha = 0.12f)
    val NudgeHalo = Color(0xFFFFC56B).copy(alpha = 0.20f)

    val Done = Color(0xFF7BE0A0)
    val Sky = Color(0xFFA5DCFB)
    val WorldBg = Color(0xFF7DD3FC).copy(alpha = 0.13f)
    val Archive = Color(0xFF5A9DF5)

    // Overlay swipe action tray tones
    val SwipePinBg = Color(0xFF5A4727)
    val SwipePinInk = Color(0xFFFFD798)
    val SwipeArchiveBg = Color(0xFF1F3352)
    val SwipeArchiveInk = Color(0xFFB4D3FC)
    val SwipeDeleteBg = Color(0xFF4D2329)
    val SwipeDeleteInk = Color(0xFFFFB0AA)
}

internal object JotShapes {
    private val Outer = 26.dp
    private val Inner = 6.dp

    val Panel = RoundedCornerShape(Outer)
    val InsetField = RoundedCornerShape(20.dp)
    val Card = Panel
    private val Top = RoundedCornerShape(
        topStart = Outer, topEnd = Outer, bottomEnd = Inner, bottomStart = Inner,
    )
    private val Middle = RoundedCornerShape(Inner)
    private val Bottom = RoundedCornerShape(
        topStart = Inner, topEnd = Inner, bottomEnd = Outer, bottomStart = Outer,
    )

    /** Rows of one section read as a single card: only the outer corners are fully rounded. */
    fun grouped(first: Boolean, last: Boolean): Shape = when {
        first && last -> Card
        first -> Top
        last -> Bottom
        else -> Middle
    }
}

/** Keeps text drawn straight onto the wallpaper legible without putting a slab behind it. */
internal val JotWallpaperShadow = Shadow(
    color = Color.Black.copy(alpha = 0.45f),
    offset = Offset(0f, 2f),
    blurRadius = 10f,
)

internal fun Modifier.jotGlass(
    shape: Shape,
    color: Color = JotColors.Glass,
    border: Color = JotColors.Hairline,
): Modifier = this
    .clip(shape)
    .background(color)
    .border(1.dp, border, shape)

internal fun JotAlertTier.tint(): Color = when (this) {
    JotAlertTier.Alarm -> JotColors.Alarm
    JotAlertTier.Nudge -> JotColors.Nudge
    JotAlertTier.Passive -> JotColors.InkMuted
}

@DrawableRes
internal fun JotAlertTier.icon(): Int = when (this) {
    JotAlertTier.Alarm -> R.drawable.alarm_24px
    else -> R.drawable.notifications_24px
}

/** 48dp touch target around a 24dp glyph. */
@Composable
internal fun JotIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = JotColors.InkMuted,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

internal enum class JotChipStyle { Glass, Sheet }

/**
 * A pill that never squeezes or truncates: reserves a 48dp touch target around a 40dp body.
 * Set [fillWidth] when placing inside an equal-width row grid so the label sits centered.
 */
@Composable
internal fun JotChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accent: Color = Color.Unspecified,
    @DrawableRes icon: Int? = null,
    @DrawableRes trailingIcon: Int? = null,
    style: JotChipStyle = JotChipStyle.Glass,
    fillWidth: Boolean = false,
) {
    val container: Color
    val content: Color
    when (style) {
        JotChipStyle.Glass -> {
            val tone = accent.takeOrElse { JotColors.Ink }
            container = if (selected) tone.copy(alpha = 0.18f) else JotColors.Chip
            content = if (selected) tone else JotColors.Ink.copy(alpha = 0.90f)
        }

        JotChipStyle.Sheet -> {
            val scheme = MaterialTheme.colorScheme
            container = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHighest
            content = if (selected) scheme.onSecondaryContainer else scheme.onSurface
        }
    }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (fillWidth) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            space = 6.dp,
            alignment = if (fillWidth) Alignment.CenterHorizontally else Alignment.Start,
        ),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            color = content,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
        if (trailingIcon != null) {
            Icon(
                painter = painterResource(trailingIcon),
                contentDescription = null,
                tint = content.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Fixed 2-row schedule selector so every option is visible at once with zero horizontal scrolling:
 * Row 1: 15 min · 30 min · 1 hour
 * Row 2: Pick time · World time
 */
@Composable
internal fun JotQuickTimeGrid(
    worldClockAvailable: Boolean,
    onSelectPreset: (JotQuickTime) -> Unit,
    onPickTime: () -> Unit,
    onPickWorldTime: () -> Unit,
    modifier: Modifier = Modifier,
    selectedPreset: JotQuickTime? = null,
    selectedAccent: Color = Color.Unspecified,
    style: JotChipStyle = JotChipStyle.Glass,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JotQuickTime.entries.forEach { preset ->
                JotChip(
                    label = preset.label,
                    selected = selectedPreset == preset,
                    accent = selectedAccent,
                    style = style,
                    fillWidth = true,
                    onClick = { onSelectPreset(preset) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JotChip(
                label = "Date & time",
                icon = R.drawable.calendar_today_24px,
                style = style,
                fillWidth = true,
                onClick = onPickTime,
                modifier = Modifier.weight(1f),
            )
            if (worldClockAvailable) {
                JotChip(
                    label = "World time",
                    icon = R.drawable.public_20px,
                    style = style,
                    fillWidth = true,
                    onClick = onPickWorldTime,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Two-line due time readout that never truncates with ellipsis:
 * Line 1: local time + relative countdown (e.g. "Tmrw 5:51 a.m. · in 13h 18m")
 * Line 2 (only when picked from a different time zone): globe icon + source city time
 */
@Composable
internal fun JotDueLines(
    localSummary: String,
    worldTag: String?,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = localSummary,
            color = primaryColor,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        if (!worldTag.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.public_20px),
                    contentDescription = null,
                    tint = secondaryColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = worldTag,
                    color = secondaryColor,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Immutable
internal data class JotSegment(
    val label: String,
    val selectedContainer: Color,
    val selectedContent: Color,
)

/** Equal-width segmented control for sheets. Meant for two or three short labels. */
@Composable
internal fun JotSegmented(
    segments: List<JotSegment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHighest)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        segments.forEachIndexed { index, segment ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) segment.selectedContainer else Color.Transparent)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = segment.label,
                    color = if (selected) segment.selectedContent else scheme.onSurfaceVariant,
                    fontSize = if (segments.size >= 3) 13.sp else 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
