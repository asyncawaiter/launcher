package de.mm20.launcher2.ui.launcher.search.results

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.core.net.toUri
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.Location
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingEntry
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.common.ShowAllButton
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import de.mm20.launcher2.ui.launcher.search.contacts.ContactWhatsAppChatButton
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.jots.SaveJotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.listItemViewModel

private const val ShowAllId = "show-all"
private val HtmlTagsRegex = Regex("<[^>]+>")
private val MultiSpaceRegex = Regex("\\s+")
private const val MaxSummaryChars = 160

/**
 * The best few results from every source in one compact card, best first. Every item renders at
 * crisp ~50dp Spotlight density (never a 150dp multi-line essay card), and the first row carries
 * the Enter badge.
 */
fun LazyListScope.TopHits(
    hits: List<SearchHit>,
    enterId: String?,
    reverse: Boolean,
    expandedId: String?,
    onExpand: (String?) -> Unit,
    viewModel: SearchVM,
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (hits.isEmpty()) return
    CardRows(
        key = "top",
        ids = hits.map { it.id },
        reverse = reverse,
        expandedIndex = hits.indexOfFirst { it.id == expandedId },
    ) { index ->
        val hit = hits[index]
        HitRowFor(
            hit = hit,
            highlight = hit.id == enterId,
            expanded = hit.id == expandedId,
            onExpand = {
                if (onInspect != null) {
                    if (it) onInspect(hit)
                } else {
                    onExpand(if (it) hit.id else null)
                }
            },
            onInspect = onInspect,
            viewModel = viewModel,
        )
    }
}

/**
 * One source's results as a card of compact rows, the same rows the top hits use. This is how a
 * source is listed in All, where a contact, a file and a Wikipedia article all take one row each;
 * a source's own lens draws its fuller cards instead.
 *
 * @param limit show at most this many, with a "show all" row after them.
 * @param expandedId the hit whose details are open, if any.
 */
fun <T : SavableSearchable> LazyListScope.CompactResults(
    key: String,
    kind: ResultKind,
    items: List<T>,
    enterId: String?,
    reverse: Boolean,
    expandedId: String?,
    onExpand: (String?) -> Unit,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val hits = items.take(limit).map { SearchHit.Item(it, kind) }
    val ids = hits.map { it.id } + listOfNotNull(ShowAllId.takeIf { items.size > hits.size })
    CardRows(
        key = key,
        ids = ids,
        reverse = reverse,
        expandedIndex = hits.indexOfFirst { it.id == expandedId },
    ) { index ->
        val hit = hits.getOrNull(index)
        if (hit == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            HitRowFor(
                hit = hit,
                highlight = hit.id == enterId,
                expanded = hit.id == expandedId,
                onExpand = {
                    if (onInspect != null) {
                        if (it) onInspect(hit)
                    } else {
                        onExpand(if (it) hit.id else null)
                    }
                },
                onInspect = onInspect,
                viewModel = viewModel,
            )
        }
    }
}

/** Draws any hit as a compact Spotlight row (expanding to stock details when opened). */
@Composable
internal fun HitRowFor(
    hit: SearchHit,
    highlight: Boolean,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    viewModel: SearchVM,
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val inspect: (() -> Unit)? = onInspect?.let { { it(hit) } }
    when (hit) {
        is SearchHit.Item -> if (expanded) {
            ListItem(
                modifier = Modifier.fillMaxWidth(),
                item = hit.searchable,
                highlight = false,
                showDetails = true,
                onShowDetails = onExpand,
            )
        } else {
            CompactSearchableRow(
                item = hit.searchable,
                highlight = highlight,
                onExpand = { onExpand(true) },
                onLongClick = inspect ?: { onExpand(true) },
            )
        }

        is SearchHit.Jot -> JotRow(
            task = hit.task,
            highlight = highlight,
            viewModel = viewModel,
            onLongClick = inspect,
            textLines = 1,
        )

        is SearchHit.Alert -> AlertRow(
            item = hit.item,
            highlight = highlight,
            onClick = { viewModel.openAlert(context, hit.item) },
            onDismiss = { viewModel.dismissNotification(hit.item) },
            onReply = { viewModel.startReply(hit.item) },
            onLongClick = inspect,
        )

        is SearchHit.Setting -> SettingRow(
            entry = hit.entry,
            highlight = highlight,
            onClick = { viewModel.launch(context, hit) },
            onLongClick = inspect,
        )

        is SearchHit.Command -> CommandRow(
            command = hit.command,
            highlight = highlight,
            onClick = { viewModel.launch(context, hit) },
            onLongClick = inspect,
        )

        is SearchHit.SaveJot -> SaveJotRow(
            capture = hit.capture,
            highlight = highlight,
            onSave = { viewModel.saveJot(hit.capture) },
        )
    }
}

/**
 * Compact 50dp Spotlight row for any [SavableSearchable] inside Top Hits so Wikipedia articles,
 * files, apps, contacts and events stay tightly scannable above the keyboard.
 */
