package de.mm20.launcher2.ui.launcher.search.inspect

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.icons.IconService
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
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.PanesBridge
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard
import de.mm20.launcher2.ui.launcher.search.contacts.ContactCallButton
import de.mm20.launcher2.ui.launcher.search.contacts.ContactEmailButton
import de.mm20.launcher2.ui.launcher.search.contacts.ContactMessagingActions
import de.mm20.launcher2.ui.launcher.search.deck.DeckIconButton
import de.mm20.launcher2.ui.launcher.search.files.FileClipboard
import de.mm20.launcher2.ui.launcher.search.files.rememberCopyFlash
import de.mm20.launcher2.ui.launcher.search.now.MeetingLinks
import de.mm20.launcher2.ui.utils.formatFileSize
import org.koin.compose.koinInject
import java.util.Locale

/**
 * The right-hand pane of unfolded Search while something is typed: everything known about one
 * result and everything that can be done with it, without opening it.
 *
 * @param pinned the user chose this result. Otherwise the pane follows the best result as the
 * query changes.
 * @param onUnpin goes back to following the best result.
 */
@Composable
internal fun InspectorPane(
    hit: SearchHit,
    pinned: Boolean,
    onUnpin: () -> Unit,
    viewModel: SearchVM,
    modifier: Modifier = Modifier,
) {
    PaneSurface(scrollKey = hit.id, modifier = modifier) {
        val close: @Composable () -> Unit = {
            if (pinned) {
                DeckIconButton(
                    icon = R.drawable.close_20px,
                    contentDescription = stringResource(R.string.search_inspect_unpin),
                    colors = LocalPaneColors.current,
                    onClick = onUnpin,
                )
            }
        }
        when (hit) {
            is SearchHit.Item -> when (val item = hit.searchable) {
                is Application -> AppCard(item, hit, viewModel, close)
                is Contact -> ContactCard(item, hit, viewModel, close)
                is File -> FileCard(item, hit, viewModel, close)
                is CalendarEvent -> EventCard(item, hit, viewModel, close)
                else -> WebCard(item, hit, viewModel, close)
            }

            is SearchHit.Jot -> JotCard(hit.task, viewModel, close)
            is SearchHit.Alert -> AlertCard(hit.item, viewModel, close)
            is SearchHit.Setting -> SettingCard(hit, viewModel, close)
            is SearchHit.Command -> CommandCard(hit, viewModel, close)
            is SearchHit.SaveJot -> SaveJotCard(hit, viewModel, close)
        }
    }
}

/** The icon a result has everywhere else in the launcher. */
@Composable
internal fun SearchableIcon(item: SavableSearchable, size: Dp, modifier: Modifier = Modifier) {
    val iconService: IconService = koinInject()
    val pixels = size.toPixels().toInt()
    val icon by remember(item.key, pixels) { iconService.getIcon(item, pixels) }.collectAsState(null)
    ShapedLauncherIcon(modifier = modifier, size = size, icon = { icon })
}

