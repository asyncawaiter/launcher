package de.mm20.launcher2.ui.launcher.drawer

import androidx.annotation.DrawableRes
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

/** The header is one row from this width on: the search pill, the filters, then the profiles. */
private val SingleRowMinWidth = 680.dp

/** The same command pill that heads Search: as tall, as round, with the same hairline. */
private val SearchPillHeight = 48.dp
private val SearchPillShape = RoundedCornerShape(24.dp)
private val PillGap = 6.dp

/**
 * The top of the app drawer, docked under the status bar on the same obsidian glass as the header
 * of Search, and finished with the same single hairline along its bottom edge.
 *
 * On the cover screen it is two rows: the way into Search and the edit button, then the filters.
 * Unfolded there is room for all of it on one.
 *
 * @param topInset the height of the status bar, which the glass runs up behind.
 * @param startInset room for a display cutout or curved edge at the start, and [endInset] the end.
 */
@Composable
internal fun AppDrawerHeader(
    filter: DrawerFilter,
    tags: List<Tag>,
    showFavorites: Boolean,
    profiles: List<Profile>,
    colors: DeckColors,
    topInset: Dp,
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
            .background(colors.background)
            .padding(top = topInset),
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
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchJumpPill(
                        colors = colors,
                        onClick = onOpenSearch,
                        modifier = Modifier.width(300.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    filters(true)
                    Spacer(Modifier.width(2.dp))
                    HeaderIconButton(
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
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SearchJumpPill(
                            colors = colors,
                            onClick = onOpenSearch,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(2.dp))
                        HeaderIconButton(
                            icon = R.drawable.edit_20px,
                            description = stringResource(R.string.menu_item_edit_favs),
                            colors = colors,
                            onClick = onEdit,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        filters(false)
                    }
                }
            }
        }
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.headerEdge)
        )
    }
}

/**
 * What looks like the search field of Search and is the way to it: a tap leaves the drawer for
 * Search with the keyboard up.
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
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.1.sp,
            ),
            color = colors.contentFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A quiet icon in a round target, the height of the search pill beside it. */
@Composable
private fun HeaderIconButton(
    @DrawableRes icon: Int,
    description: String,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(SearchPillHeight)
            .clip(SearchPillShape)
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
 * All, the favourites and one pill per pinned tag, in a row that scrolls sideways when they do
 * not fit.
 *
 * While it can scroll, the row keeps every sideways drag that starts on it, including the part
 * left over at either end, so reaching the last tag never starts to slide the drawer away. A row
 * that fits has nothing to scroll and lets the drag through to the page.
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
 * The work profile and the private space, kept at the end of the header where they cannot scroll
 * out of reach. Icons alone on the cover screen, named when there is room.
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
        Profile.Type.Personal -> R.string.apps_profile_main
        Profile.Type.Work -> R.string.apps_profile_work
        Profile.Type.Private -> R.string.apps_profile_private
    }

@DrawableRes
private fun Profile.Type.iconRes(selected: Boolean): Int = when (this) {
    Profile.Type.Personal -> if (selected) R.drawable.person_24px_filled else R.drawable.person_24px
    Profile.Type.Work -> if (selected) R.drawable.enterprise_24px_filled else R.drawable.enterprise_24px
    Profile.Type.Private -> if (selected) R.drawable.encrypted_24px_filled else R.drawable.encrypted_24px
}
