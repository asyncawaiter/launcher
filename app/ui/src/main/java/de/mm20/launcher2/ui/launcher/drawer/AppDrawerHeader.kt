package de.mm20.launcher2.ui.launcher.drawer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.Tag
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckPill
import de.mm20.launcher2.ui.launcher.search.deck.DeckPillSize
import de.mm20.launcher2.ui.launcher.search.deck.FavoritesGlyph
import de.mm20.launcher2.ui.launcher.search.deck.TagGlyph
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/** The deck is one row from this width on: the search pill, filters, profiles, and edit button. */
private val SingleRowMinWidth = 680.dp

/** Matches SearchBottomDeck's sheet hardware so Search and App Drawer feel like one surface. */
private val SheetCorner = 20.dp
private val SheetShape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)

/** The same command pill that anchors Search: thumb-sized, round, with a crisp hairline rim. */
private val SearchPillHeight = 46.dp
private val SearchPillShape = RoundedCornerShape(23.dp)
private val ActionButtonShape = RoundedCornerShape(15.dp)
private val PillGap = 6.dp

/**
 * Bottom ergonomic control deck for the app drawer, resting right above the navigation bar on the
 * same obsidian sheet hardware as `SearchBottomDeck`, so every filter, profile toggle, search
 * entry, and edit control sits directly under the thumb.
 *
 * On the cover screen it stacks two rows (filters on top, Search + Edit on the bottom row closest
 * to the thumb). Unfolded there is room for all controls in one balanced bottom bar.
 *
 * @param bottomInset the height of the navigation bar, which the obsidian sheet extends behind.
 * @param startInset room for a display cutout or curved edge at the start, and [endInset] the end.
 */
