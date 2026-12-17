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

/** The launch dock and the Jot pill beside it are one height and one corner. */
internal val DeckDockHeight = 38.dp
private val DockShape = RoundedCornerShape(14.dp)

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
 * The third row of the Search header, always visible under the lenses: the launch dock, a recessed
 * tray of glass that the AI and web targets stand in like the icons of a quick-launch dock, and
 * the Jot pill beside it at the same height.
 *
 * - Right after a jot is saved, the row is a confirmation with Undo;
 * - while a reply is being written, or right after something was sent, one line saying so;
 * - otherwise the dock and Jot. Tapping a target with text dispatches the query; with an empty
 *   field it opens the target app. Jot saves what is typed, and is a solid white pill while there
 *   is something to save.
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
            .height(DeckDockHeight),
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
                    LaunchDock(
                        targets = targets,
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
                        shape = DockShape,
                        onClick = onSaveJot,
                    )
                }
            }
        }
    }
}

/** The recessed tray, and the targets in it: sharing its width on the cover, named when unfolded. */
@Composable
private fun LaunchDock(
    targets: List<DispatchTarget>,
    colors: DeckColors,
    labelFor: (DispatchTarget) -> String?,
    onDispatch: (DispatchTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showLabels = targets.any { labelFor(it) != null }
    Row(
        modifier = modifier
            .clip(DockShape)
            .background(colors.dock)
            .border(BorderStroke(0.5.dp, colors.dockRim), DockShape)
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLabels) {
            // Targets take the width their names need and scroll if the screen is short of it.
            // A name is never cut to fit.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState()),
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
                        modifier = Modifier.fillMaxHeight(),
                    )
                }
                if (ai.isNotEmpty() && web.isNotEmpty()) {
                    Spacer(
                        Modifier
                            .padding(horizontal = 5.dp)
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
                        modifier = Modifier.fillMaxHeight(),
                    )
                }
            }
        } else {
            targets.forEach { target ->
                DispatchTile(
                    target = target,
                    label = null,
                    enabled = true,
                    colors = colors,
                    onClick = { onDispatch(target) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * Paste and the last few searches, as one quiet row of glass pills that scrolls sideways. It sits
 * at the top of the results while nothing is typed, and takes no room at all when the clipboard is
 * empty and nothing has been searched yet.
 *
 * @param recent the last searches, newest first. Tapping one types it again.
 */
@Composable
internal fun DeckIdleChips(
    recent: List<String>,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = rememberClipboardPeek()
    if (!clipboard.hasText && recent.isEmpty()) return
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
        if (clipboard.hasText) {
            StripChip(
                icon = R.drawable.content_paste_24px,
                label = stringResource(R.string.search_deck_paste),
                colors = colors,
                shape = IdleChipShape,
                compact = true,
                onClick = { clipboard.read()?.let(onInsert) },
            )
        }
        recent.take(MaxRecentIdle).forEach { past ->
            RecentChip(query = past, colors = colors, onClick = { onInsert(past) })
        }
    }
}

/** The zero-query chips as the first row of the results. */
fun LazyListScope.DeckIdleChipsItem(
    recent: List<String>,
    onInsert: (String) -> Unit,
) {
    item(key = "idle-chips", contentType = "idle-chips") {
        DeckIdleChips(recent = recent, onInsert = onInsert)
    }
}

/** The tray the dock stands in, emptied to carry one line of text instead. */
private fun Modifier.messageTray(colors: DeckColors): Modifier = this
    .clip(DockShape)
    .background(colors.dock)
    .border(BorderStroke(0.5.dp, colors.dockRim), DockShape)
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
            shape = DockShape,
            onClick = notice.onAction,
        )
    }
}

/** A past search. Its words are the user's own, so they are cut rather than left to crowd the strip. */
@Composable
private fun RecentChip(
    query: String,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(IdleChipShape)
            .background(colors.tile)
            .border(BorderStroke(0.5.dp, colors.tileBorder), IdleChipShape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.search_recent_again, query),
                onClick = onClick,
            )
            .padding(start = 9.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.history_24px),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.contentFaint,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = query,
            modifier = Modifier.widthIn(max = 132.dp),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
        shape = DockShape,
        onClick = onUndo,
    )
}

/**
 * A labelled button that fills the height of the row it is in, so its touch target is the whole
 * row. At rest it is frosted glass. While it is [solid] it is the one thing to press: a white pill
 * with dark text.
 *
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
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    val fill by animateColorAsState(if (solid) colors.cta else colors.tile, tween(140))
    val rim by animateColorAsState(if (solid) Color.Transparent else colors.tileBorder, tween(140))
    val ink by animateColorAsState(if (solid) colors.onCta else colors.content, tween(140))
    val glyph by animateColorAsState(if (solid) colors.onCta else colors.contentMuted, tween(140))
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(shape)
            .background(fill)
            .border(BorderStroke(0.5.dp, rim), shape)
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
