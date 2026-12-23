package de.mm20.launcher2.ui.launcher.search.results

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.search.files.CopyGlyph
import de.mm20.launcher2.ui.launcher.search.files.rememberCopyFlash
import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.ParsedCommand
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingEntry
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsIndex
import de.mm20.launcher2.ui.launcher.search.command.SystemToggle
import de.mm20.launcher2.ui.launcher.search.command.SystemToggleEngine
import de.mm20.launcher2.ui.launcher.search.command.ToggleStatus
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard
import de.mm20.launcher2.ui.launcher.search.common.list.ListItemSurface
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.rank.MatchSpans

/**
 * Marks the one row Enter runs. Wherever this badge is drawn, pressing Enter does what tapping
 * that row would do.
 */
@Composable
fun EnterBadge(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.search_enter_badge)
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.primary)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.keyboard_return_24px),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * A card made of rows that are not searchables (jots, alerts, settings, mixed top hits), shaped
 * and spaced like the cards the built-in sources draw.
 */
fun LazyListScope.CardRows(
    key: String,
    ids: List<String>,
    reverse: Boolean,
    expandedIndex: Int = -1,
    row: @Composable ColumnScope.(index: Int) -> Unit,
) {
    items(
        count = ids.size,
        key = { "$key-${ids[it]}" },
        contentType = { key },
    ) { index ->
        ListItemSurface(
            isFirst = index == 0,
            isLast = index == ids.lastIndex,
            reverse = reverse,
            isExpanded = index == expandedIndex,
            isBeforeExpanded = expandedIndex - 1 == index,
            isAfterExpanded = expandedIndex >= 0 && expandedIndex + 1 == index,
        ) {
            row(index)
        }
    }
}

/** The fill behind the row Enter runs: a lift on the dark glass, a tint of the accent in the light. */
private const val EnterLiftAlpha = 0.06f
private const val EnterTintAlpha = 0.14f

/**
 * Marks the row Enter runs: the row is lifted a shade, and a short rounded bar in the signal
 * colour floats beside its leading edge, clear of the card's corner. Both fade, so the mark slides
 * from row to row as the best result changes.
 */
@Composable
internal fun Modifier.enterHighlight(highlight: Boolean): Modifier {
    val colors = deckColors()
    val fill = if (colors.isDark) Color.White.copy(alpha = EnterLiftAlpha) else colors.accent.copy(alpha = EnterTintAlpha)
    val bar = colors.signal
    val strength by animateFloatAsState(if (highlight) 1f else 0f, label = "enter highlight")
    return drawBehind {
        if (strength <= 0f) return@drawBehind
        drawRect(fill.copy(alpha = fill.alpha * strength))
        val width = 3.dp.toPx()
        val gap = 3.dp.toPx()
        val inset = 11.dp.toPx().coerceAtMost(size.height / 4f)
        drawRoundRect(
            color = bar.copy(alpha = strength),
            topLeft = Offset(
                x = if (layoutDirection == LayoutDirection.Rtl) size.width - gap - width else gap,
                y = inset,
            ),
            size = Size(width, size.height - inset * 2),
            cornerRadius = CornerRadius(width / 2f),
        )
    }
}

/**
 * What is typed in Search, for the rows that show where their title matches it. Empty outside
 * Search and with nothing typed, where no row marks anything.
 */
internal val LocalSearchQuery = compositionLocalOf { "" }

/** Every row's icon stands in a box this size, so titles line up down a mixed list. */
internal val HitIconSize = 40.dp

/** The one corner every row icon is cut to. Only a person's picture is round. */
internal val HitIconShape = RoundedCornerShape(12.dp)

/** A title with a match in it steps back a little, so the match is what the eye lands on. */
private const val UnmatchedTitleAlpha = 0.74f

/**
 * [title] with the stretches the query accounts for in full strength and bold, and the rest a
 * shade quieter. Returns the title unchanged when it is not what matched.
 *
 * @param kind what the title is the name of: it decides how loosely it may match.
 */
@Composable
internal fun matchedTitle(title: String, kind: ResultKind?, color: Color): AnnotatedString {
    val query = LocalSearchQuery.current
    return remember(query, title, kind, color) {
        val spans = if (query.isBlank()) emptyList() else MatchSpans.of(query, title, kind)
        buildAnnotatedString {
            append(title)
            if (spans.isEmpty()) return@buildAnnotatedString
            addStyle(SpanStyle(color = color.copy(alpha = color.alpha * UnmatchedTitleAlpha)), 0, title.length)
            for (span in spans) {
                addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), span.first, span.last + 1)
            }
        }
    }
}

