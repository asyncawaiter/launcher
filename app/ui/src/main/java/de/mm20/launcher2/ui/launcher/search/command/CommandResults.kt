package de.mm20.launcher2.ui.launcher.search.command

import androidx.compose.runtime.Composable
import java.time.ZoneId
import java.time.LocalDate
import de.mm20.launcher2.ui.launcher.search.rank.FileRow
import de.mm20.launcher2.ui.launcher.search.rank.EntityFolding
import de.mm20.launcher2.files.FileNames
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.SearchGlassCard
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.files.CopyGlyph
import de.mm20.launcher2.ui.launcher.search.files.FileDragAndDrop
import de.mm20.launcher2.ui.launcher.search.files.rememberCopyFlash
import de.mm20.launcher2.ui.launcher.search.files.typeIcon
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.theme.transparency.transparency
import de.mm20.launcher2.ui.utils.formatFileSize
import org.koin.compose.koinInject

/**
 * Sesame-style inline shortcuts strip right under the #1 matched app when searching.
 */
fun LazyListScope.TopAppInlineShortcuts(
    topApp: Application?,
) {
    if (topApp == null) return
    item(key = "top-app-shortcuts-${topApp.key}") {
        val context = LocalContext.current
        val shortcutRepo: AppShortcutRepository = koinInject()
        val iconService: IconService = koinInject()
        val favoritesService: FavoritesService = koinInject()
        val shortcuts by remember(topApp.key) {
            shortcutRepo.findMany(
                componentName = topApp.componentName,
                user = topApp.user,
                manifest = true,
                dynamic = true,
                pinned = true,
                limit = 4,
            )
        }.collectAsState(emptyList())

        if (shortcuts.isEmpty()) return@item

        val iconSizePx = 20.dp.toPixels().toInt()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (shortcut in shortcuts) {
                val icon by remember(shortcut.key, iconSizePx) {
                    iconService.getIcon(shortcut, iconSizePx)
                }.collectAsState(null)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = MaterialTheme.transparency.surface.coerceAtLeast(0.75f)
                    ),
                    border = BorderStroke(
                        0.5.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (shortcut.launch(context, null)) {
                                favoritesService.reportLaunch(shortcut)
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShapedLauncherIcon(
                            size = 20.dp,
                            shape = CircleShape,
                            icon = { icon },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = shortcut.labelOverride ?: shortcut.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

fun LazyListScope.TimezoneResultCard(
    result: TimezoneResult?,
) {
    if (result == null) return
    item(key = "timezone-result-${result.copyText}") {
        val context = LocalContext.current
        SearchGlassCard(
            // Flush with every other card of the list, and the same 8dp from the next one.
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { copyToClipboard(context, result.copyText) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.schedule_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${result.sourceTimeFormatted} ${result.sourceLabel} → ${result.targetLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = result.offsetDeltaLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = result.targetTimeFormatted,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        text = result.dayShiftLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    )
                }
                FilledTonalButton(
                    onClick = { copyToClipboard(context, result.copyText) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.content_copy_24px),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.search_inspect_copy),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

/** The answer to a date question, with the question it answers. Tapping it copies the answer. */
fun LazyListScope.DateMathResultCard(
    result: DateMathResult?,
) {
    if (result == null) return
    item(key = "date-math-result", contentType = "date-math-result") {
        val context = LocalContext.current
        SearchGlassCard(
            // Flush with every other card of the list, and the same 8dp from the next one.
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { copyToClipboard(context, result.copyText) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.event_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.caption,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = result.headline,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (result.detail != null) {
                        Text(
                            text = result.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                        )
                    }
                }
                FilledTonalButton(
                    onClick = { copyToClipboard(context, result.copyText) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.content_copy_24px),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.search_inspect_copy),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

fun LazyListScope.QuickContactsCard(
    contacts: List<QuickContactItem>,
    showEmptyState: Boolean = false,
) {
    if (contacts.isEmpty() && !showEmptyState) return
    item(key = "quick-contacts-card") {
        val context = LocalContext.current
        val whatsAppIcon = remember {
            context.packageManager.getApplicationIconOrNull("com.whatsapp")
        }
        SearchGlassCard(
            // Flush with every other card of the list, and the same 8dp from the next one.
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            if (contacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.search_quick_contacts_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@SearchGlassCard
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.search_section_quick_contacts).uppercase(),
                    style = DeckEyebrowStyle,
                    color = deckColors().contentFaint,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                    maxLines = 1,
                )
                contacts.forEachIndexed { index, contact ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { contact.openContactCard(context) }
                            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (contact.photoUri != null) {
                            AsyncImage(
                                model = contact.photoUri,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = contact.name.firstOrNull()?.uppercase() ?: "?",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (contact.isStarred) {
                                    Icon(
                                        painter = painterResource(R.drawable.star_24px_filled),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Text(
                                text = contact.phoneNumber,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { contact.call(context) },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.call_20px),
                                    contentDescription = "Call",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(9.dp),
                                )
                            }
                            if (whatsAppIcon != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable { contact.whatsApp(context) },
                                ) {
                                    AsyncImage(
                                        model = whatsAppIcon,
                                        contentDescription = "WhatsApp",
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { contact.sms(context) },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.sms_24px),
                                    contentDescription = "SMS",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(9.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.RecentFilesCard(
    files: List<RecentMediaItem>,
    showEmptyState: Boolean = false,
) {
    if (files.isEmpty() && !showEmptyState) return
    item(key = "recent-files-card") {
        val context = LocalContext.current
        SearchGlassCard(
            // Flush with every other card of the list, and the same 8dp from the next one.
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.search_recent_files_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@SearchGlassCard
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                val sections = remember(files) {
                    val screenshots = files.filter { it.isScreenshot }
                    val images = files.filter { it.isImage && !it.isScreenshot }
                    val docs = files.filter { !it.isImage }
                    listOf(
                        R.string.search_recent_screenshots to screenshots,
                        R.string.search_recent_images to images,
                        R.string.search_recent_files to docs,
                    ).filter { it.second.isNotEmpty() }.map { (titleRes, list) ->
                        titleRes to EntityFolding.groupBursts(
                            files = list,
                            id = { it.id.toString() },
                            isMachineNamed = { FileNames.isMachineGenerated(it.name) },
                            folder = { it.folderHint },
                            modified = { it.dateModifiedSec * 1000L },
                        )
                    }
                }
                // The bursts whose files are listed. A burst is one row until it is opened.
                var openBursts by remember { mutableStateOf(emptySet<String>()) }
                val divider = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                val colors = deckColors()
                sections.forEachIndexed { sectionIndex, (titleRes, rows) ->
                    if (sectionIndex > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 6.dp),
                            thickness = 0.5.dp,
                            color = colors.hairline,
                        )
                    }
                    Text(
                        text = stringResource(titleRes).uppercase(),
                        style = DeckEyebrowStyle,
                        color = colors.contentFaint,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                        maxLines = 1,
                    )
                    rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(color = divider)
                        when (row) {
                            is FileRow.Single -> RecentFileRow(row.file)
                            is FileRow.Burst -> {
                                val open = row.key in openBursts
                                RecentBurstRow(
                                    burst = row,
                                    open = open,
                                    onToggle = { openBursts = if (open) openBursts - row.key else openBursts + row.key },
                                )
                                if (open) {
                                    row.files.forEach { file ->
                                        HorizontalDivider(color = divider)
                                        RecentFileRow(file)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One recent file: open on tap, long-press to drag across apps, with copy and share on the row. */
@Composable
private fun RecentFileRow(file: RecentMediaItem) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val flash = rememberCopyFlash(file.id)
    val copyLabel = stringResource(R.string.search_file_copy, file.name)
    val copiedLabel = stringResource(R.string.search_file_copied)
    val dragLabel = stringResource(R.string.search_file_drag)
    var previewBitmap by remember(file.id) { mutableStateOf<Bitmap?>(null) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = file.name,
                onLongClickLabel = dragLabel,
                onClick = { file.open(context) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!FileDragAndDrop.startDrag(view, file, previewBitmap)) {
                        file.share(context)
                    }
                },
            )
            .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (file.mimeType.startsWith("image/")) {
            AsyncImage(
                model = file.contentUri,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                onSuccess = { state ->
                    previewBitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                },
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(file.typeIcon),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${file.folderHint} · ${formatFileSize(context, file.sizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Images copy straight to the clipboard for pasting into chats; binary files (PDFs,
        // archives, etc.) cannot be pasted from the clipboard on Android, so Share is the action.
        if (file.isImage) {
            IconButton(
                onClick = {
                    if (file.copy(context)) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        flash.show()
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    }
                },
                modifier = Modifier.size(44.dp),
            ) {
                CopyGlyph(
                    copied = flash.copied,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    copiedTint = deckColors().live,
                    size = 18.dp,
                    modifier = Modifier.semantics {
                        contentDescription = copyLabel
                        if (flash.copied) stateDescription = copiedLabel
                    },
                )
            }
        }
        IconButton(onClick = { file.share(context) }, modifier = Modifier.size(44.dp)) {
            Icon(
                painter = painterResource(R.drawable.share_20px),
                contentDescription = stringResource(R.string.menu_share),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A run of files a program named, from one folder and one day, as a single row: a day's
 * screenshots are one line of the list until they are asked for.
 */
@Composable
private fun RecentBurstRow(burst: FileRow.Burst<RecentMediaItem>, open: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val first = burst.files.first()
    val state = stringResource(if (open) R.string.search_burst_collapse else R.string.search_burst_expand)
    val day = remember(burst.key) {
        DateUtils.formatDateTime(
            context,
            LocalDate.ofEpochDay(burst.day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (first.mimeType.startsWith("image/")) {
            AsyncImage(
                model = first.contentUri,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.folder_24px),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.search_burst_title, burst.files.size, burst.files.size),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${burst.folder} · $day",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painter = painterResource(
                if (open) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px
            ),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

