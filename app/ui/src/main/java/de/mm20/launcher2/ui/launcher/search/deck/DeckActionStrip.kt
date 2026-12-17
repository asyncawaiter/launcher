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

private val ChipShape = RoundedCornerShape(14.dp)
private val Gap = 6.dp

/** What the strip is showing. It changes content, never height. */
private enum class StripMode { Saved, Notice, Idle, Typing }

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
 * The row of things to do with the query. Its height is fixed, so the lenses and results around it
 * never move as the user types:
 * - right after a jot is saved, a confirmation with Undo;
 * - while a reply is being written, or right after something was sent, one line saying so;
 * - with nothing typed, Paste (when the clipboard holds text), the last few searches and the
 *   bangs worth remembering;
 * - while typing, the places to send the query, and Jot.
 *
 * @param recent the last searches, newest first. Tapping one types it again.
 * @param labelFor the name to show on a target's tile, or null for icon-only tiles.
 * @param keepTargetsWhenIdle on the unfolded screen the targets stay in place while nothing is
 * typed, dimmed, instead of giving way to the bang hints.
 */
@Composable
internal fun DeckActionStrip(
    query: String,
    saved: JotSaved?,
    targets: List<DispatchTarget>,
    height: Dp,
    colors: DeckColors,
    labelFor: (DispatchTarget) -> String?,
    keepTargetsWhenIdle: Boolean,
    onDispatch: (DispatchTarget) -> Unit,
    onSaveJot: () -> Unit,
    onUndoJot: () -> Unit,
    onInsert: (String) -> Unit,
    onPaste: (String) -> Unit,
    modifier: Modifier = Modifier,
    notice: StripNotice? = null,
    recent: List<String> = emptyList(),
) {
    val hasQuery = query.isNotBlank()
    val mode = when {
        saved != null -> StripMode.Saved
        notice != null -> StripMode.Notice
        hasQuery || keepTargetsWhenIdle -> StripMode.Typing
        else -> StripMode.Idle
    }
    val clipboard = rememberClipboardPeek()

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

                StripMode.Idle -> {
                    if (clipboard.hasText) {
                        StripChip(
                            icon = R.drawable.content_paste_24px,
                            label = stringResource(R.string.search_deck_paste),
                            colors = colors,
                            onClick = { clipboard.read()?.let(onPaste) },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        recent.take(MaxRecentIdle).forEach { past ->
                            RecentChip(query = past, colors = colors, onClick = { onInsert(past) })
                        }
                        QuickBangs.forEach { (bang, name) ->
                            BangChip(bang = bang, name = name, colors = colors, onClick = { onInsert("$bang ") })
                        }
                    }
                }

                StripMode.Typing -> {
                    val showLabels = targets.any { labelFor(it) != null }
                    if (showLabels) {
                        // Tiles take the width their names need and scroll if the screen is short of
                        // it. A name is never cut to fit.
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
                                    enabled = hasQuery,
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
                                        .height(26.dp)
                                        .align(Alignment.CenterVertically)
                                        .background(colors.divider)
                                )
                            }
                            web.forEach { target ->
                                DispatchTile(
                                    target = target,
                                    label = labelFor(target),
                                    enabled = hasQuery,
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
                                enabled = hasQuery,
                                colors = colors,
                                onClick = { onDispatch(target) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                    if (hasQuery) {
                        StripChip(
                            icon = R.drawable.add_20px,
                            label = stringResource(R.string.search_deck_jot),
                            contentDescription = stringResource(R.string.search_deck_save_as_jot),
                            colors = colors,
                            accent = true,
                            onClick = onSaveJot,
                        )
                    } else {
                        recent.take(MaxRecentBesideTargets).forEach { past ->
                            RecentChip(query = past, colors = colors, onClick = { onInsert(past) })
                        }
                        if (clipboard.hasText) {
                            StripChip(
                                icon = R.drawable.content_paste_24px,
                                label = stringResource(R.string.search_deck_paste),
                                colors = colors,
                                onClick = { clipboard.read()?.let(onPaste) },
                            )
                        }
                    }
                }
            }
        }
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
            .border(BorderStroke(0.5.dp, colors.tileBorder), ChipShape)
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
) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(ChipShape)
            .background(if (accent) colors.accentTile else colors.tile)
            .border(BorderStroke(if (accent) 1.dp else 0.5.dp, if (accent) colors.accentBorder else colors.tileBorder), ChipShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription ?: label, onClick = onClick)
            .padding(horizontal = 12.dp),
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

/** A bang as a key cap and what it does. Tapping it types the bang, ready for the search itself. */
@Composable
private fun BangChip(
    bang: String,
    name: String,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    val hint = stringResource(R.string.search_deck_bang_hint)
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(ChipShape)
            .clickable(role = Role.Button, onClickLabel = "$name: $bang, $hint", onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = bang,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(colors.tile)
                .border(0.5.dp, colors.tileBorder, RoundedCornerShape(7.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            fontSize = 12.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = colors.content,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = name,
            fontSize = 12.5.sp,
            color = colors.contentMuted,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private const val MaxRecentIdle = 3
private const val MaxRecentBesideTargets = 2

/** The bangs shown while nothing is typed: the ones that save the most taps. */
private val QuickBangs = listOf(
    "j" to "Jot",
    "g" to "Google",
    "yt" to "YouTube",
    "m" to "Maps",
    "t" to "Timer",
    "cl" to "Claude",
    "gem" to "Gemini",
)