@Composable
private fun CompactSearchableRow(
    item: SavableSearchable,
    highlight: Boolean,
    onExpand: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val itemVM: SearchableItemVM = listItemViewModel(key = "top-compact-${item.key}")
    val iconPx = 32.dp.toPixels().toInt()
    LaunchedEffect(item, iconPx) {
        itemVM.init(item, iconPx)
    }
    val icon by itemVM.icon.collectAsState()
    var bounds by remember { mutableStateOf(IntRect.Zero) }

    val title = item.labelOverride ?: item.label
    val subtitle = remember(item.key, context) { compactSubtitle(context, item) }

    HitRow(
        title = title,
        subtitle = subtitle,
        highlight = highlight,
        modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow().roundToIntRect() },
        onClick = {
            if (item.preferDetailsOverLaunch) {
                onExpand()
            } else if (!itemVM.launch(context, bounds)) {
                onExpand()
            }
        },
        onLongClick = onLongClick,
        leading = {
            when (item) {
                is Article -> RowIcon(R.drawable.wikipedia)
                is Website -> RowIcon(R.drawable.public_20px)
                else -> ShapedLauncherIcon(
                    size = 32.dp,
                    icon = { icon },
                )
            }
        },
        trailing = {
            when (item) {
                is Contact -> {
                    val number = item.phoneNumbers.firstOrNull()?.number
                    if (number != null) {
                        ContactWhatsAppChatButton(contact = item, phone = number, size = 36.dp)
                        IconButton(
                            onClick = {
                                context.tryStartActivity(
                                    Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(number)}".toUri())
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.call_20px),
                                contentDescription = stringResource(R.string.menu_dial),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                is File -> if (item.canShare) {
                    IconButton(
                        onClick = { item.share(context) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.share_20px),
                            contentDescription = stringResource(R.string.menu_share),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> Unit
            }
        },
    )
}

private fun compactSubtitle(context: android.content.Context, item: SavableSearchable): String? = when (item) {
    is Application -> context.getString(R.string.search_compact_app)
    is AppShortcut -> listOfNotNull(item.appName, context.getString(R.string.search_compact_shortcut))
        .joinToString(" · ")
    is Contact -> listOfNotNull(
        item.phoneNumbers.firstOrNull()?.number,
        item.organization,
        item.emailAddresses.firstOrNull()?.address,
    ).firstOrNull() ?: context.getString(R.string.search_compact_contact)

    is File -> {
        val type = item.getFileType(context)
        val folder = item.path?.substringBeforeLast('/', "")?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val size = if (!item.isDirectory && item.size > 0L) Formatter.formatShortFileSize(context, item.size) else null
        val age = item.dateModified?.takeIf { it > 0L }?.let {
            DateUtils.getRelativeTimeSpanString(
                it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE,
            )
        }
        listOfNotNull(type, folder, size, age).joinToString(" · ")
    }

    is CalendarEvent -> {
        val whenText = item.startTime?.let {
            DateUtils.formatDateTime(
                context,
                it,
                if (item.allDay) DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
            )
        }
        listOfNotNull(whenText, item.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
            .ifBlank { context.getString(R.string.search_compact_event) }
    }

    is Article -> {
        val plain = item.text
            .replace(HtmlTagsRegex, " ")
            .replace(MultiSpaceRegex, " ")
            .trim()
        // Cut here too: the row shows one line of it, and the text can be a whole article.
        if (plain.isNotEmpty()) "Wikipedia · ${plain.take(MaxSummaryChars)}" else "Wikipedia"
    }

    is Website -> item.url
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')

    is Location -> item.category ?: context.getString(R.string.search_compact_place)
    else -> null
}

/**
 * Alerts as a card of rows.
 *
 * @param key tells two cards of alerts on the same screen apart.
 * @param bodyLines how many lines of each message to show.
 */
fun LazyListScope.AlertResults(
    alerts: List<NotificationAlertItem>,
    enterId: String?,
    reverse: Boolean,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((SearchHit) -> Unit)? = null,
    key: String = "alert",
    bodyLines: Int = 1,
) {
    if (alerts.isEmpty()) return
    val shown = alerts.take(limit)
    val ids = shown.map { it.key } + listOfNotNull(ShowAllId.takeIf { alerts.size > shown.size })
    CardRows(key = key, ids = ids, reverse = reverse) { index ->
        val context = LocalContext.current
        val item = shown.getOrNull(index)
        if (item == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            AlertRow(
                item = item,
                highlight = enterId == "alert:${item.key}",
                onClick = { viewModel.openAlert(context, item) },
                onDismiss = { viewModel.dismissNotification(item) },
                onReply = { viewModel.startReply(item) },
                onLongClick = onInspect?.let { { it(SearchHit.Alert(item)) } },
                bodyLines = bodyLines,
            )
        }
    }
}

/** Android settings and switches as a card of rows. */
fun LazyListScope.SettingResults(
    settings: List<SystemSettingEntry>,
    enterId: String?,
    reverse: Boolean,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (settings.isEmpty()) return
    val shown = settings.take(limit)
    val ids = shown.map { it.id } + listOfNotNull(ShowAllId.takeIf { settings.size > shown.size })
    CardRows(key = "setting", ids = ids, reverse = reverse) { index ->
        val context = LocalContext.current
        val entry = shown.getOrNull(index)
        if (entry == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            val hit = SearchHit.Setting(entry)
            SettingRow(
                entry = entry,
                highlight = enterId == hit.id,
                onClick = { viewModel.launch(context, hit) },
                onLongClick = onInspect?.let { { it(hit) } },
            )
        }
    }
}
