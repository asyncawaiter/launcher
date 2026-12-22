package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.JotSaved
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget

private val IdleChipShape = RoundedCornerShape(10.dp)
private val IdleChipHeight = 30.dp
private val Gap = 6.dp
private val UnfoldedLogoSlot = 44.dp

/** What the composer tray is showing. It changes content, never height. */
private enum class TrayMode { Saved, Notice, Targets }

/**
 * One line that takes the tray over for a moment.
 *
 * @param actionLabel what can still be done about it, with its label.
 */
internal class StripNotice(
    val text: String,
    @DrawableRes val icon: Int,
    val actionLabel: String? = null,
    val onAction: () -> Unit = {},
)

/**
 * Tier 3 of the B+ Composer slab: the darker launch tray housing bare colored brand logos
 * (Gemini · Claude · Maps · YouTube · Play · Google rightmost).
 *
 * - On Cover it forms the lower `42dp` band of the unified slab, sharing width evenly (~63dp each).
 * - On Unfolded it forms the trailing band of the single `52dp` slab, separated from the field by
 *   a hairline.
 * - Temporarily crossfades to an inline Saved/Undo or Notice/Cancel bar without changing slab height.
 */
@Composable
internal fun DeckComposerTray(
    saved: JotSaved?,
    targets: List<DispatchTarget>,
    colors: DeckColors,
    isUnfolded: Boolean,
    onDispatch: (DispatchTarget) -> Unit,
    onUndoJot: () -> Unit,
    modifier: Modifier = Modifier,
    notice: StripNotice? = null,
) {
    val mode = when {
        saved != null -> TrayMode.Saved
        notice != null -> TrayMode.Notice
        else -> TrayMode.Targets
    }

    val googleTarget = targets.firstOrNull { it == DispatchTarget.Google }
    val orderedTargets = if (googleTarget != null) {
        targets.filterNot { it == DispatchTarget.Google } + googleTarget
    } else {
        targets
    }

    val trayModifier = if (isUnfolded) {
        modifier
            .fillMaxHeight()
            .background(colors.composerTray)
    } else {
        modifier
            .fillMaxWidth()
            .height(CoverTrayHeight)
            .background(colors.composerTray)
    }

    AnimatedContent(
        targetState = mode,
        modifier = trayModifier,
        transitionSpec = { fadeIn(tween(90)) togetherWith fadeOut(tween(70)) },
        label = "composer tray",
    ) { current ->
        when (current) {
            TrayMode.Saved -> Row(
                modifier = Modifier
                    .then(if (isUnfolded) Modifier.widthIn(min = 240.dp, max = 340.dp) else Modifier.fillMaxWidth())
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SavedRow(saved = saved, colors = colors, onUndo = onUndoJot)
            }

            TrayMode.Notice -> Row(
                modifier = Modifier
                    .then(if (isUnfolded) Modifier.widthIn(min = 220.dp, max = 340.dp) else Modifier.fillMaxWidth())
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NoticeRow(notice = notice, colors = colors)
            }

            TrayMode.Targets -> if (isUnfolded) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    orderedTargets.forEach { target ->
                        ComposerLaunchLogo(
                            target = target,
                            colors = colors,
                            onClick = { onDispatch(target) },
                            modifier = Modifier.width(UnfoldedLogoSlot),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    orderedTargets.forEach { target ->
                        ComposerLaunchLogo(
                            target = target,
                            colors = colors,
                            onClick = { onDispatch(target) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Paste, as a quiet glass pill at the top of the results while nothing is typed, taking no room at
 * all when the clipboard has no pasteable text.
 */
@Composable
internal fun DeckIdleChips(
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = rememberClipboardPeek()
    if (!clipboard.hasText) return
    val colors = deckColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(IdleChipHeight)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StripChip(
            icon = R.drawable.content_paste_24px,
            label = stringResource(R.string.search_deck_paste),
            colors = colors,
            shape = IdleChipShape,
            compact = true,
            onClick = { clipboard.read()?.let(onInsert) },
        )
    }
}

/** The zero-query Paste chip as the first row of the results. */
fun LazyListScope.DeckIdleChipsItem(
    onInsert: (String) -> Unit,
) {
    item(key = "idle-chips", contentType = "idle-chips") {
        DeckIdleChips(onInsert = onInsert)
    }
}

@Composable
private fun RowScope.NoticeRow(
    notice: StripNotice?,
    colors: DeckColors,
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notice != null) {
            Icon(
                painter = painterResource(notice.icon),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = colors.content,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = notice.text,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val action = notice?.actionLabel
    if (action != null) {
        StripChip(
            icon = R.drawable.close_20px,
            label = action,
            colors = colors,
            shape = DeckKeyShape,
            compact = true,
            onClick = notice.onAction,
        )
    }
}

@Composable
private fun RowScope.SavedRow(
    saved: JotSaved?,
    colors: DeckColors,
    onUndo: () -> Unit,
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.check_circle_20px),
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = colors.live,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = stringResource(R.string.search_deck_jot_saved),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.content,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = listOfNotNull(saved?.task?.text, saved?.timeLabel).joinToString("  ·  "),
            modifier = Modifier.weight(1f),
            fontSize = 12.5.sp,
            color = colors.contentMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    StripChip(
        icon = R.drawable.undo_24px,
        label = stringResource(R.string.action_undo),
        colors = colors,
        shape = DeckKeyShape,
        compact = true,
        onClick = onUndo,
    )
}

@Composable
private fun StripChip(
    @DrawableRes icon: Int,
    label: String,
    colors: DeckColors,
    shape: Shape,
    onClick: () -> Unit,
    contentDescription: String? = null,
    solid: Boolean = false,
    prominent: Boolean = false,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    val restFill = if (prominent) colors.accentTile else colors.tile
    val restRim = if (prominent) colors.accentBorder else colors.tileBorder
    val restGlyph = if (prominent) colors.accent else colors.contentMuted
    val fill by animateColorAsState(if (solid) colors.cta else restFill, tween(140), label = "chip fill")
    val rim by animateColorAsState(if (solid) Color.Transparent else restRim, tween(140), label = "chip rim")
    val ink by animateColorAsState(if (solid) colors.onCta else colors.content, tween(140), label = "chip ink")
    val glyph by animateColorAsState(if (solid) colors.onCta else restGlyph, tween(140), label = "chip glyph")
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(shape)
            .background(fill)
            .border(BorderStroke(if (prominent) 0.75.dp else 0.5.dp, rim), shape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = contentDescription ?: label, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f)
            .padding(start = if (compact) 9.dp else 11.dp, end = if (compact) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(if (compact) 14.dp else 18.dp),
            tint = glyph,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = if (compact) 12.5.sp else 13.5.sp,
            fontWeight = if (solid) FontWeight.Bold else FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}
