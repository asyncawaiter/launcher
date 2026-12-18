package de.mm20.launcher2.ui.launcher.search.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Tag
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.search.deck.DeckPill
import de.mm20.launcher2.ui.launcher.search.deck.DeckPillSize
import de.mm20.launcher2.ui.launcher.search.deck.FavoritesGlyph
import de.mm20.launcher2.ui.launcher.search.deck.TagGlyph
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.deck.searchGlass
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling
import kotlin.math.floor

/** The icon of one item in the strip, whatever size the user's grid draws them at. */
private const val QuickIconSize = 42

/** One line under each icon. */
private val QuickLabel = TextStyle(fontSize = 11.sp, lineHeight = 14.sp)

/** The pills are the card's heading, this tall, with this much air before the icons. */
private val HeaderHeight = 28.dp
private val HeaderGap = 6.dp

/** The row of icons is at least this tall, which is what it comes to at the default font size. */
private val StripMinHeight = 66.dp

/** The card's own padding above the pills and below the icons, and the icons' margin at each end. */
private val CardPadding = 10.dp
private val StripMargin = 6.dp

/** An item's slot is never narrower than this, and never wider than [MaxSlotWidth] when all fit. */
internal const val MinSlotWidth = 56f
internal const val MaxSlotWidth = 64f

/**
 * How wide each of [count] items is in a strip [available] wide, in the same unit as [available].
 *
 * When they all fit they share the width, up to [MaxSlotWidth] each. When they do not, the slot
 * is sized so the strip ends half way through an item: the cut-off icon says there is more to
 * the side, and no sliver of one is left looking like a mistake.
 */
internal fun quickAccessSlotWidth(available: Float, count: Int): Float {
    if (count <= 0 || available <= MinSlotWidth) return MinSlotWidth
    val fits = floor(available / MinSlotWidth).toInt()
    if (count <= fits) return (available / count).coerceAtMost(MaxSlotWidth)
    val whole = floor(available / MinSlotWidth - 0.5f).coerceAtLeast(1f)
    return available / (whole + 0.5f)
}

/**
 * Quick access to the favourites and the pinned tags, as one short card in the results of Search.
 */
fun LazyListScope.SearchFavorites(
    favorites: List<SavableSearchable>,
    pinnedTags: List<Tag>,
    selectedTag: String?,
    onSelectTag: (String?) -> Unit,
    editButton: Boolean,
    reverse: Boolean,
    showFavoritesTab: Boolean = false,
) {
    if (!showFavoritesTab && pinnedTags.isEmpty() && !editButton) {
        item(key = "favorites") {}
        return
    }
    item(key = "favorites", contentType = "favorites") {
        CompactTaggedQuickAccess(
            favorites = favorites,
            pinnedTags = pinnedTags,
            selectedTag = selectedTag,
            onSelectTag = onSelectTag,
            editButton = editButton,
            showFavoritesTab = showFavoritesTab,
            modifier = Modifier.padding(
                top = if (reverse) 8.dp else 0.dp,
                bottom = if (reverse) 0.dp else 8.dp,
            ),
        )
    }
}

/**
 * The favourites and tagged items as a card about 120dp tall, whatever is in it: a slim row of
 * tag pills for a heading, and under it one row of icons that scrolls sideways. Six apps under a
 * tag and sixteen take the same room, and there is never a second, half-empty row.
 *
 * It is cut from the same glass as every other card of Search.
 *
 * An icon is an ordinary [GridItem] at a smaller size, so a tap launches, a long press opens the
 * same popup, and badges and custom icons are what they are everywhere else.
 */
@Composable
internal fun CompactTaggedQuickAccess(
    favorites: List<SavableSearchable>,
    pinnedTags: List<Tag>,
    selectedTag: String?,
    onSelectTag: (String?) -> Unit,
    editButton: Boolean,
    showFavoritesTab: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = deckColors()
    val sheetManager = LocalBottomSheetManager.current
    // The row keys its cells by item, and a key may not be used twice.
    val items = remember(favorites) { favorites.distinctBy { it.key } }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .searchGlass()
            .padding(vertical = CardPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = HeaderGap)
                .height(HeaderHeight)
                .padding(start = CardPadding, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .consumeHorizontalScrolling()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showFavoritesTab) {
                    DeckPill(
                        label = stringResource(R.string.favorites),
                        selected = selectedTag == null,
                        colors = colors,
                        size = DeckPillSize.Slim,
                        onClick = { onSelectTag(null) },
                        glyph = { FavoritesGlyph(size = DeckPillSize.Slim.glyph, tint = it) },
                    )
                }
                pinnedTags.forEach { tag ->
                    val selected = selectedTag == tag.tag
                    DeckPill(
                        label = tag.labelOverride ?: tag.tag,
                        selected = selected,
                        colors = colors,
                        size = DeckPillSize.Slim,
                        // With a favourites pill to fall back on, a second tap lets go of the tag.
                        onClick = { onSelectTag(if (selected && showFavoritesTab) null else tag.tag) },
                        onLongClick = { sheetManager.showEditTagSheet(tag.tag) },
                        glyph = { TagGlyph(tag = tag, size = DeckPillSize.Slim.glyph, tint = it) },
                    )
                }
            }
            if (editButton) {
                val editLabel = stringResource(R.string.menu_item_edit_favs)
                Box(
                    modifier = Modifier
                        .size(HeaderHeight)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = editLabel) {
                            sheetManager.showEditFavoritesSheet()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit_20px),
                        contentDescription = editLabel,
                        modifier = Modifier.size(16.dp),
                        tint = colors.contentFaint,
                    )
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StripMinHeight)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(
                        when {
                            !showFavoritesTab && selectedTag == null -> R.string.favorites_empty_no_tags
                            selectedTag == null -> R.string.favorites_empty
                            else -> R.string.favorites_empty_tag
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.contentFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            val rowState = rememberLazyListState()
            // A step back from the icons, which are what the eye is meant to land on.
            val labelColor = colors.content.copy(alpha = 0.82f)
            // Another tag is another row: it starts at its first app.
            LaunchedEffect(selectedTag) { rowState.scrollToItem(0) }
            val grid = LocalGridSettings.current
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StripMinHeight),
            ) {
                val slot = quickAccessSlotWidth((maxWidth - StripMargin * 2).value, items.size).dp
                CompositionLocalProvider(LocalGridSettings provides grid.copy(iconSize = QuickIconSize)) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeHorizontalScrolling(),
                        state = rowState,
                        contentPadding = PaddingValues(horizontal = StripMargin),
                    ) {
                        items(items, key = { it.key }, contentType = { "quick-access" }) { item ->
                            GridItem(
                                modifier = Modifier.width(slot),
                                item = item,
                                showLabels = true,
                                labelStyle = QuickLabel,
                                labelColor = labelColor,
                                iconPadding = 1.5.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
