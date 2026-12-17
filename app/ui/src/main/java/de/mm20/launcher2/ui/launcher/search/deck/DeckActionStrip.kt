package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.JotSaved
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget

private val ChipShape = RoundedCornerShape(11.dp)
private val IdleChipHeight = 32.dp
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
 * The row of launch triggers and Jot, always visible directly below the lens row in the top
 * Search header:
 * - right after a jot is saved, a confirmation with Undo;
 * - while a reply is being written, or right after something was sent, one line saying so;
 * - otherwise, the AI & web launch triggers and Jot (tapping with text dispatches the query;
 *   tapping with an empty field launches the target app or focuses Jots).
 *
 * @param labelFor the name to show beside a target's icon, or null for the icon alone.
 */
@Composable
internal fun DeckActionStrip(
    query: String,
    saved: JotSaved?,
    targets: List<DispatchTarget>,
    height: Dp,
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
            .height(height),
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
                    val showLabels = targets.any { labelFor(it) != null }
                    if (showLabels) {
                        // Targets take the width their names need and scroll if the screen is
                        // short of it. A name is never cut to fit.
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Gap),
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
                                        .padding(horizontal = 3.dp)
                                        .width(1.dp)
                                        .height(20.dp)
                                        .align(Alignment.CenterVertically)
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
                    StripChip(
                        icon = R.drawable.add_20px,
                        label = stringResource(R.string.search_deck_jot),
                        contentDescription = stringResource(R.string.search_deck_save_as_jot),
                        colors = colors,
                        accent = hasQuery,
                        enabled = true,
                        onClick = onSaveJot,
                    )
                }
            }
        }
    }
}

/**
 * Paste and the last few searches, as one quiet row of chips that scrolls sideways. It sits at the
 * top of the results while nothing is typed, and takes no room at all when the clipboard is empty
 * and nothing has been searched yet.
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

@Composable
private fun RowScope.NoticeRow(
    notice: StripNotice?,
    colors: DeckColors,
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(ChipShape)
            .background(colors.accentTile)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notice != null) {
            Icon(
                painter = painterResource(notice.icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.accent,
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
        StripChip(icon = R.drawable.close_20px, label = action, colors = colors, onClick = notice.onAction)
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
            .clip(ChipShape)
            .background(colors.tile)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.search_recent_again, query),
                onClick = onClick,
            )
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.history_24px),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = query,
            modifier = Modifier.widthIn(max = 132.dp),
            fontSize = 13.sp,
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
            .clip(ChipShape)
            .background(colors.accentTile)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.check_circle_20px),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.accent,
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
        onClick = onUndo,
    )
}

/** A labelled button that fills the strip's height, so its touch target is the whole strip. */
@Composable
private fun StripChip(
    @DrawableRes icon: Int,
    label: String,
    colors: DeckColors,
    onClick: () -> Unit,
    contentDescription: String? = null,
    accent: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(ChipShape)
            .background(if (accent) colors.accentTile else colors.tile)
            .then(if (accent) Modifier.border(BorderStroke(0.75.dp, colors.accentBorder), ChipShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = contentDescription ?: label, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (accent) colors.accent else colors.contentMuted,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private const val MaxRecentIdle = 6
