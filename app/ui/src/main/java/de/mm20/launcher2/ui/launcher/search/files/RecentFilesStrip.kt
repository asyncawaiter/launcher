package de.mm20.launcher2.ui.launcher.search.files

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.deckColors

private val ThumbShape = RoundedCornerShape(12.dp)
private val CaptionStyle = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp)
private val TypeStyle = TextStyle(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)

/** How many files the strip offers. Older ones are a search or the Files lens away. */
const val RecentStripFiles = 12

/** The side of one thumbnail on the cover screen, and from where a tile counts as a large one. */
private val CoverTile = 66.dp
private val LargeTile = 80.dp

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
 * The files touched last, side by side: pictures as thumbnails, everything else as its type.
 * Tapping one opens it, holding it shares it, and the button in its corner copies it in one tap.
 *
 * Under a picture is how long ago it was taken, since a camera's or a screenshot's file name says
 * nothing a person reads. Under any other file is its name.
 *
 * @param tile the side of one thumbnail.
 */
@Composable
internal fun RecentFilesStrip(
    files: List<RecentMediaItem>,
    modifier: Modifier = Modifier,
    tile: Dp = CoverTile,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val colors = deckColors()
    val now = remember(files) { System.currentTimeMillis() }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(files, key = { it.id }) { file ->
            RecentTile(file = file, tile = tile, now = now, colors = colors)
        }
    }
}

@Composable
private fun RecentTile(
    file: RecentMediaItem,
    tile: Dp,
    now: Long,
    colors: DeckColors,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val share = stringResource(R.string.menu_share)
    val flash = rememberCopyFlash(file.id)

    Column(modifier = Modifier.width(tile)) {
        Box(modifier = Modifier.size(tile)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(ThumbShape)
                    .background(colors.tile)
                    .border(BorderStroke(0.5.dp, colors.tileBorder), ThumbShape)
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = file.name,
                        onLongClickLabel = share,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            file.share(context)
                        },
                        onClick = { file.open(context) },
                    ),
            ) {
                if (file.isImage) {
                    AsyncImage(
                        model = file.contentUri,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    // The type sits in the top corner, clear of the copy button in the bottom one.
                    Column(modifier = Modifier.padding(start = 9.dp, top = 9.dp)) {
                        Icon(
                            painter = painterResource(file.typeIcon),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = colors.accent,
                        )
                        Text(
                            text = file.name.substringAfterLast('.', "").uppercase().take(5),
                            modifier = Modifier.padding(top = 3.dp),
                            style = TypeStyle,
                            color = colors.contentMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
            CopyBadge(
                name = file.name,
                copied = flash.copied,
                large = tile >= LargeTile,
                colors = colors,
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
        Text(
            text = if (file.isImage) {
                remember(file.dateModifiedSec, now) { JotTimeParser.formatAge(file.dateModifiedSec * 1000L, now) }
            } else {
                file.name.substringBeforeLast('.')
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            style = CaptionStyle,
            color = colors.contentFaint,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The one-tap copy button in the corner of a tile: a small dark disc that reads on any picture,
 * inside a touch target that takes the whole corner but stops short of the tile's middle, so a
 * tap meant to open the file still opens it. For a moment after a copy the disc turns to the
 * accent colour and shows a tick.
 */
@Composable
private fun CopyBadge(
    name: String,
    copied: Boolean,
    large: Boolean,
    colors: DeckColors,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.search_file_copy, name)
    val copiedState = stringResource(R.string.search_file_copied)
    val disc by animateColorAsState(if (copied) colors.accent else Color.Black.copy(alpha = 0.58f), tween(120))
    val rim by animateColorAsState(if (copied) Color.Transparent else Color.White.copy(alpha = 0.22f), tween(120))
    Box(
        modifier = modifier
            .size(if (large) 40.dp else 32.dp)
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
                .padding(4.dp)
                .size(if (large) 28.dp else 24.dp)
                .clip(CircleShape)
                .background(disc)
                .border(BorderStroke(0.5.dp, rim), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CopyGlyph(
                copied = copied,
                tint = Color.White,
                copiedTint = colors.onAccent,
                size = if (large) 15.dp else 13.dp,
            )
        }
    }
}

/** The strip as a card of its own, for the Now stack on the cover screen. */
fun LazyListScope.RecentFilesStripCard(files: List<RecentMediaItem>) {
    if (files.isEmpty()) return
    item(key = "recent-files-strip", contentType = "recent-files-strip") {
        LauncherCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)) {
                Text(
                    text = stringResource(R.string.search_recent_strip_title).uppercase(),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    style = DeckEyebrowStyle,
                    color = deckColors().contentFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The tiles start on the same line as the title above them.
                RecentFilesStrip(
                    files = files.take(RecentStripFiles),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                )
            }
        }
    }
}
