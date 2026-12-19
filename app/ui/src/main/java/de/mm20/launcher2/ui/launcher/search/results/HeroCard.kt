package de.mm20.launcher2.ui.launcher.search.results

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.PanesBridge
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingsIndex
import de.mm20.launcher2.ui.launcher.search.command.ToggleStatus
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.contacts.hasWhatsAppChat
import de.mm20.launcher2.ui.launcher.search.contacts.openWhatsAppChat
import de.mm20.launcher2.ui.launcher.search.deck.SearchGlassCard
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.files.FileClipboard
import de.mm20.launcher2.ui.launcher.search.files.FileDragAndDrop
import de.mm20.launcher2.ui.launcher.search.files.rememberCopyFlash
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import de.mm20.launcher2.ui.launcher.search.rank.EntityFolding
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling
import org.koin.compose.koinInject

/** The picture of a hero card: a little larger than a row's, and cut to the same corner. */
private val HeroIconSize = 46.dp
private val HeroIconShape = RoundedCornerShape(13.dp)

private val HeroChipHeight = 34.dp
private val HeroChipShape = RoundedCornerShape(HeroChipHeight / 2)

private val HeroTitleStyle = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)

private val HeroChipStyle = TextStyle(
    fontSize = 13.sp,
    lineHeight = 17.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.1.sp,
)

/**
 * The one result the query plainly means, as a card of its own in place of the first row: what it
 * is, and under that the things most often done with it, each one tap away. It is two lines of
 * the deck's glass, about 100dp, so the results after it are still on screen.
 *
 * A contact offers a call, a chat and its number; an app its shortcuts; a file opening, copying
 * and sharing it; a setting its switch. Only a result with one of those is drawn as a hero: see
 * [SearchVM.hero].
 *
 * @param onDetails opens the full details of the result in place of the card.
 */
fun LazyListScope.HeroCard(
    hit: SearchHit,
    highlight: Boolean,
    reverse: Boolean,
    viewModel: SearchVM,
    onDetails: () -> Unit,
) {
    item(key = "hero-${hit.id}", contentType = "hero") {
        // The 8dp every card keeps from the next one is on the side away from the search field.
        val gap = if (reverse) Modifier.padding(top = 8.dp) else Modifier.padding(bottom = 8.dp)
        SearchGlassCard(
            modifier = Modifier
                .animateItem()
                .then(gap)
                .fillMaxWidth(),
        ) {
            when (hit) {
                is SearchHit.Item -> when (val item = hit.searchable) {
                    is Contact -> ContactHero(item, highlight, viewModel, onDetails)
                    is Application -> AppHero(item, highlight, viewModel, onDetails)
                    is File -> FileHero(item, highlight, viewModel, onDetails)
                    else -> Unit
                }

                is SearchHit.Setting -> SettingHero(hit, highlight, viewModel)
                else -> Unit
            }
        }
    }
}

/**
 * The two lines every hero card is made of: a header that is the result itself, and a row of
 * actions that scrolls sideways when there are more than fit.
 *
 * @param trailing sits at the end of the header, for the one control that is the result's state.
 */