@Composable
private fun AppCard(
    app: Application,
    hit: SearchHit.Item,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val panesInstalled by viewModel.panesInstalled
    val packageName = app.componentName.packageName

    PaneHeader(
        overline = stringResource(R.string.search_inspect_app),
        title = app.labelOverride ?: app.label,
        subtitle = listOfNotNull(packageName, app.versionName?.let { "v$it" }).joinToString(" · "),
        leading = { SearchableIcon(app, 52.dp) },
        trailing = { close() },
    )
    PaneActions {
        PaneAction(
            icon = R.drawable.open_in_new_24px,
            label = stringResource(R.string.search_inspect_open),
            primary = true,
            onClick = { viewModel.launch(context, hit) },
        )
        PaneAction(
            icon = R.drawable.info_24px,
            label = stringResource(R.string.search_inspect_app_info),
            onClick = { app.openAppDetails(context) },
        )
        if (panesInstalled) {
            PaneAction(
                icon = R.drawable.splitscreen_right_20px,
                label = stringResource(R.string.search_open_in_panes),
                onClick = { PanesBridge.openApp(context, packageName) },
            )
        }
    }

    val shortcutRepository: AppShortcutRepository = koinInject()
    val favoritesService: FavoritesService = koinInject()
    val shortcuts by remember(app.key) {
        shortcutRepository.findMany(
            componentName = app.componentName,
            user = app.user,
            manifest = true,
            dynamic = true,
            pinned = true,
            limit = MaxShortcuts,
        )
    }.collectAsState(emptyList())
    if (shortcuts.isNotEmpty()) {
        PaneSection(title = stringResource(R.string.search_inspect_shortcuts)) {
            PaneTile {
                shortcuts.forEach { shortcut ->
                    ShortcutLine(
                        shortcut = shortcut,
                        onClick = { if (shortcut.launch(context, null)) favoritesService.reportLaunch(shortcut) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutLine(shortcut: AppShortcut, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchableIcon(shortcut, 24.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = shortcut.labelOverride ?: shortcut.label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ContactCard(
    contact: Contact,
    hit: SearchHit.Item,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val favoritesService: FavoritesService = koinInject()
    val used = { favoritesService.reportLaunch(contact) }

    PaneHeader(
        overline = stringResource(R.string.search_inspect_contact),
        title = contact.labelOverride ?: contact.name,
        subtitle = contact.organization,
        leading = { SearchableIcon(contact, 52.dp) },
        trailing = { close() },
    )
    PaneActions {
        PaneAction(
            icon = R.drawable.person_24px,
            label = stringResource(R.string.search_inspect_open_contact),
            primary = true,
            onClick = { viewModel.launch(context, hit) },
        )
    }
    if (contact.phoneNumbers.isNotEmpty()) {
        PaneSection(title = stringResource(R.string.search_inspect_phone)) {
            // One tile per number: the number, then everything that can be done with it.
            contact.phoneNumbers.distinctBy { it.number.filter(Char::isDigit) }.forEach { phone ->
                PaneTile {
                    Text(
                        text = phone.number,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ContactCallButton(phone = phone.number, callOnTap = false, onUsed = used)
                        ContactMessagingActions(contact = contact, phone = phone.number, onUsed = used)
                    }
                }
            }
        }
    }
    if (contact.emailAddresses.isNotEmpty()) {
        PaneSection(title = stringResource(R.string.search_inspect_email)) {
            PaneTile {
                contact.emailAddresses.distinctBy { it.address.lowercase(Locale.ROOT) }.forEach { email ->
                    PaneFact(
                        icon = R.drawable.mail_24px,
                        text = email.address,
                        maxLines = 1,
                        onClick = { copyToClipboard(context, email.address) },
                        trailing = { ContactEmailButton(email = email.address, onUsed = used) },
                    )
                }
            }
        }
    }
    if (contact.postalAddresses.isNotEmpty()) {
        PaneSection(title = stringResource(R.string.search_inspect_address)) {
            PaneTile {
                contact.postalAddresses.forEach { postal ->
                    PaneFact(
                        icon = R.drawable.location_on_24px,
                        text = postal.address,
                        onClick = { openMap(context, postal.address) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileCard(
    file: File,
    hit: SearchHit.Item,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val panesInstalled by viewModel.panesInstalled
    val haptics = LocalHapticFeedback.current
    val path = file.path
    val folder = remember(path) { path?.let { java.io.File(it).parent } }
    val copyFlash = rememberCopyFlash(file.key)

    PaneHeader(
        overline = remember(file.key) { file.getFileType(context) },
        title = file.labelOverride ?: file.label,
        titleLines = 3,
        leading = { SearchableIcon(file, 52.dp) },
        trailing = { close() },
    )
    FilePreview(file)
    PaneActions {
        PaneAction(
            icon = R.drawable.open_in_new_24px,
            label = stringResource(R.string.search_inspect_open),
            primary = true,
            onClick = { viewModel.launch(context, hit) },
        )
        if (file.canShare) {
            PaneAction(
                icon = R.drawable.share_24px,
                label = stringResource(R.string.menu_share),
                onClick = { runCatching { file.share(context) } },
            )
        }
        // Copies the file itself, ready to paste into a chat. Its path is a tap on the folder below.
        if (path != null && !file.isDirectory) {
            PaneAction(
                icon = if (copyFlash.copied) R.drawable.check_20px else R.drawable.content_copy_24px,
                label = stringResource(
                    if (copyFlash.copied) R.string.search_file_copied else R.string.search_inspect_copy
                ),
                primary = copyFlash.copied,
                onClick = {
                    if (FileClipboard.copyAndReport(context, file.labelOverride ?: file.label, path)) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        copyFlash.show()
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    }
                },
            )
        }
        if (folder != null) {
            PaneAction(
                icon = R.drawable.folder_24px,
                label = stringResource(R.string.search_inspect_open_folder),
                onClick = { FileActions.openFolder(context, folder) },
            )
        }
        if (panesInstalled && path != null && !file.isDirectory) {
            PaneAction(
                icon = R.drawable.splitscreen_right_20px,
                label = stringResource(R.string.search_open_in_panes),
                onClick = { FileActions.openInPanes(context, path, file.mimeType) },
            )
        }
    }
    PaneTile {
        if (folder != null) {
            PaneFact(
                icon = R.drawable.folder_24px,
                text = FileActions.displayFolder(folder),
                label = stringResource(R.string.search_inspect_folder),
                onClick = { copyToClipboard(context, path.orEmpty()) },
            )
        }
        if (!file.isDirectory && file.size > 0) {
            PaneFact(
                icon = R.drawable.description_24px,
                text = formatFileSize(context, file.size),
                label = stringResource(R.string.search_inspect_size),
            )
        }
        file.dateModified?.let { modified ->
            PaneFact(
                icon = R.drawable.schedule_24px,
                text = DateUtils.formatDateTime(
                    context,
                    modified,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR or
                            DateUtils.FORMAT_ABBREV_MONTH,
                ),
                label = stringResource(R.string.search_inspect_modified),
            )
        }
    }
}

@Composable
private fun EventCard(
    event: CalendarEvent,
    hit: SearchHit.Item,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val joinUrl = remember(event.key) { MeetingLinks.find(event.location, event.description) }
    val start = event.startTime ?: event.endTime
    val time = remember(event.key, start, event.endTime) {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL or
                (if (event.allDay) 0 else DateUtils.FORMAT_SHOW_TIME)
        DateUtils.formatDateRange(context, start, event.endTime, flags)
    }

    PaneHeader(
        overline = event.calendarName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.search_inspect_event),
        title = event.labelOverride ?: event.label,
        titleLines = 3,
        subtitle = time,
        leading = { PaneBadge(if (joinUrl != null) R.drawable.videocam_24px else R.drawable.event_24px) },
        trailing = { close() },
    )
    PaneActions {
        if (joinUrl != null) {
            PaneAction(
                icon = R.drawable.videocam_24px,
                label = stringResource(R.string.search_inspect_join),
                primary = true,
                onClick = {
                    context.tryStartActivity(
                        Intent(Intent.ACTION_VIEW, joinUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
            )
        }
        PaneAction(
            icon = R.drawable.event_24px,
            label = stringResource(R.string.search_inspect_open_calendar),
            primary = joinUrl == null,
            onClick = { viewModel.launch(context, hit) },
        )
    }
    val location = event.location?.takeIf { it.isNotBlank() }
    if (location != null || event.attendees.isNotEmpty()) {
        PaneTile {
            if (location != null) {
                PaneFact(
                    icon = R.drawable.location_on_24px,
                    text = location,
                    onClick = { event.openLocation(context) },
                )
            }
            if (event.attendees.isNotEmpty()) {
                PaneFact(
                    icon = R.drawable.person_24px,
                    text = event.attendees.joinToString(", "),
                    label = pluralStringResource(
                        R.plurals.search_inspect_attendees,
                        event.attendees.size,
                        event.attendees.size,
                    ),
                    maxLines = 6,
                )
            }
        }
    }
    event.description?.trim()?.takeIf { it.isNotEmpty() }?.let { notes ->
        PaneSection(title = stringResource(R.string.search_inspect_notes)) {
            PaneBody(text = remember(notes) { plainText(notes) })
        }
    }
}

/** Websites, articles and places, and anything else that only knows how to open itself. */
@Composable
private fun WebCard(
    item: SavableSearchable,
    hit: SearchHit.Item,
    viewModel: SearchVM,
    close: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val link = when (item) {
        is Website -> item.url
        is Article -> item.sourceUrl
        is Location -> item.websiteUrl
        else -> null
    }
    val summary = when (item) {
        is Website -> item.description
        is Article -> item.text
        else -> null
    }

    PaneHeader(
        overline = when (item) {
            is Article -> item.sourceName
            is Location -> item.category?.takeIf { it.isNotBlank() } ?: stringResource(R.string.search_inspect_place)
            is AppShortcut -> item.appName ?: stringResource(R.string.search_inspect_shortcut)
            else -> stringResource(R.string.search_inspect_website)
        },
        title = item.labelOverride ?: item.label,
        titleLines = 3,
        subtitle = link.takeIf { item is Website || item is Article },
        leading = { SearchableIcon(item, 52.dp) },
        trailing = { close() },
    )
    PaneActions {
        PaneAction(
            icon = R.drawable.open_in_new_24px,
            label = stringResource(R.string.search_inspect_open),
            primary = true,
            onClick = { viewModel.launch(context, hit) },
        )
        if (item is Location) {
            item.phoneNumber?.takeIf { it.isNotBlank() }?.let { phone ->
                PaneAction(
                    icon = R.drawable.call_24px,
                    label = stringResource(R.string.menu_dial),
                    onClick = {
                        context.tryStartActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri()))
                    },
                )
            }
        }
        if (link != null) {
            if (item is Location) {
                PaneAction(
                    icon = R.drawable.public_24px,
                    label = stringResource(R.string.search_inspect_website),
                    onClick = { context.tryStartActivity(Intent(Intent.ACTION_VIEW, link.toUri())) },
                )
            }
            PaneAction(
                icon = R.drawable.link_24px,
                label = stringResource(R.string.search_inspect_copy_link),
                onClick = { copyToClipboard(context, link) },
            )
        }
        val share: (() -> Unit)? = when {
            item is Website && item.canShare -> ({ item.share(context) })
            item is Article && item.canShare -> ({ item.share(context) })
            else -> null
        }
        if (share != null) {
            PaneAction(
                icon = R.drawable.share_24px,
                label = stringResource(R.string.menu_share),
                onClick = { runCatching { share() } },
            )
        }
    }
    if (item is Location) {
        val coordinates = remember(item.key) {
            String.format(Locale.US, "%.5f, %.5f", item.latitude, item.longitude)
        }
        PaneTile {
            PaneFact(
                icon = R.drawable.location_on_24px,
                text = coordinates,
                label = stringResource(R.string.search_inspect_coordinates),
                onClick = { copyToClipboard(context, coordinates) },
            )
        }
    }
    summary?.trim()?.takeIf { it.isNotEmpty() }?.let { PaneBody(text = remember(it) { plainText(it) }) }
}

private fun openMap(context: Context, address: String) {
    context.tryStartActivity(
        Intent(Intent.ACTION_VIEW, "geo:0,0?q=${android.net.Uri.encode(address)}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

private val htmlTags = Regex("<[^>]{1,200}>")

/** Calendar notes and page summaries often arrive as HTML. Shows them as the text they are. */
internal fun plainText(text: String): String {
    if (!text.contains('<')) return text
    return text
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n")
        .replace(htmlTags, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

private const val MaxShortcuts = 8
