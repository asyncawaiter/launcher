package de.mm20.launcher2.ui.launcher.search.results

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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

/**
 * The common shape of a result row: an icon, up to three lines of text and whatever the row can do
 * on its trailing edge. The Enter badge sits between the two when the row is highlighted.
 *
 * @param onLongClick on the unfolded screen, puts the row in the inspector.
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
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val background by animateColorAsState(
        if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (overline != null) {
                Text(
                    text = overline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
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
        Row(
            modifier = Modifier.padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = trailing,
        )
    }
}

@Composable
internal fun RowIcon(
    @DrawableRes icon: Int,
    background: Color = MaterialTheme.colorScheme.secondaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = tint,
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
        subtitle = listOfNotNull(note.takeUnless { status is ToggleStatus.Ready }, entry.subtitle).joinToString(" · "),
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { RowIcon(entry.iconRes) },
        trailing = {
            when (status) {
                is ToggleStatus.Ready -> Switch(
                    checked = status.on,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.padding(end = 8.dp),
                )

                is ToggleStatus.NeedsAccess -> FilledTonalButton(
                    onClick = { context.tryStartActivity(status.grant) },
                    modifier = Modifier.padding(end = 6.dp),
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

/** The round icon of an alert: the notification's own, or one that says where the alert came from. */
@Composable
internal fun AlertIcon(item: NotificationAlertItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val notification = item.notification
    if (notification == null) {
        Box(modifier) {
            RowIcon(
                icon = if (item.source == AlertSource.Sms) R.drawable.sms_24px else R.drawable.history_24px,
                background = MaterialTheme.colorScheme.surfaceContainerHighest,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val icon = remember(notification.smallIcon) { notification.smallIcon?.loadDrawable(context) }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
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
 */
@Composable
internal fun AlertRow(
    item: NotificationAlertItem,
    highlight: Boolean,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    onReply: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val code = item.otpCode
    val overline = when (item.source) {
        AlertSource.Active -> item.appLabel
        // Where it came from and how long ago: neither a text message nor a dismissed
        // notification is on screen any more to say so itself.
        else -> "${item.appLabel} · ${JotTimeParser.formatAge(item.postTime)}"
    }
    HitRow(
        title = item.title,
        overline = overline,
        subtitle = item.body,
        subtitleLines = 2,
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { AlertIcon(item) },
        trailing = {
            if (code != null) {
                FilledTonalButton(
                    onClick = { copyToClipboard(context, code) },
                    modifier = Modifier.padding(end = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.content_copy_24px),
                        contentDescription = stringResource(R.string.search_now_copy_code, code),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = code,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            } else {
                if (onReply != null && item.canReply) {
                    IconButton(onClick = onReply) {
                        Icon(
                            painter = painterResource(R.drawable.reply_24px),
                            contentDescription = stringResource(R.string.search_reply_to, item.title),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (item.isClearable) {
                    IconButton(onClick = onDismiss) {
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
        highlight = highlight,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = {
            RowIcon(
                icon = command.iconRes,
                background = MaterialTheme.colorScheme.primaryContainer,
                tint = if (unspecifiedTint) Color.Unspecified else MaterialTheme.colorScheme.onPrimaryContainer,
            )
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
