package de.mm20.launcher2.ui.launcher.drawer

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.SearchSurfaces
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded

/** Air between two rows of apps, on top of what each cell keeps around its icon. */
private val RowGap = 6.dp

/** The grid's own margin on each side, above its first row, and below its last row. */
private val GridMargin = 6.dp
private val GridTop = 8.dp
private val GridBottom = 18.dp
private val BottomVeilHeight = 18.dp

/** Below this many rows of apps everything is in view at once, and a rail would be decoration. */
private const val MinRowsForRail = 4

private val ActionShape = RoundedCornerShape(11.dp)

/**
 * The app drawer: a header docked under the status bar, and under it every app in the user's own
 * grid, with an A–Z rail down the trailing edge.
 *
 * The grid scrolls up and down and nothing else, so a sideways drag anywhere on it is the page's
 * to take, which is how the drawer is swiped back to the home screen.
 *
 * @param gridState owned by the caller, which puts the grid back at its top between visits.
 * @param insets the system bars and cutouts to keep clear of.
 * @param onOpenSearch leaves the drawer for Search, ready to type.
 */
@Composable
internal fun AppDrawer(
    viewModel: AppDrawerVM,
    gridState: LazyGridState,
    insets: PaddingValues,
    contentMaxWidth: Dp,
    userScrollEnabled: Boolean,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = deckColors()
    val layoutDirection = LocalLayoutDirection.current
    val sheetManager = LocalBottomSheetManager.current
    val isUnfolded = LocalIsUnfolded.current
    val foldableSettings = LocalFoldableSettings.current
    val grid = LocalGridSettings.current

    val filter by viewModel.filter.collectAsState()
    val content by viewModel.content.collectAsState()
    val tags by viewModel.pinnedTags.collectAsState()
    val showFavorites by viewModel.showFavoritesTab.collectAsState(false)
    val profiles by viewModel.extraProfiles.collectAsState(emptyList())
    val profileStates by viewModel.profileStates.collectAsState(emptyMap())
    val canLockProfiles by viewModel.hasProfilesPermission.collectAsState(false)

    // The favourites are as many as fill the same rows they fill everywhere else.
    LaunchedEffect(
        grid.columnCount,
        isUnfolded,
        foldableSettings.separateLayout,
        foldableSettings.unfoldedFavoritesFrequentlyUsedRows,
    ) {
        viewModel.updateLayoutOverrides(
            columns = grid.columnCount,
            frequentlyUsedRows = if (isUnfolded && foldableSettings.separateLayout) {
                foldableSettings.unfoldedFavoritesFrequentlyUsedRows
            } else {
                null
            },
        )
    }

    // Another filter is another list: it starts at its top.
    LaunchedEffect(filter) { gridState.requestScrollToItem(0) }

    val topInset = insets.calculateTopPadding()
    val bottomInset = insets.calculateBottomPadding()
    val startInset = insets.calculateStartPadding(layoutDirection)
    val endInset = insets.calculateEndPadding(layoutDirection)

    // Only ever the list that was made for the filter that is picked.
    val shown = content.takeIf { it.filter == filter && it.loaded }
    val profile = (filter as? DrawerFilter.OfProfile)?.let { picked ->
        profiles.firstOrNull { it.type == picked.type }
    }
    val locked = profile != null && profileStates[profile.type]?.locked == true

    SearchSurfaces {
        Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .padding(start = startInset, end = endInset),
            ) {
                when {
                    profile != null && locked -> ProfileLocked(
                        profile = profile,
                        canUnlock = canLockProfiles,
                        colors = colors,
                        onUnlock = { viewModel.setProfileLock(profile, false) },
                        modifier = Modifier.padding(top = topInset),
                    )

                    shown == null -> Unit

                    shown.index.items.isEmpty() -> EmptyDrawer(
                        filter = filter,
                        colors = colors,
                        modifier = Modifier.padding(top = topInset),
                    )

                    else -> DrawerGrid(
                        listKey = filter,
                        index = shown.index,
                        // The rail is for a long alphabetical list: all apps, or a profile's.
                        alphabetical = filter == DrawerFilter.All || filter is DrawerFilter.OfProfile,
                        lockable = profile?.takeIf { canLockProfiles },
                        onLock = { profile?.let { viewModel.setProfileLock(it, true) } },
                        gridState = gridState,
                        columns = grid.columnCount.coerceAtLeast(1),
                        showLabels = grid.showLabels,
                        topInset = topInset,
                        userScrollEnabled = userScrollEnabled,
                        colors = colors,
                    )
                }
            }

            AppDrawerDeck(
                filter = filter,
                tags = tags,
                showFavorites = showFavorites,
                profiles = profiles,
                colors = colors,
                bottomInset = bottomInset,
                startInset = startInset,
                endInset = endInset,
                contentMaxWidth = contentMaxWidth,
                onSelect = { viewModel.select(it) },
                onLongPressTag = { sheetManager.showEditTagSheet(it.tag) },
                onOpenSearch = onOpenSearch,
                onEdit = { sheetManager.showEditFavoritesSheet() },
            )
        }
    }
}