/**
 * The common shape of a result row, [HitRowMinHeight] tall: an icon in a [HitIconSize] box, a
 * title and one line under it, then whatever the row can do on its trailing edge. The Enter badge
 * sits between the two when the row is highlighted.
 *
 * The title is always one line, and shows in bold the part of it that was typed. The line under
 * it reads "[overline] · [subtitle]" and is one line too unless [subtitleLines] says otherwise, so
 * no row grows past its neighbours in a mixed list. It is there to tell two results apart, so it
 * carries one fact, not everything that is known.
 *
 * @param overline where the result is from, shown in the accent colour.
 * @param onLongClick on the unfolded screen, puts the row in the inspector.
 * @param matchKind what the title is the name of, for marking the match in it.
 * @param showMatch false for a title that is what was typed, such as a command's.
 */
@Composable
internal fun HitRow(
    title: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    overline: String? = null,
    subtitle: String? = null,
    subtitleLines: Int = 1,
    matchKind: ResultKind? = null,
    showMatch: Boolean = true,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val accent = MaterialTheme.colorScheme.primary
    val titleColor = MaterialTheme.colorScheme.onSurface
    val shownTitle = if (showMatch) matchedTitle(title, matchKind, titleColor) else AnnotatedString(title)
    val meta = remember(overline, subtitle, accent) {
        buildAnnotatedString {
            val from = overline?.takeIf { it.isNotBlank() }
            val detail = subtitle?.takeIf { it.isNotBlank() }
            if (from != null) withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Medium)) { append(from) }
            if (from != null && detail != null) append("  ·  ")
            if (detail != null) append(detail)
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .enterHighlight(highlight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = HitRowMinHeight)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(HitIconSize), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shownTitle,
                style = HitTitleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = HitMetaStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (highlight) {
            Spacer(Modifier.width(6.dp))
            EnterBadge()
        }
        // Buttons and switches here are drawn at their own size, not padded out to 48dp, so they
        // never make the row taller than its text.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Row(
                modifier = Modifier.padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
    }
}

internal val HitRowMinHeight = 52.dp

internal val HitTitleStyle = TextStyle(fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
internal val HitMetaStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)

private val HitButtonStyle = TextStyle(
    fontSize = 13.5.sp,
    lineHeight = 17.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.1.sp,
)

/**
 * A pill button small enough for a [HitRow]: Allow, Join, a code to copy. It is a full pill,
 * [height] tall.
 *
 * @param primary the one thing its row is there for, such as joining the meeting that is on now.
 * It is then solid and high-contrast, white with dark text on the dark glass. Otherwise it is
 * white glass with a hairline, which is how a row offers something without shouting.
 */
@Composable
internal fun HitRowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    height: Dp = 32.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = deckColors()
    val shape = RoundedCornerShape(height / 2)
    Row(
        modifier = modifier
            .padding(end = 6.dp)
            .height(height)
            .clip(shape)
            .background(if (primary) colors.cta else colors.accentTile)
            .then(if (primary) Modifier else Modifier.border(BorderStroke(0.75.dp, colors.accentBorder), shape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (primary) 16.dp else 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (primary) colors.onCta else colors.content) {
            ProvideTextStyle(HitButtonStyle) { content() }
        }
    }
}

/**
 * The icon of a row that has no picture of its own: a small tile of the deck's glass with a
 * hairline around it and the glyph in [tint]. It is neutral unless a row gives it a colour that
 * means something.
 *
 * @param fill what the tile is filled with, for a row whose state the tile should carry.
 */
@Composable
internal fun RowIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = HitIconSize,
    tint: Color = Color.Unspecified,
    fill: Color = Color.Unspecified,
    rim: Color = Color.Unspecified,
) {
    val colors = deckColors()
    // 12dp at the size of a row's icon, which is [HitIconShape].
    val shape = RoundedCornerShape(size * 0.30f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (fill.isSpecified) fill else colors.tile)
            .border(BorderStroke(0.5.dp, if (rim.isSpecified) rim else colors.tileBorder), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(size * 0.50f),
            tint = if (tint.isSpecified) tint else colors.content,
        )
    }
}

/**
 * What [toggle] can do right now, read again whenever it changes and whenever the launcher comes
 * back to the front, which is when access granted in Settings takes effect.
 */
@Composable
internal fun rememberToggleStatus(toggle: SystemToggle?): ToggleStatus? {
    if (toggle == null) return null
    val context = LocalContext.current
    val revision by SystemToggleEngine.revision.collectAsState()
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(toggle) {
        resumes++
        onPauseOrDispose { }
    }
    return remember(toggle, revision, resumes) { SystemToggleEngine.status(context, toggle) }
}

/**
 * A settings screen, or a switch. A switch that can be flipped shows its state and flips on tap;
 * one that needs access first opens its screen on tap and offers Allow beside it.
 */
