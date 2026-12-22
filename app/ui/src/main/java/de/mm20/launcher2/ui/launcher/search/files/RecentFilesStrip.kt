package de.mm20.launcher2.ui.launcher.search.files

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaKind
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.SearchGlassCard
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling
import de.mm20.launcher2.ui.utils.formatFileSize

private val ThumbShape = RoundedCornerShape(14.dp)
private val ThumbGap = 10.dp

/** The rim that stays crisp on any picture, light or dark. */
private val PhotoRim = Color.White.copy(alpha = 0.14f)

private val FileCardNameStyle = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
private val FileCardMetaStyle = TextStyle(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)

private val FileCardWidthCover = 196.dp
private val FileCardWidthUnfolded = 232.dp
private val FileCardHeightCover = 64.dp
private val FileCardHeightUnfolded = 72.dp

/** How many files each recent section (Screenshots / Images / Files) offers in the strip. */
const val RecentStripPerSection = 8

/** The side of one thumbnail on the cover screen, and on the unfolded one. */
internal val RecentTileCover = 84.dp
internal val RecentTileUnfolded = 104.dp

internal data class RecentMediaBuckets<T>(
    val screenshots: List<T>,
    val images: List<T>,
    val files: List<T>,
) {
    val isEmpty: Boolean get() = screenshots.isEmpty() && images.isEmpty() && files.isEmpty()
}

internal fun <T> partitionRecentByKind(
    items: List<T>,
    maxPerBucket: Int = RecentStripPerSection,
    kindOf: (T) -> RecentMediaKind,
): RecentMediaBuckets<T> {
    val screenshots = ArrayList<T>()
    val images = ArrayList<T>()
    val files = ArrayList<T>()
    for (item in items) {
        when (kindOf(item)) {
            RecentMediaKind.Screenshot -> if (screenshots.size < maxPerBucket) screenshots += item
            RecentMediaKind.Image -> if (images.size < maxPerBucket) images += item
            RecentMediaKind.File -> if (files.size < maxPerBucket) files += item
        }
    }
    return RecentMediaBuckets(screenshots = screenshots, images = images, files = files)
}

internal fun partitionRecentMedia(
    items: List<RecentMediaItem>,
    maxPerBucket: Int = RecentStripPerSection,
): RecentMediaBuckets<RecentMediaItem> = partitionRecentByKind(items, maxPerBucket) { it.kind }

@get:DrawableRes
internal val RecentMediaItem.typeIcon: Int
    get() = when {
        isImage -> R.drawable.photo_24px
        mimeType == "application/pdf" -> R.drawable.docs_24px
        mimeType == "application/vnd.android.package-archive" -> R.drawable.android_24px
        mimeType.contains("zip") || mimeType.contains("tar") || mimeType.contains("compressed") ->
            R.drawable.folder_zip_24px

        else -> R.drawable.description_24px
    }

/**
 * The files touched last, as a gallery: pictures as large thumbnails with nothing written under
 * them, everything else as a tile that names itself. Tapping one opens it, holding it shares it,
 * and the badge in its corner copies it in one tap.
 *
 * A picture carries no caption: a camera's or a screenshot's file name says nothing a person
 * reads, and a row of "1h ago" five times over says less. The strip is in order, newest first.
 *
 * @param tile the side of one thumbnail.
 */
@Composable
internal fun RecentFilesStrip(
    files: List<RecentMediaItem>,
    modifier: Modifier = Modifier,
    tile: Dp = RecentTileCover,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = deckColors()

    var pendingDelete by remember { mutableStateOf<RecentMediaItem?>(null) }
    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val item = pendingDelete
        pendingDelete = null
        if (result.resultCode == Activity.RESULT_OK && item != null) {
            LocalFileIndex.remove(item.id)
            LocalFileIndex.refresh(context, force = true)
        }
    }

    val requestDelete: (RecentMediaItem) -> Unit = { item ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        var launched = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val pending = MediaStore.createTrashRequest(
                    context.contentResolver,
                    listOf(item.contentUri),
                    true,
                )
                pendingDelete = item
                trashLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                launched = true
            } catch (_: Exception) {
                pendingDelete = null
            }
        }
        if (!launched) {
            val removed = runCatching {
                context.contentResolver.delete(item.contentUri, null, null) > 0 ||
                    item.filePath?.let { java.io.File(it).delete() } == true
            }.getOrDefault(false)
            if (removed) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                LocalFileIndex.remove(item.id)
                LocalFileIndex.refresh(context, force = true)
            } else {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
            }
        }
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .consumeHorizontalScrolling(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(ThumbGap),
    ) {
        items(files, key = { it.id }) { file ->
            if (file.isImage) {
                RecentImageTile(
                    file = file,
                    tile = tile,
                    colors = colors,
                    onDelete = { requestDelete(file) },
                )
            } else {
                RecentFileTile(file = file, compact = tile <= RecentTileCover, colors = colors)
            }
        }
    }
}