@Composable
private fun HeroFrame(
    title: AnnotatedString,
    subtitle: String?,
    highlight: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = deckColors()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .enterHighlight(highlight)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(HeroIconSize), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = HeroTitleStyle,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = HitMetaStyle,
                        color = colors.contentMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (highlight) {
                Spacer(Modifier.width(6.dp))
                EnterBadge()
            }
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .consumeHorizontalScrolling()
                .horizontalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/**
 * One thing a hero card can do, as a pill with its name written out.
 *
 * @param primary what a tap on the card itself would do. It is the one solid pill; the others are
 * white glass.
 * @param tint the colour of the glyph, for an action that means something: sky for what is
 * switched on, emerald for what is done.
 */
@Composable
private fun HeroChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    primary: Boolean = false,
    tint: Color = Color.Unspecified,
    glyph: (@Composable () -> Unit)? = null,
) {
    val colors = deckColors()
    val content = if (primary) colors.onCta else colors.content
    Row(
        modifier = modifier
            .height(HeroChipHeight)
            .clip(HeroChipShape)
            .background(if (primary) colors.cta else colors.accentTile)
            .then(if (primary) Modifier else Modifier.border(BorderStroke(0.75.dp, colors.accentBorder), HeroChipShape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = if (icon != null || glyph != null) 10.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            glyph()
            Spacer(Modifier.width(6.dp))
        } else if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (tint != Color.Unspecified) tint else content,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(text = label, style = HeroChipStyle, color = content, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun HeroIcon(item: SavableSearchable, itemVM: SearchableItemVM, shape: Shape = HeroIconShape) {
    val pixels = HeroIconSize.toPixels().toInt()
    LaunchedEffect(item, pixels) { itemVM.init(item, pixels) }
    val icon by itemVM.icon.collectAsState()
    ShapedLauncherIcon(size = HeroIconSize, icon = { icon }, shape = shape)
}

/**
 * A person: who they are and the number that will be used, then Call, WhatsApp, a message and
 * Copy. A conversation folded into the contact is what the message chip opens.
 */
@Composable
private fun ContactHero(
    contact: Contact,
    highlight: Boolean,
    viewModel: SearchVM,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = deckColors()
    val itemVM: SearchableItemVM = listItemViewModel(key = "hero-${contact.key}")
    val callOnTap by itemVM.callOnTap.collectAsStateWithLifecycle(false)
    val name = contact.labelOverride ?: contact.label
    val number = contact.phoneNumbers.firstOrNull()?.number
    val threads = viewModel.conversations.value[contact.key].orEmpty()
    // A conversation in WhatsApp is what the WhatsApp chip opens. Any other one is the message.
    val whatsAppThread = threads.firstOrNull { it.packageName in WhatsAppPackages }
    val thread = threads.firstOrNull { it.packageName !in WhatsAppPackages }
    val canWhatsApp = remember(contact.key, number) { contact.hasWhatsAppChat(context, number) }

    HeroFrame(
        title = matchedTitle(name, ResultKind.Contact, colors.content),
        subtitle = number ?: contact.organization ?: contact.emailAddresses.firstOrNull()?.address,
        highlight = highlight,
        // A tap on the person opens their details, where every number and address is.
        onClick = onDetails,
        onLongClick = onDetails,
        leading = { HeroIcon(contact, itemVM, CircleShape) },
    ) {
        if (number != null) {
            HeroChip(
                label = stringResource(R.string.menu_dial),
                icon = R.drawable.call_20px,
                primary = true,
                onClick = {
                    itemVM.reportUsage(contact)
                    context.tryStartActivity(
                        Intent(if (callOnTap) Intent.ACTION_CALL else Intent.ACTION_DIAL)
                            .setData("tel:${Uri.encode(number)}".toUri())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
            )
        }
        if (whatsAppThread != null || canWhatsApp) {
            // WhatsApp's own mark says which app this opens better than any glyph of ours.
            val logo = remember { context.packageManager.getApplicationIconOrNull(WhatsAppPackages.first()) }
            HeroChip(
                label = stringResource(R.string.search_contact_whatsapp),
                glyph = logo?.let { { AsyncImage(model = it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                onClick = {
                    itemVM.reportUsage(contact)
                    if (whatsAppThread == null || !whatsAppThread.launch(context, null)) {
                        contact.openWhatsAppChat(context, number)
                    }
                },
            )
        }
        if (thread != null || number != null) {
            HeroChip(
                // The app the conversation is in, when it is not plain text messages.
                label = thread?.appName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.search_hero_sms),
                icon = R.drawable.sms_24px,
                onClick = {
                    itemVM.reportUsage(contact)
                    val opened = thread != null && thread.launch(context, null)
                    if (!opened && number != null) {
                        context.tryStartActivity(
                            Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(number)}".toUri())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
            )
        }
        if (number != null) {
            val flash = rememberCopyFlash(contact.key)
            HeroChip(
                label = stringResource(if (flash.copied) R.string.search_file_copied else R.string.search_inspect_copy),
                icon = if (flash.copied) R.drawable.check_20px else R.drawable.content_copy_24px,
                tint = if (flash.copied) colors.live else Color.Unspecified,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    copyToClipboard(context, number)
                    flash.show()
                },
            )
        }
    }
}

/**
 * An app: its name, then the shortcuts into it. The ones the query found come first, and the rest
 * are the app's own. Open in Panes follows when Panes is installed.
 */
@Composable
private fun AppHero(
    app: Application,
    highlight: Boolean,
    viewModel: SearchVM,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    val colors = deckColors()
    val itemVM: SearchableItemVM = listItemViewModel(key = "hero-${app.key}")
    val panesInstalled by viewModel.panesInstalled
    val shortcutRepository: AppShortcutRepository = koinInject()
    val favourites by remember(app.key) {
        shortcutRepository.findMany(
            componentName = app.componentName,
            user = app.user,
            manifest = true,
            dynamic = true,
            pinned = true,
            limit = EntityFolding.MaxAppChips,
        )
    }.collectAsState(emptyList())
    val found = viewModel.heroShortcuts
    val chips = remember(found.toList(), favourites) {
        EntityFolding.appChips(found = found.toList(), favourites = favourites) { it.key }
    }

    HeroFrame(
        title = matchedTitle(app.labelOverride ?: app.label, ResultKind.App, colors.content),
        subtitle = null,
        highlight = highlight,
        onClick = { viewModel.launch(context, SearchHit.Item(app, ResultKind.App)) },
        onLongClick = onDetails,
        leading = { HeroIcon(app, itemVM) },
    ) {
        HeroChip(
            label = stringResource(R.string.search_inspect_open),
            icon = R.drawable.open_in_new_24px,
            primary = true,
            onClick = { viewModel.launch(context, SearchHit.Item(app, ResultKind.App)) },
        )
        for (shortcut in chips) {
            ShortcutChip(shortcut = shortcut, onClick = { itemVM.launchChild(context, shortcut) })
        }
        if (panesInstalled) {
            HeroChip(
                label = stringResource(R.string.search_open_in_panes),
                icon = R.drawable.splitscreen_right_20px,
                onClick = { PanesBridge.openApp(context, app.componentName.packageName) },
            )
        }
    }
}

@Composable
private fun ShortcutChip(shortcut: AppShortcut, onClick: () -> Unit) {
    val itemVM: SearchableItemVM = listItemViewModel(key = "hero-chip-${shortcut.key}")
    val pixels = 20.dp.toPixels().toInt()
    LaunchedEffect(shortcut, pixels) { itemVM.init(shortcut, pixels) }
    val icon by itemVM.icon.collectAsState()
    HeroChip(
        label = shortcut.labelOverride ?: shortcut.label,
        onClick = onClick,
        glyph = { ShapedLauncherIcon(size = 20.dp, icon = { icon }, shape = CircleShape) },
    )
}

/**
 * A file: a picture of it, its name and where it is from, then Open, Copy and Share. Copy puts
 * the file itself on the clipboard, ready to paste into a chat.
 */
@Composable
private fun FileHero(
    file: File,
    highlight: Boolean,
    viewModel: SearchVM,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val colors = deckColors()
    val itemVM: SearchableItemVM = listItemViewModel(key = "hero-${file.key}")
    val name = file.labelOverride ?: file.label
    val path = file.path
    val open = { viewModel.launch(context, SearchHit.Item(file, ResultKind.File)) }
    val subtitle = remember(file.key) { fileSubtitle(context, file) }
    val showsPicture = path != null && (file.mimeType.startsWith("image/") || file.mimeType.startsWith("video/"))
    var previewBitmap by remember(file.key) { mutableStateOf<Bitmap?>(null) }

    HeroFrame(
        title = matchedTitle(name, ResultKind.File, colors.content),
        subtitle = subtitle,
        highlight = highlight,
        onClick = open,
        onLongClick = {
            if (FileDragAndDrop.canDragLocalFile(path, file.isDirectory)) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (!FileDragAndDrop.startDrag(view, file, previewBitmap)) {
                    onDetails()
                }
            } else {
                onDetails()
            }
        },
        leading = {
            if (showsPicture) {
                AsyncImage(
                    model = java.io.File(path.orEmpty()),
                    contentDescription = null,
                    modifier = Modifier
                        .size(HeroIconSize)
                        .clip(HeroIconShape)
                        .background(colors.tile),
                    contentScale = ContentScale.Crop,
                    onSuccess = { state ->
                        previewBitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                    },
                )
            } else {
                HeroIcon(file, itemVM)
            }
        },
    ) {
        HeroChip(
            label = stringResource(R.string.search_inspect_open),
            icon = R.drawable.open_in_new_24px,
            primary = true,
            onClick = open,
        )
        if (path != null && !file.isDirectory) {
            val flash = rememberCopyFlash(file.key)
            HeroChip(
                label = stringResource(if (flash.copied) R.string.search_file_copied else R.string.search_inspect_copy),
                icon = if (flash.copied) R.drawable.check_20px else R.drawable.content_copy_24px,
                tint = if (flash.copied) colors.live else Color.Unspecified,
                onClick = {
                    if (FileClipboard.copyAndReport(context, name, path)) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        flash.show()
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    }
                },
            )
        }
        if (file.canShare) {
            HeroChip(
                label = stringResource(R.string.menu_share),
                icon = R.drawable.share_20px,
                onClick = { runCatching { file.share(context) } },
            )
        }
    }
}

/**
 * A setting: what it is and where it is filed, its switch if it has one that can be flipped from
 * here, and the screen it lives on.
 */
@Composable
private fun SettingHero(
    hit: SearchHit.Setting,
    highlight: Boolean,
    viewModel: SearchVM,
) {
    val context = LocalContext.current
    val colors = deckColors()
    val entry = hit.entry
    val status = rememberToggleStatus(entry.toggle)
    val note = remember(entry.id) { SystemSettingsIndex.destinationNote(context, entry) }
    val run = { viewModel.launch(context, hit) }

    HeroFrame(
        title = matchedTitle(entry.title, ResultKind.Setting, colors.content),
        subtitle = listOfNotNull(entry.category, note.takeUnless { status is ToggleStatus.Ready })
            .joinToString(" · "),
        highlight = highlight,
        onClick = run,
        leading = { RowIcon(entry.iconRes, size = HeroIconSize) },
        trailing = {
            if (status is ToggleStatus.Ready) {
                Switch(
                    checked = status.on,
                    onCheckedChange = { run() },
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .scale(0.86f),
                )
            }
        },
    ) {
        HeroChip(
            label = stringResource(R.string.search_hero_open_screen),
            icon = R.drawable.open_in_new_24px,
            // The switch is what the card is for when there is one. The screen is then second.
            primary = status !is ToggleStatus.Ready,
            onClick = { entry.launch(context) },
        )
        if (status is ToggleStatus.NeedsAccess) {
            HeroChip(
                label = stringResource(R.string.search_toggle_allow),
                icon = R.drawable.lock_24px,
                onClick = { context.tryStartActivity(status.grant) },
            )
        }
    }
}
