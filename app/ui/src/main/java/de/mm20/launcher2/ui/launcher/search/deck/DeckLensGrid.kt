package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.SearchScope
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.launcher.search.lens.labelRes

private val TileShape = RoundedCornerShape(13.dp)
private val TileGap = 6.dp

/**
 * The eight lenses as two rows of four, for the cover screen. Tapping the selected lens goes back
 * to All, so All needs no tile of its own here.
 */
@Composable
internal fun DeckLensGrid(
    scope: SearchScope,
    counts: Map<SearchLens, Int>,
    hasQuery: Boolean,
    colors: DeckColors,
    onSelect: (SearchLens) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TileGap),
    ) {
        SearchLens.selectable.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TileGap),
            ) {
                row.forEach { lens ->
                    LensTile(
                        lens = lens,
                        selected = scope.lens == lens,
                        count = counts[lens],
                        hasQuery = hasQuery,
                        colors = colors,
                        height = 40.dp,
                        onClick = { onSelect(lens) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * All, the eight lenses and both modifiers in a single row, for the unfolded screen.
 */
@Composable
internal fun DeckLensRow(
    scope: SearchScope,
    counts: Map<SearchLens, Int>,
    hasQuery: Boolean,
    colors: DeckColors,
    onSelect: (SearchLens) -> Unit,
    onToggleOnline: () -> Unit,
    onToggleHidden: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TileGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LensTile(
            lens = SearchLens.All,
            selected = scope.lens == SearchLens.All,
            count = null,
            hasQuery = hasQuery,
            colors = colors,
            height = 46.dp,
            onClick = { if (scope.lens != SearchLens.All) onSelect(scope.lens) },
            modifier = Modifier.weight(SearchLens.All.rowWeight),
        )
        SearchLens.selectable.forEach { lens ->
            LensTile(
                lens = lens,
                selected = scope.lens == lens,
                count = counts[lens],
                hasQuery = hasQuery,
                colors = colors,
                height = 46.dp,
                onClick = { onSelect(lens) },
                modifier = Modifier.weight(lens.rowWeight),
            )
        }
        Spacer(
            Modifier
                .width(1.dp)
                .height(26.dp)
                .background(colors.divider)
        )
        ModifierTile(
            icon = R.drawable.public_20px,
            label = stringResource(R.string.search_deck_online),
            checked = scope.online,
            colors = colors,
            onToggle = onToggleOnline,
            modifier = Modifier.weight(1f),
        )
        ModifierTile(
            icon = if (scope.hidden) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
            label = stringResource(R.string.search_deck_hidden),
            checked = scope.hidden,
            colors = colors,
            onToggle = onToggleHidden,
            modifier = Modifier.weight(1.05f),
        )
    }
}

@Composable
private fun LensTile(
    lens: SearchLens,
    selected: Boolean,
    count: Int?,
    hasQuery: Boolean,
    colors: DeckColors,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A lens with nothing for the query stays tappable, but steps back.
    val empty = hasQuery && !selected && count == 0
    val background by animateColorAsState(if (selected) colors.accentTile else colors.tile, tween(90))
    val border by animateColorAsState(if (selected) colors.accentBorder else colors.tileBorder, tween(90))
    val tint = if (selected) colors.accent else colors.contentMuted

    Box(
        modifier = modifier
            .height(height)
            .clip(TileShape)
            .background(background)
            .border(BorderStroke(if (selected) 1.dp else 0.5.dp, border), TileShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .alpha(if (empty) 0.45f else 1f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(lens.iconRes),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = tint,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(lens.labelRes),
                fontSize = LabelSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = colors.content,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (count != null && count > 0) {
            CountBadge(
                count = count,
                selected = selected,
                colors = colors,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp),
            )
        }
    }
}

/**
 * Sits in the tile's corner rather than beside the label, so the label is never shortened to make
 * room for it.
 */
@Composable
private fun CountBadge(
    count: Int,
    selected: Boolean,
    colors: DeckColors,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 14.dp)
            .height(13.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) colors.accent else colors.background)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            fontSize = 9.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.onAccent else colors.contentMuted,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ModifierTile(
    @DrawableRes icon: Int,
    label: String,
    checked: Boolean,
    colors: DeckColors,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(if (checked) colors.accent else colors.tile, tween(90))
    val content = if (checked) colors.onAccent else colors.contentMuted
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(TileShape)
            .background(background)
            .border(BorderStroke(0.5.dp, if (checked) colors.accent else colors.tileBorder), TileShape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = content,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = LabelSize,
            fontWeight = FontWeight.Medium,
            color = if (checked) colors.onAccent else colors.content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val LabelSize = 12.5.sp

/** Share of the unfolded row each lens gets, so short names give their width to long ones. */
private val SearchLens.rowWeight: Float
    get() = when (this) {
        SearchLens.All -> 0.7f
        SearchLens.Jots, SearchLens.Web -> 0.8f
        SearchLens.Apps, SearchLens.Files -> 0.85f
        SearchLens.People, SearchLens.Events, SearchLens.Alerts -> 1f
        SearchLens.System -> 1.05f
    }