@Composable
private fun RecentImageTile(
    file: RecentMediaItem,
    tile: Dp,
    colors: DeckColors,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val dragLabel = stringResource(R.string.search_file_drag)
    val flash = rememberCopyFlash(file.id)
    var previewBitmap by remember(file.id) { mutableStateOf<Bitmap?>(null) }

    Box(modifier = Modifier.size(tile)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(ThumbShape)
                .background(colors.tile)
                .border(BorderStroke(0.5.dp, PhotoRim), ThumbShape)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = file.name,
                    onLongClickLabel = dragLabel,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!FileDragAndDrop.startDrag(view, file, previewBitmap)) {
                            file.share(context)
                        }
                    },
                    onClick = { file.open(context) },
                ),
        ) {
            val thumbModel = remember(file.filePath, file.contentUri) {
                file.filePath?.let { java.io.File(it) } ?: file.contentUri
            }
            AsyncImage(
                model = thumbModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { state ->
                    previewBitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                },
            )
        }
        // Placed diagonally opposite Copy (TopStart vs BottomEnd) so you never hit Delete by mistake.
        DeleteBadge(
            modifier = Modifier.align(Alignment.TopStart),
            onDelete = onDelete,
        )
        CopyBadge(
            name = file.name,
            copied = flash.copied,
            colors = colors,
            touchSize = 36.dp,
            modifier = Modifier.align(Alignment.BottomEnd),
            onCopy = {
                if (file.copy(context)) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    flash.show()
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                }
            },
        )
    }
}

/**
 * Wide readable card for non-image files (PDFs, docs, archives, APKs): shows the filename across
 * two lines so it is readable at a glance, with a one-tap Share action (since Android keyboards
 * and chat apps like WhatsApp only paste images/text from the clipboard, not binary files).
 */
@Composable
private fun RecentFileTile(
    file: RecentMediaItem,
    compact: Boolean,
    colors: DeckColors,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val shareLabel = stringResource(R.string.menu_share)
    val dragLabel = stringResource(R.string.search_file_drag)
    val stem = remember(file.name) { file.name.substringBeforeLast('.').ifBlank { file.name } }
    val ext = remember(file.name) { file.name.substringAfterLast('.', "").uppercase().take(6) }
    val meta = remember(ext, file.sizeBytes) {
        val size = if (file.sizeBytes > 0L) formatFileSize(context, file.sizeBytes) else ""
        listOf(ext, size).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .width(if (compact) FileCardWidthCover else FileCardWidthUnfolded)
            .height(if (compact) FileCardHeightCover else FileCardHeightUnfolded)
            .clip(ThumbShape)
            .background(colors.tile)
            .border(BorderStroke(0.5.dp, colors.tileBorder), ThumbShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = file.name,
                onLongClickLabel = dragLabel,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!FileDragAndDrop.startDrag(view, file)) {
                        file.share(context)
                    }
                },
                onClick = { file.open(context) },
            )
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(file.typeIcon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stem,
                style = FileCardNameStyle,
                color = colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    modifier = Modifier.padding(top = 2.dp),
                    style = FileCardMetaStyle,
                    color = colors.contentFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = shareLabel,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        file.share(context)
                    },
                )
                .semantics { contentDescription = shareLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.share_20px),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.contentMuted,
            )
        }
    }
}

