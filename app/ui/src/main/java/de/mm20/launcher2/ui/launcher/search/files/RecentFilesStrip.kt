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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.SearchGlassCard
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling

private val ThumbShape = RoundedCornerShape(14.dp)
private val ThumbGap = 10.dp

/** The rim that stays crisp on any picture, light or dark. */
private val PhotoRim = Color.White.copy(alpha = 0.14f)

private val NameStyle = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
private val TypeStyle = TextStyle(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)

/** How many files the strip offers. Older ones are a search or the Files lens away. */
const val RecentStripFiles = 12

/** The side of one thumbnail on the cover screen, and on the unfolded one. */
internal val RecentTileCover = 80.dp
internal val RecentTileUnfolded = 96.dp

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
    val colors = deckColors()
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .consumeHorizontalScrolling(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(ThumbGap),
    ) {
        items(files, key = { it.id }) { file ->
            RecentTile(file = file, tile = tile, colors = colors)
        }
    }
}

@Composable
private fun RecentTile(
    file: RecentMediaItem,
    tile: Dp,
    colors: DeckColors,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val share = stringResource(R.string.menu_share)
    val flash = rememberCopyFlash(file.id)

    Box(modifier = Modifier.size(tile)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(ThumbShape)
                .background(colors.tile)
                .border(BorderStroke(0.5.dp, if (file.isImage) PhotoRim else colors.tileBorder), ThumbShape)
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
                // Its type, its name and its extension, stacked from the top corner and clear of
                // the copy badge in the bottom one.
                Column(modifier = Modifier.padding(start = 10.dp, top = 10.dp, end = 8.dp)) {
                    Icon(
                        painter = painterResource(file.typeIcon),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.content,
                    )
                    Text(
                        text = file.name.substringBeforeLast('.'),
                        modifier = Modifier.padding(top = 6.dp),
                        style = NameStyle,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = file.name.substringAfterLast('.', "").uppercase().take(5),
                        modifier = Modifier.padding(top = 1.dp),
                        style = TypeStyle,
                        color = colors.contentFaint,
                        maxLines = 1,
                    )
                }
            }
        }
        CopyBadge(
            name = file.name,
            copied = flash.copied,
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
}

private val BadgeShape = RoundedCornerShape(8.dp)

/** Smoked glass dark enough to read on a white screenshot, thin enough not to hide the picture. */
private val BadgeGlass = Color(0xA60B0D12)
private val BadgeRim = Color.White.copy(alpha = 0.24f)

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
) {
    val description = stringResource(R.string.search_file_copy, name)
    val copiedState = stringResource(R.string.search_file_copied)
    val glass by animateColorAsState(if (copied) colors.live else BadgeGlass, tween(140))
    val rim by animateColorAsState(if (copied) Color.Transparent else BadgeRim, tween(140))
    Box(
        modifier = modifier
            .size(36.dp)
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

/** The strip as a card of its own, for the Now stack on the cover screen. */
fun LazyListScope.RecentFilesStripCard(files: List<RecentMediaItem>) {
    if (files.isEmpty()) return
    item(key = "recent-files-strip", contentType = "recent-files-strip") {
        SearchGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(modifier = Modifier.padding(top = 11.dp, bottom = 12.dp)) {
                Text(
                    text = stringResource(R.string.search_recent_strip_title).uppercase(),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 9.dp),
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
