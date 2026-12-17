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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.SearchScope
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.launcher.search.lens.labelRes

private val PillShape = RoundedCornerShape(11.dp)

/**
 * All eight lenses in a single borderless 44dp strip for the cover screen — zero progressive
 * disclosure and half the height of a 2-row grid. Only the active lens gets an accent pill;
 * tapping it again returns to All.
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchLens.selectable.forEach { lens ->
            CoverLensSegment(
                lens = lens,
                selected = scope.lens == lens,
                count = counts[lens],
                hasQuery = hasQuery,
                colors = colors,
                onClick = { onSelect(lens) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CoverLensSegment(
    lens: SearchLens,
    selected: Boolean,
    count: Int?,
    hasQuery: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val empty = hasQuery && !selected && count == 0
    val background by animateColorAsState(if (selected) colors.accentTile else Color.Transparent, tween(90))
    val borderColor by animateColorAsState(if (selected) colors.accentBorder else Color.Transparent, tween(90))
    val iconTint = if (selected) colors.accent else colors.contentMuted
    val textColor = if (selected) colors.content else colors.contentMuted

    Box(
        modifier = modifier
            .height(44.dp)
            .clip(PillShape)
            .background(background)
            .then(
                if (selected) Modifier.border(BorderStroke(0.75.dp, borderColor), PillShape)
                else Modifier
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .alpha(if (empty) 0.35f else 1f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(lens.iconRes),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = iconTint,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(lens.labelRes),
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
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
                    .padding(top = 1.dp, end = 2.dp),
            )
        }
    }
}

/**
 * All, the eight lenses and both modifiers in one sleek borderless row, for the unfolded screen.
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
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnfoldedLensSegment(
            lens = SearchLens.All,
            selected = scope.lens == SearchLens.All,
            count = null,
            hasQuery = hasQuery,
            colors = colors,
            onClick = { if (scope.lens != SearchLens.All) onSelect(scope.lens) },
            modifier = Modifier.weight(SearchLens.All.rowWeight),
        )
        SearchLens.selectable.forEach { lens ->
            UnfoldedLensSegment(
                lens = lens,
                selected = scope.lens == lens,
                count = counts[lens],
                hasQuery = hasQuery,
                colors = colors,
                onClick = { onSelect(lens) },
                modifier = Modifier.weight(lens.rowWeight),
            )
        }
        Spacer(
            Modifier
                .width(1.dp)
                .height(20.dp)
                .background(colors.divider)
        )
        ModifierSegment(
            icon = R.drawable.public_20px,
            label = stringResource(R.string.search_deck_online),
            checked = scope.online,
            colors = colors,
            onToggle = onToggleOnline,
            modifier = Modifier.weight(0.95f),
        )
        ModifierSegment(
            icon = if (scope.hidden) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
            label = stringResource(R.string.search_deck_hidden),
            checked = scope.hidden,
            colors = colors,
            onToggle = onToggleHidden,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun UnfoldedLensSegment(
    lens: SearchLens,
    selected: Boolean,
    count: Int?,
    hasQuery: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val empty = hasQuery && !selected && count == 0
    val background by animateColorAsState(if (selected) colors.accentTile else Color.Transparent, tween(90))
    val border by animateColorAsState(if (selected) colors.accentBorder else Color.Transparent, tween(90))
    val tint = if (selected) colors.accent else colors.contentMuted

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(PillShape)
            .background(background)
            .then(if (selected) Modifier.border(BorderStroke(0.75.dp, border), PillShape) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .alpha(if (empty) 0.35f else 1f),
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
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.content else colors.contentMuted,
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

@Composable
private fun CountBadge(
    count: Int,
    selected: Boolean,
    colors: DeckColors,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 13.dp)
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.accent else Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.7f))
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            fontSize = 8.5.sp,
            lineHeight = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.onAccent else colors.content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ModifierSegment(
    @DrawableRes icon: Int,
    label: String,
    checked: Boolean,
    colors: DeckColors,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(if (checked) colors.accent else Color.Transparent, tween(90))
    val content = if (checked) colors.onAccent else colors.contentMuted
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(PillShape)
            .background(background)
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Share of the unfolded row each lens gets, so short names give their width to long ones. */
private val SearchLens.rowWeight: Float
    get() = when (this) {
        SearchLens.All -> 0.68f
        SearchLens.Jots, SearchLens.Web -> 0.8f
        SearchLens.Apps, SearchLens.Files -> 0.86f
        SearchLens.People, SearchLens.Events, SearchLens.Alerts -> 1f
        SearchLens.System -> 1.05f
    }