private val BadgeShape = RoundedCornerShape(8.dp)

/** Smoked glass dark enough to read on a white screenshot, thin enough not to hide the picture. */
private val BadgeGlass = Color(0xA60B0D12)
private val BadgeRim = Color.White.copy(alpha = 0.24f)
private val DeleteTint = Color(0xFFF87171)

/**
 * Trash button tucked into the top-start corner of an image/screenshot tile, diagonally opposite
 * [CopyBadge] so a thumb reaching for Copy never triggers Delete. Invokes Android's native Trash
 * confirmation dialog on API 30+ (30-day Recycle Bin safety net).
 */
@Composable
private fun DeleteBadge(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.menu_delete)
    Box(
        modifier = modifier
            .size(34.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = description,
                onClick = onDelete,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = Modifier
                .padding(6.dp)
                .size(24.dp)
                .clip(BadgeShape)
                .background(BadgeGlass)
                .border(BorderStroke(0.5.dp, BadgeRim), BadgeShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.delete_24px),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = DeleteTint,
            )
        }
    }
}

/**
 * The one-tap copy button in the corner of a tile: a slim badge of smoked glass tucked into the
 * bottom corner, inside a touch target that takes the whole corner but stops short of the tile's
 * middle, so a tap meant to open the file still opens it. For a moment after a copy the badge
 * turns to the colour that means done, and shows a tick.
 */
@Composable
private fun CopyBadge(
    name: String,
    copied: Boolean,
    colors: DeckColors,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    touchSize: Dp = 36.dp,
) {
    val description = stringResource(R.string.search_file_copy, name)
    val copiedState = stringResource(R.string.search_file_copied)
    val glass by animateColorAsState(if (copied) colors.live else BadgeGlass, tween(140))
    val rim by animateColorAsState(if (copied) Color.Transparent else BadgeRim, tween(140))
    Box(
        modifier = modifier
            .size(touchSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onCopy,
            )
            .semantics {
                contentDescription = description
                if (copied) stateDescription = copiedState
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Box(
            modifier = Modifier
                .padding(6.dp)
                .size(24.dp)
                .clip(BadgeShape)
                .background(glass)
                .border(BorderStroke(0.5.dp, rim), BadgeShape),
            contentAlignment = Alignment.Center,
        ) {
            CopyGlyph(
                copied = copied,
                tint = Color.White,
                copiedTint = colors.onLive,
                size = 13.dp,
            )
        }
    }
}

/** The sectioned recent card (Screenshots, Images, Files) for zero-query Search. */
@Composable
internal fun RecentFilesSectionedCard(
    files: List<RecentMediaItem>,
    compact: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val buckets = remember(files.toList()) { partitionRecentMedia(files) }
    if (buckets.isEmpty) return
    val colors = deckColors()
    val sections = listOf(
        R.string.search_recent_screenshots to buckets.screenshots,
        R.string.search_recent_images to buckets.images,
        R.string.search_recent_files to buckets.files,
    ).filter { it.second.isNotEmpty() }

    val tile = if (compact) RecentTileCover else RecentTileUnfolded
    val cardPadY = if (compact) 8.dp else 10.dp
    val eyebrowPadBottom = if (compact) 5.dp else 8.dp
    val dividerPadY = if (compact) 7.dp else 10.dp

    SearchGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = cardPadY)) {
            sections.forEachIndexed { index, (titleRes, sectionFiles) ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = dividerPadY),
                        thickness = 0.5.dp,
                        color = colors.hairline,
                    )
                }
                Text(
                    text = stringResource(titleRes).uppercase(),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = eyebrowPadBottom),
                    style = DeckEyebrowStyle,
                    color = colors.contentFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                RecentFilesStrip(
                    files = sectionFiles,
                    tile = tile,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                )
            }
        }
    }
}

/** LazyList wrapper kept for any caller that embeds the sectioned recent card directly. */
fun LazyListScope.RecentFilesStripCard(files: List<RecentMediaItem>) {
    if (files.isEmpty()) return
    item(key = "recent-files-strip", contentType = "recent-files-strip") {
        RecentFilesSectionedCard(
            files = files,
            compact = true,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}