@Composable
internal fun SettingRow(
    entry: SystemSettingEntry,
    highlight: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    // Says so when the entry opens a parent screen rather than the exact row it names.
    val note = remember(entry.id) { SystemSettingsIndex.destinationNote(context, entry) }
    val status = rememberToggleStatus(entry.toggle)
    HitRow(
        title = entry.title,
        overline = entry.category,
        // Where it is filed says which setting this is. The one thing worth adding is that it
        // opens somewhere other than the screen it names.
        subtitle = note.takeUnless { status is ToggleStatus.Ready },
        matchKind = ResultKind.Setting,
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { RowIcon(entry.iconRes) },
        trailing = {
            when (status) {
                is ToggleStatus.Ready -> Switch(
                    checked = status.on,
                    onCheckedChange = { onClick() },
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .scale(0.82f),
                )

                is ToggleStatus.NeedsAccess -> HitRowButton(
                    onClick = { context.tryStartActivity(status.grant) },
                ) {
                    Text(
                        text = stringResource(R.string.search_toggle_allow),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                else -> Icon(
                    painter = painterResource(R.drawable.chevron_forward_24px),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

/** The icon of an alert: the notification's own, or one that says where the alert came from. */
@Composable
internal fun AlertIcon(item: NotificationAlertItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val notification = item.notification
    if (notification == null) {
        RowIcon(
            icon = if (item.source == AlertSource.Sms) R.drawable.sms_24px else R.drawable.history_24px,
            modifier = modifier,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val icon = remember(notification.smallIcon) { notification.smallIcon?.loadDrawable(context) }
    Box(
        modifier = modifier
            .size(HitIconSize)
            .clip(HitIconShape)
            .background(
                if (notification.color != 0) Color(notification.color)
                else MaterialTheme.colorScheme.primaryContainer
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            AsyncImage(model = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        } else {
            Icon(
                painter = painterResource(R.drawable.notifications_24px),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * One alert. A code can be copied from the row; a conversation can be answered from it; anything
 * that is still a live notification can be dismissed.
 *
 * @param onReply set when the notification takes a typed reply.
 * @param bodyLines how much of the message to show. One line everywhere results are mixed; the
 * Alerts lens, which is only alerts, shows two.
 */
@Composable
internal fun AlertRow(
    item: NotificationAlertItem,
    highlight: Boolean,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    onReply: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    bodyLines: Int = 1,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = deckColors()
    val code = item.otpCode
    val overline = when {
        code != null || item.source != AlertSource.Active ->
            "${item.appLabel} · ${JotTimeParser.formatAge(item.postTime)}"
        else -> item.appLabel
    }
    HitRow(
        title = item.title,
        overline = overline,
        subtitle = item.body,
        subtitleLines = bodyLines,
        matchKind = ResultKind.Alert,
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { AlertIcon(item) },
        trailing = {
            if (code != null) {
                val copyFlash = rememberCopyFlash(code)
                val pillFill by animateColorAsState(
                    targetValue = if (copyFlash.copied) colors.live.copy(alpha = 0.20f) else colors.signalTile,
                    animationSpec = tween(140),
                    label = "code pill fill",
                )
                val pillRim by animateColorAsState(
                    targetValue = if (copyFlash.copied) colors.live.copy(alpha = 0.55f) else colors.signalBorder,
                    animationSpec = tween(140),
                    label = "code pill rim",
                )
                val glyphTint by animateColorAsState(
                    targetValue = if (copyFlash.copied) colors.live else colors.signal,
                    animationSpec = tween(140),
                    label = "code glyph tint",
                )
                val pillShape = RoundedCornerShape(17.dp)
                Row(
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .height(34.dp)
                        .clip(pillShape)
                        .background(pillFill)
                        .border(BorderStroke(0.75.dp, pillRim), pillShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.search_now_copy_code, code),
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            copyToClipboard(context, code, silent = true)
                            copyFlash.show()
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CopyGlyph(
                        copied = copyFlash.copied,
                        tint = glyphTint,
                        copiedTint = colors.live,
                        size = 15.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copyFlash.copied) stringResource(R.string.copied_label) else code,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFeatureSettings = "tnum",
                            letterSpacing = if (copyFlash.copied) 0.2.sp else 0.8.sp,
                        ),
                        color = if (copyFlash.copied) colors.live else colors.content,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close_20px),
                        contentDescription = stringResource(R.string.action_clear),
                        modifier = Modifier.size(17.dp),
                        tint = colors.contentFaint,
                    )
                }
            } else {
                if (onReply != null && item.canReply) {
                    IconButton(onClick = onReply, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.reply_24px),
                            contentDescription = stringResource(R.string.search_reply_to, item.title),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (item.isClearable) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.close_20px),
                            contentDescription = stringResource(R.string.action_clear),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun CommandRow(
    command: ParsedCommand,
    highlight: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val unspecifiedTint = command is ParsedCommand.DispatchBang && command.target.tintUnspecified
    HitRow(
        title = command.title,
        overline = command.subtitle,
        // The title is the query itself. Marking all of it would mark nothing.
        showMatch = false,
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = {
            if (unspecifiedTint) {
                // A target with its own colours, such as Google's G, keeps them.
                Icon(
                    painter = painterResource(command.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = Color.Unspecified,
                )
            } else {
                RowIcon(icon = command.iconRes)
            }
        },
        trailing = {
            Icon(
                painter = painterResource(R.drawable.open_in_new_20px),
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