/**
 * @param listKey names the list being shown, so a different one can fade in.
 * @param alphabetical whether [index] is long and sorted, and so worth a rail.
 * @param lockable the profile whose apps these are, if it can be locked from here.
 */
@Composable
private fun DrawerGrid(
    listKey: Any,
    index: AlphaIndex<SavableSearchable>,
    alphabetical: Boolean,
    lockable: Profile?,
    onLock: () -> Unit,
    gridState: LazyGridState,
    columns: Int,
    showLabels: Boolean,
    topInset: Dp,
    userScrollEnabled: Boolean,
    colors: DeckColors,
) {
    val items = index.items
    val showRail = alphabetical && index.sections.size >= 2 && items.size > columns * MinRowsForRail
    // The row that locks a profile comes before the apps, and so before every index into them.
    val leading = if (lockable != null) 1 else 0

    // The letter a jump went to stays marked until the grid is scrolled by hand: the last letters
    // can never reach the top of the grid, so where it rests says nothing about what was asked for.
    var jumpedTo by remember(index) { mutableIntStateOf(-1) }
    LaunchedEffect(gridState, index) {
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling -> if (scrolling) jumpedTo = -1 }
    }
    val restingSection by remember(index, leading) {
        derivedStateOf { index.sectionIndexAt((gridState.firstVisibleItemIndex - leading).coerceAtLeast(0)) }
    }

    // A new list fades in, so switching filters does not snap one grid into another's place.
    val appear = remember(listKey) { Animatable(0f) }
    LaunchedEffect(appear) { appear.animateTo(1f, tween(140)) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = appear.value },
            userScrollEnabled = userScrollEnabled,
            contentPadding = PaddingValues(
                start = GridMargin,
                end = if (showRail) AlphaRailInset else GridMargin,
                top = topInset + GridTop,
                bottom = GridBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(RowGap),
        ) {
            if (lockable != null) {
                item(key = "profile-lock", span = { GridItemSpan(maxLineSpan) }, contentType = "profile-lock") {
                    ProfileLockRow(profile = lockable, colors = colors, onLock = onLock)
                }
            }
            items(items = items, key = { it.key }, contentType = { "app" }) { item ->
                GridItem(item = item, showLabels = showLabels)
            }
        }

        // Keep status bar icons legible when bright app icons scroll behind them.
        if (topInset > 0.dp) {
            Spacer(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + 10.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to colors.scrim,
                            0.72f to colors.scrim,
                            1f to Color.Transparent,
                        )
                    )
            )
        }

        // Soft veil under the rail so scrolling icons melt smoothly into the bottom deck while
        // the alphabet rail stays crisp on top.
        Spacer(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(BottomVeilHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, colors.scrim),
                    )
                )
        )

        if (showRail) {
            AlphaRail(
                sections = index.sections,
                currentSection = if (jumpedTo >= 0) jumpedTo else restingSection,
                colors = colors,
                onJump = { section ->
                    jumpedTo = section
                    gridState.requestScrollToItem(index.sections[section].start + leading)
                },
                modifier = Modifier.padding(top = topInset + GridTop, bottom = 10.dp),
            )
        }
    }
}

