package de.mm20.launcher2.ui.launcher.search.results

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import de.mm20.launcher2.files.FileNames
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ui.launcher.search.deck.currentSearchGlass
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.core.net.toUri
import de.mm20.launcher2.icons.StaticIconLayer
import de.mm20.launcher2.icons.StaticLauncherIcon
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
import de.mm20.launcher2.ui.launcher.search.files.FileDragAndDrop
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.jots.SaveJotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.listItemViewModel

private const val ShowAllId = "show-all"
private val HtmlTagsRegex = Regex("<[^>]+>")
private val MultiSpaceRegex = Regex("\\s+")
private const val MaxSummaryChars = 160

/**
 * The results the query names, from every source, in one compact card, best first. Every one is
 * a row of the same height, whatever it is, and the row Enter runs carries the Enter badge.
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
                kind = hit.kind,
                highlight = highlight,
                onExpand = { onExpand(true) },
                onLongClick = inspect ?: { onExpand(true) },
                conversation = viewModel.conversations.value[hit.searchable.key]?.firstOrNull(),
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
 * The compact row of any [SavableSearchable], so apps, contacts, files, events and articles stay
 * scannable in one mixed list. Its icon is a [HitIconSize] squircle; only a contact's is round. A
 * shortcut carries its app as a small badge on the icon instead of naming it under the title.
 *
 * @param conversation a conversation with this contact that was folded into the row.
 */
@Composable
private fun CompactSearchableRow(
    item: SavableSearchable,
    kind: ResultKind,
    highlight: Boolean,
    onExpand: () -> Unit,
    onLongClick: () -> Unit,
    conversation: AppShortcut? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val itemVM: SearchableItemVM = listItemViewModel(key = "top-compact-${item.key}")
    val iconPx = HitIconSize.toPixels().toInt()
    LaunchedEffect(item, iconPx) {
        itemVM.init(item, iconPx)
    }
    val icon by itemVM.icon.collectAsState()
    var bounds by remember { mutableStateOf(IntRect.Zero) }

    val title = item.labelOverride ?: item.label
    val subtitle = remember(item.key, context) { compactSubtitle(context, item) }
    val rowLongClick: () -> Unit = if (item is File && FileDragAndDrop.canDragLocalFile(item.path, item.isDirectory)) {
        {
            val bmp = ((icon as? StaticLauncherIcon)?.foregroundLayer as? StaticIconLayer)
                ?.icon?.let { (it as? BitmapDrawable)?.bitmap }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!FileDragAndDrop.startDrag(view, item, bmp)) {
                onLongClick()
            }
        }
    } else {
        onLongClick
    }

    HitRow(
        title = title,
        overline = "Wikipedia".takeIf { item is Article },
        subtitle = subtitle,
        matchKind = kind,
        highlight = highlight,
        modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow().roundToIntRect() },
        onClick = {
            if (item.preferDetailsOverLaunch) {
                onExpand()
            } else if (!itemVM.launch(context, bounds)) {
                onExpand()
            }
        },
        onLongClick = rowLongClick,
        leading = {
            when (item) {
                is Article -> RowIcon(R.drawable.wikipedia)
                is Website -> RowIcon(R.drawable.public_20px)
                is AppShortcut -> Box {
                    ShapedLauncherIcon(size = HitIconSize, icon = { icon }, shape = HitIconShape)
                    AppBadge(packageName = item.packageName, modifier = Modifier.align(Alignment.BottomEnd))
                }

                else -> ShapedLauncherIcon(
                    size = HitIconSize,
                    icon = { icon },
                    shape = if (item is Contact) CircleShape else HitIconShape,
                )
            }
        },
        trailing = {
            when (item) {
                is Contact -> {
                    val number = item.phoneNumbers.firstOrNull()?.number
                    // The conversation this contact has in a messaging app takes the place of
                    // the row it would otherwise have had. WhatsApp already has its own button.
                    val thread = conversation?.takeIf { number == null || it.packageName !in WhatsAppPackages }
                    if (thread != null) {
                        IconButton(
                            onClick = { itemVM.launchChild(context, thread) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.sms_24px),
                                contentDescription = stringResource(
                                    R.string.search_contact_open_chat,
                                    thread.appName ?: title,
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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

/** The apps a WhatsApp conversation shortcut can come from. */
internal val WhatsAppPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * The app a shortcut belongs to, as a small badge on the corner of the shortcut's own icon. It is
 * ringed in the card's colour so it reads as sitting on top of the icon.
 */
@Composable
internal fun AppBadge(packageName: String?, modifier: Modifier = Modifier, size: Dp = 17.dp) {
    if (packageName == null) return
    val context = LocalContext.current
    val icon = remember(packageName) { context.packageManager.getApplicationIconOrNull(packageName) } ?: return
    val ring = currentSearchGlass().fill.copy(alpha = 1f)
    AsyncImage(
        model = icon,
        contentDescription = null,
        modifier = modifier
            .offset(x = 3.dp, y = 3.dp)
            .size(size)
            .clip(CircleShape)
            .background(ring)
            .padding(1.5.dp)
            .clip(CircleShape),
    )
}

/**
 * The one fact that tells this result from the ones around it: a contact's number, where a file
 * came from and when, when an event is. An app and a shortcut need none: the icon says it.
 */
private fun compactSubtitle(context: android.content.Context, item: SavableSearchable): String? = when (item) {
    is Application, is AppShortcut -> null
    is Contact -> listOfNotNull(
        item.phoneNumbers.firstOrNull()?.number,
        item.organization,
        item.emailAddresses.firstOrNull()?.address,
    ).firstOrNull()

    is File -> fileSubtitle(context, item)

    is CalendarEvent -> item.startTime?.let {
        DateUtils.formatDateTime(
            context,
            it,
            if (item.allDay) DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
            else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
        )
    } ?: item.location?.takeIf { it.isNotBlank() }

    is Article -> item.text
        .replace(HtmlTagsRegex, " ")
        .replace(MultiSpaceRegex, " ")
        .trim()
        // Cut here too: the row shows one line of it, and the text can be a whole article.
        .take(MaxSummaryChars)
        .takeIf { it.isNotEmpty() }

    is Website -> item.url
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')

    is Location -> item.category ?: context.getString(R.string.search_compact_place)
    else -> null
}

/**
 * Where a file is from and the day it is from: "WhatsApp · 15 Nov". Its type is in its icon and
 * its name, and its size tells no two files apart.
 */
internal fun fileSubtitle(context: android.content.Context, file: File): String? {
    val source = FileNames.sourceLabel(file.path) ?: file.owner?.takeIf { it.isNotBlank() }
    val day = file.dateModified?.takeIf { it > 0L }?.let { shortDay(context, it) }
    return listOfNotNull(source, day).joinToString(" · ").takeIf { it.isNotEmpty() }
}

/** A day as short as it can be said: "15 Nov", with the year only when it is not this one. */
internal fun shortDay(context: android.content.Context, timeMillis: Long): String =
    DateUtils.formatDateTime(context, timeMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)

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
