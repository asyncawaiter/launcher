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

/** What the strip is showing. It changes content, never height. */
private enum class StripMode { Saved, Notice, Typing }

/**
 * One line that takes the strip over for a moment.
 *
 * @param action what can still be done about it, with its label.
 */
internal class StripNotice(
    val text: String,
    @DrawableRes val icon: Int,
    val actionLabel: String? = null,
    val onAction: () -> Unit = {},
)

/**
 * The middle row of the Search deck, always visible between the lenses and the field: the launch
 * keys, one key of smoked glass for every AI and web target, and the Jot pill at the trailing end,
 * cut the same as the keys.
 *
 * - Right after a jot is saved, the row is a confirmation with Undo;
 * - while a reply is being written, or right after something was sent, one line saying so;
 * - otherwise the keys and Jot. Tapping a key with text dispatches the query; with an empty field
 *   it opens the target app. Jot is white glass at rest and saves what is typed, and is a solid
 *   white pill while there is something to save.
 *
 * Whatever it shows, the row is [DeckKeyHeight] tall, so nothing under or over it ever moves.
 *
 * @param labelFor the name to show beside a target's icon, or null for the icon alone.
 */
@Composable
internal fun DeckActionStrip(
    query: String,
    saved: JotSaved?,
    targets: List<DispatchTarget>,
    colors: DeckColors,
    labelFor: (DispatchTarget) -> String?,
    onDispatch: (DispatchTarget) -> Unit,
    onSaveJot: () -> Unit,
    onUndoJot: () -> Unit,
    modifier: Modifier = Modifier,
    notice: StripNotice? = null,
) {
    val hasQuery = query.isNotBlank()
    val mode = when {
        saved != null -> StripMode.Saved
        notice != null -> StripMode.Notice
        else -> StripMode.Typing
    }

    AnimatedContent(
        targetState = mode,
        modifier = modifier
            .fillMaxWidth()
            .height(DeckKeyHeight),
        transitionSpec = { fadeIn(tween(90)) togetherWith fadeOut(tween(70)) },
        label = "deck action strip",
    ) { current ->
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(Gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (current) {
                StripMode.Saved -> SavedRow(saved = saved, colors = colors, onUndo = onUndoJot)

                StripMode.Notice -> NoticeRow(notice = notice, colors = colors)

                StripMode.Typing -> {
                    val googleTarget = targets.firstOrNull { it == DispatchTarget.Google }
                    val leadingTargets = if (googleTarget != null) {
                        targets.filterNot { it == DispatchTarget.Google }
                    } else {
                        targets
                    }
                    LaunchKeys(
                        targets = leadingTargets,
                        colors = colors,
                        labelFor = labelFor,
                        onDispatch = onDispatch,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    StripChip(
                        icon = R.drawable.add_20px,
                        label = stringResource(R.string.search_deck_jot),
                        contentDescription = stringResource(R.string.search_deck_save_as_jot),
                        colors = colors,
                        solid = hasQuery,
                        prominent = true,
                        shape = DeckKeyShape,
                        onClick = onSaveJot,
                    )
                    if (googleTarget != null) {
                        val googleLabel = labelFor(googleTarget)
                        DispatchTile(
                            target = googleTarget,
                            label = googleLabel,
                            enabled = true,
                            colors = colors,
                            onClick = { onDispatch(googleTarget) },
                            modifier = if (googleLabel == null) Modifier.width(42.dp) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The launch keys. On the cover they are icons alone and share the row's width evenly. Unfolded
 * each key is as wide as its name needs, the assistants stand apart from the web targets, and the
 * row scrolls if the screen is short of it: a name is never cut to fit.
 */
@Composable
private fun LaunchKeys(
    targets: List<DispatchTarget>,
    colors: DeckColors,
    labelFor: (DispatchTarget) -> String?,
    onDispatch: (DispatchTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showLabels = targets.any { labelFor(it) != null }
    if (showLabels) {
        Row(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (ai, web) = targets.partition { it.isAiTarget }
            ai.forEach { target ->
                DispatchTile(
                    target = target,
                    label = labelFor(target),
                    enabled = true,
                    colors = colors,
                    onClick = { onDispatch(target) },
                )
            }
            if (ai.isNotEmpty() && web.isNotEmpty()) {
                Spacer(
                    Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(16.dp)
                        .background(colors.divider)
                )
            }
            web.forEach { target ->
                DispatchTile(
                    target = target,
                    label = labelFor(target),
                    enabled = true,
                    colors = colors,
                    onClick = { onDispatch(target) },
                )
            }
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(Gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            targets.forEach { target ->
                DispatchTile(
                    target = target,
                    label = null,
                    enabled = true,
                    colors = colors,
                    onClick = { onDispatch(target) },
                    modifier = Modifier.weight(1f),
                )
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
            // The same 8dp that separates the cards below it.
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

/** One recessed tray in the keys' place and of their cut, carrying a line of text instead. */
private fun Modifier.messageTray(colors: DeckColors): Modifier = this
    .clip(DeckKeyShape)
    .background(colors.dock)
    .border(BorderStroke(0.5.dp, colors.dockRim), DeckKeyShape)
    .padding(horizontal = 12.dp)

@Composable
private fun RowScope.NoticeRow(
    notice: StripNotice?,
    colors: DeckColors,
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .messageTray(colors),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notice != null) {
            Icon(
                painter = painterResource(notice.icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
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
            .fillMaxHeight()
            .messageTray(colors),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Done, and said in the one colour that means done.
        Icon(
            painter = painterResource(R.drawable.check_circle_20px),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.live,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.search_deck_jot_saved),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.content,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(8.dp))
        // The jot's own words are the one thing here that may be too long to show whole.
        Text(
            text = listOfNotNull(saved?.task?.text, saved?.timeLabel).joinToString("  ·  "),
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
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
        onClick = onUndo,
    )
}

/**
 * A labelled button that fills the height of the row it is in, so its touch target is the whole
 * row. At rest it is frosted glass. While it is [solid] it is the one thing to press: a white pill
 * with dark text.
 *
 * @param prominent at rest it is the white glass of something picked rather than a quiet tile:
 * for the one button of the row that is always worth pressing.
 * @param compact the smaller cut, for the chips above the results.
 */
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
    val fill by animateColorAsState(if (solid) colors.cta else restFill, tween(140))
    val rim by animateColorAsState(if (solid) Color.Transparent else restRim, tween(140))
    val ink by animateColorAsState(if (solid) colors.onCta else colors.content, tween(140))
    val glyph by animateColorAsState(if (solid) colors.onCta else restGlyph, tween(140))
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

private const val MaxRecentIdle = 6