/** The one line above a work profile's or private space's apps that puts the profile away again. */
@Composable
private fun ProfileLockRow(
    profile: Profile,
    colors: DeckColors,
    onLock: () -> Unit,
) {
    val work = profile.type == Profile.Type.Work
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(profile.type.labelRes).uppercase(),
            modifier = Modifier.weight(1f),
            style = DeckEyebrowStyle,
            color = colors.contentFaint,
            maxLines = 1,
        )
        DrawerAction(
            icon = if (work) R.drawable.enterprise_off_20px else R.drawable.lock_20px,
            label = stringResource(
                if (work) R.string.profile_work_profile_action_lock else R.string.profile_private_profile_action_lock
            ),
            accent = false,
            colors = colors,
            onClick = onLock,
        )
    }
}

/** What a paused work profile or a locked private space shows in place of its apps. */
@Composable
private fun ProfileLocked(
    profile: Profile,
    canUnlock: Boolean,
    colors: DeckColors,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val work = profile.type == Profile.Type.Work
    DrawerMessage(
        icon = if (work) R.drawable.enterprise_off_20px else R.drawable.lock_20px,
        text = stringResource(
            if (work) R.string.profile_work_profile_state_locked else R.string.profile_private_profile_state_locked
        ),
        colors = colors,
        modifier = modifier,
    ) {
        if (canUnlock) {
            Spacer(Modifier.height(18.dp))
            DrawerAction(
                icon = if (work) R.drawable.enterprise_20px else R.drawable.lock_open_20px,
                label = stringResource(
                    if (work) R.string.profile_work_profile_action_unlock else R.string.profile_private_profile_action_unlock
                ),
                accent = true,
                colors = colors,
                onClick = onUnlock,
            )
        }
    }
}

@Composable
private fun EmptyDrawer(
    filter: DrawerFilter,
    colors: DeckColors,
    modifier: Modifier = Modifier,
) {
    DrawerMessage(
        icon = when (filter) {
            DrawerFilter.Favorites -> R.drawable.star_20px
            is DrawerFilter.Tagged -> R.drawable.tag_20px
            else -> R.drawable.apps_20px
        },
        text = stringResource(
            when (filter) {
                DrawerFilter.Favorites -> R.string.favorites_empty
                is DrawerFilter.Tagged -> R.string.favorites_empty_tag
                else -> R.string.app_drawer_empty
            }
        ),
        colors = colors,
        modifier = modifier,
    )
}

/** A quiet icon and one line, a third of the way down an otherwise empty drawer. */
@Composable
private fun DrawerMessage(
    @DrawableRes icon: Int,
    text: String,
    colors: DeckColors,
    modifier: Modifier = Modifier,
    below: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.tile)
                .border(BorderStroke(0.5.dp, colors.tileBorder), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = colors.contentMuted,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.contentMuted,
            textAlign = TextAlign.Center,
        )
        below()
        Spacer(Modifier.weight(2f))
    }
}

/** A labelled button on the page: glass, or a solid pill for the one thing there is to do. */
@Composable
private fun DrawerAction(
    @DrawableRes icon: Int,
    label: String,
    accent: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(if (accent) 40.dp else 32.dp)
            .clip(ActionShape)
            .background(if (accent) colors.cta else colors.tile)
            .then(if (accent) Modifier else Modifier.border(BorderStroke(0.5.dp, colors.tileBorder), ActionShape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (accent) 16.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(if (accent) 18.dp else 16.dp),
            tint = if (accent) colors.onCta else colors.contentMuted,
        )
        Spacer(Modifier.width(if (accent) 8.dp else 6.dp))
        Text(
            text = label,
            fontSize = if (accent) 14.sp else 12.5.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            color = if (accent) colors.onCta else colors.contentMuted,
            maxLines = 1,
            softWrap = false,
        )
    }
}
