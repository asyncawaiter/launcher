package de.mm20.launcher2.ui.launcher.search.files

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem

private val ThumbShape = RoundedCornerShape(12.dp)

/** How many files the strip offers. Older ones are a search or the Files lens away. */
const val RecentStripFiles = 12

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
 * Tapping one opens it; holding it shares it.
 *
 * @param tile the side of one thumbnail.
 */
@Composable
internal fun RecentFilesStrip(
    files: List<RecentMediaItem>,
    modifier: Modifier = Modifier,
    tile: Dp = 60.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val share = stringResource(R.string.menu_share)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(files, key = { it.id }) { file ->
            Column(
                modifier = Modifier
                    .width(tile)
                    .clip(ThumbShape)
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
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (file.isImage) {
                    AsyncImage(
                        model = file.contentUri,
                        contentDescription = null,
                        modifier = Modifier
                            .size(tile)
                            .clip(ThumbShape)
                            .background(LocalContentColor.current.copy(alpha = 0.08f)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(tile)
                            .clip(ThumbShape)
                            .background(LocalContentColor.current.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                painter = painterResource(file.typeIcon),
                                contentDescription = null,
                                modifier = Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = file.name.substringAfterLast('.', "").uppercase().take(5),
                                modifier = Modifier.padding(top = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalContentColor.current.copy(alpha = 0.7f),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    text = file.name,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalContentColor.current.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
                .padding(bottom = 6.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.search_recent_strip_title),
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RecentFilesStrip(
                    files = files.take(RecentStripFiles),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                )
            }
        }
    }
}