@Composable
internal fun AppDrawerDeck(
    filter: DrawerFilter,
    tags: List<Tag>,
    showFavorites: Boolean,
    profiles: List<Profile>,
    colors: DeckColors,
    bottomInset: Dp,
    startInset: Dp,
    endInset: Dp,
    contentMaxWidth: Dp,
    onSelect: (DrawerFilter) -> Unit,
    onLongPressTag: (Tag) -> Unit,
    onOpenSearch: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SheetShape)
            .background(colors.deck)
            .drawerDeckTopEdge(colors.headerEdge)
            .padding(bottom = bottomInset),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .padding(start = startInset, end = endInset),
        ) {
            val filters: @Composable RowScope.(labelledProfiles: Boolean) -> Unit = { labelledProfiles ->
                FilterPills(
                    filter = filter,
                    tags = tags,
                    showFavorites = showFavorites,
                    colors = colors,
                    onSelect = onSelect,
                    onLongPressTag = onLongPressTag,
                    modifier = Modifier.weight(1f),
                )
                if (profiles.isNotEmpty()) {
                    Spacer(
                        Modifier
                            .padding(horizontal = PillGap)
                            .width(1.dp)
                            .height(20.dp)
                            .background(colors.divider)
                    )
                    ProfilePills(
                        filter = filter,
                        profiles = profiles,
                        labelled = labelledProfiles,
                        colors = colors,
                        onSelect = onSelect,
                    )
                }
            }

            if (maxWidth >= SingleRowMinWidth) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchJumpPill(
                        colors = colors,
                        onClick = onOpenSearch,
                        modifier = Modifier.width(300.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    filters(true)
                    Spacer(Modifier.width(8.dp))
                    DeckActionButton(
                        icon = R.drawable.edit_20px,
                        description = stringResource(R.string.menu_item_edit_favs),
                        colors = colors,
                        onClick = onEdit,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        filters(false)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SearchJumpPill(
                            colors = colors,
                            onClick = onOpenSearch,
                            modifier = Modifier.weight(1f),
                        )
                        DeckActionButton(
                            icon = R.drawable.edit_20px,
                            description = stringResource(R.string.menu_item_edit_favs),
                            colors = colors,
                            onClick = onEdit,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hairline along the deck's rounded top edge, fading smoothly down the corners — mirrors
 * `SearchBottomDeck`'s top edge so both bottom sheets feel like one piece of hardware.
 */
private fun Modifier.drawerDeckTopEdge(color: Color): Modifier = drawWithCache {
    val stroke = 0.5.dp.toPx()
    val half = stroke / 2f
    val corner = SheetCorner.toPx()
    val edge = Path().apply {
        addRoundRect(
            RoundRect(
                left = half,
                top = half,
                right = size.width - half,
                bottom = size.height + corner,
                topLeftCornerRadius = CornerRadius(corner),
                topRightCornerRadius = CornerRadius(corner),
            )
        )
    }
    val fade = Brush.verticalGradient(0f to color, 1f to Color.Transparent, startY = 0f, endY = corner * 1.5f)
    onDrawWithContent {
        drawContent()
        drawPath(edge, fade, style = Stroke(stroke))
    }
}

/**
 * Matches Search's command pill: tapping leaves the drawer for Search with the keyboard up.
 */
@Composable
private fun SearchJumpPill(
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(SearchPillHeight)
            .clip(SearchPillShape)
            .background(colors.field)
            .border(0.75.dp, colors.fieldBorder, SearchPillShape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.app_drawer_open_search),
                onClick = onClick,
            )
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.search_24px),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(11.dp))
        Text(
            text = stringResource(R.string.app_drawer_search_hint),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                lineHeight = 21.sp,
                letterSpacing = 0.1.sp,
            ),
            color = colors.contentFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Reachable obsidian glass action key matching the height of the search pill beside it. */
@Composable
private fun DeckActionButton(
    @DrawableRes icon: Int,
    description: String,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(SearchPillHeight)
            .clip(ActionButtonShape)
            .background(colors.tile)
            .border(BorderStroke(0.5.dp, colors.tileBorder), ActionButtonShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = colors.contentMuted,
        )
    }
}

/**
 * All, favorites, and one pill per pinned tag, in a row that scrolls sideways only when needed.
 *
 * While scrollable, the row keeps sideways drags so reaching the last tag never slides the drawer
 * away; when everything fits, sideways drags pass straight through to swipe back to Home.
 */
@Composable
private fun FilterPills(
    filter: DrawerFilter,
    tags: List<Tag>,
    showFavorites: Boolean,
    colors: DeckColors,
    onSelect: (DrawerFilter) -> Unit,
    onLongPressTag: (Tag) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val canScroll by remember(scrollState) {
        derivedStateOf { scrollState.canScrollForward || scrollState.canScrollBackward }
    }
    // Back at All, which every visit starts on, the row is back at its start too.
    LaunchedEffect(filter) {
        if (filter == DrawerFilter.All) scrollState.scrollTo(0)
    }
    Row(
        modifier = modifier
            .then(if (canScroll) Modifier.consumeAllScrolling() else Modifier)
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(PillGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeckPill(
            label = stringResource(R.string.app_drawer_filter_all),
            selected = filter == DrawerFilter.All,
            colors = colors,
            onClick = { onSelect(DrawerFilter.All) },
        )
        if (showFavorites) {
            DeckPill(
                label = stringResource(R.string.favorites),
                selected = filter == DrawerFilter.Favorites,
                colors = colors,
                onClick = { onSelect(DrawerFilter.Favorites) },
                glyph = { FavoritesGlyph(size = DeckPillSize.Regular.glyph, tint = it) },
            )
        }
        tags.forEach { tag ->
            val selected = filter == DrawerFilter.Tagged(tag.tag)
            DeckPill(
                label = tag.labelOverride ?: tag.tag,
                selected = selected,
                colors = colors,
                // A second tap on a tag lets go of it.
                onClick = { onSelect(if (selected) DrawerFilter.All else DrawerFilter.Tagged(tag.tag)) },
                onLongClick = { onLongPressTag(tag) },
                glyph = { TagGlyph(tag = tag, size = DeckPillSize.Regular.glyph, tint = it) },
            )
        }
    }
}

/**
 * Work profile and private space toggles, pinned at the trailing end of the filter row so they
 * never scroll out of reach. Icon-only on Cover, labelled when unfolded.
 */
@Composable
private fun ProfilePills(
    filter: DrawerFilter,
    profiles: List<Profile>,
    labelled: Boolean,
    colors: DeckColors,
    onSelect: (DrawerFilter) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PillGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        profiles.forEach { profile ->
            val selected = filter == DrawerFilter.OfProfile(profile.type)
            val name = stringResource(profile.type.labelRes)
            DeckPill(
                label = name.takeIf { labelled },
                description = name,
                selected = selected,
                colors = colors,
                onClick = { onSelect(if (selected) DrawerFilter.All else DrawerFilter.OfProfile(profile.type)) },
                glyph = { tint ->
                    Icon(
                        painter = painterResource(profile.type.iconRes(selected)),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = tint,
                    )
                },
            )
        }
    }
}

internal val Profile.Type.labelRes: Int
    get() = when (this) {
        Profile.Type.Personal, Profile.Type.Clone -> R.string.apps_profile_main
        Profile.Type.Work -> R.string.apps_profile_work
        Profile.Type.Private -> R.string.apps_profile_private
    }

@DrawableRes
private fun Profile.Type.iconRes(selected: Boolean): Int = when (this) {
    Profile.Type.Personal, Profile.Type.Clone -> if (selected) R.drawable.person_24px_filled else R.drawable.person_24px
    Profile.Type.Work -> if (selected) R.drawable.enterprise_24px_filled else R.drawable.enterprise_24px
    Profile.Type.Private -> if (selected) R.drawable.encrypted_24px_filled else R.drawable.encrypted_24px
}
