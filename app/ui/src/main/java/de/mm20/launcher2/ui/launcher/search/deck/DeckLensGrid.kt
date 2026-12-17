package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.SearchScope
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.launcher.search.lens.labelRes

/** The rail the lenses stand in, and the capsule of the one that is picked. */
private val RailShape = RoundedCornerShape(14.dp)
private val CapsuleShape = RoundedCornerShape(11.dp)
private val RailInset = 3.dp
private val CoverRailHeight = 42.dp
private val UnfoldedRailHeight = 40.dp

/** The capsule of the picked lens on the cover: `[ pad · icon · gap · name · (gap · count) · pad ]`. */
private val CapsulePad = 10.dp
private val CapsuleIcon = 17.dp
private val CapsuleGap = 5.dp
private val CountGap = 4.dp

/** Added to the measured width of a capsule, so a rounding of one pixel never cuts its name. */
private val CapsuleSlack = 2.dp

/** However large the system font, a lens that is not picked keeps room for its symbol. */
private val MinSymbolSlot = 24.dp

/** How far above the top of a symbol its count starts. */
private val CountRise = 4.dp

/** A lens with nothing for the query steps back, but stays readable and tappable. */
private const val EmptyLensAlpha = 0.40f

private val CapsuleLabelStyle = TextStyle(
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.1.sp,
    fontWeight = FontWeight.SemiBold,
)

private val CountStyle = TextStyle(
    fontSize = 9.sp,
    lineHeight = 11.sp,
    letterSpacing = 0.sp,
    fontWeight = FontWeight.SemiBold,
)

/** One recessed rail of obsidian glass, [height] tall, that every lens of a screen stands in. */
private fun Modifier.lensRail(colors: DeckColors, height: Dp): Modifier = this
    .fillMaxWidth()
    .height(height)
    // Not clipped: a count may reach a hair past the slot of its symbol.
    .background(colors.dock, RailShape)
    .border(BorderStroke(0.5.dp, colors.dockRim), RailShape)
    .padding(horizontal = RailInset)

/**
 * All eight lenses of the cover screen in one segmented rail, as symbols alone: with no lens picked
 * they share the rail evenly, eight 20dp symbols and no text. Picking one opens it into a capsule
 * of white glass that carries its symbol and its name, and the other seven close ranks around it.
 * Tapping the picked lens again returns to All.
 *
 * Nothing in the rail is measured to fit: every width is worked out from the rail's own, so the
 * capsule always has the room its name needs and the seven symbols share what is left.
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
    val lenses = SearchLens.selectable
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = LocalTextStyle.current.merge(CapsuleLabelStyle)
    val countStyle = LocalTextStyle.current.merge(CountStyle)
    val anySelected = scope.lens != SearchLens.All

    BoxWithConstraints(modifier = modifier.lensRail(colors, CoverRailHeight)) {
        val railWidth = maxWidth

        // How wide each lens is as an open capsule, and how far open it is right now.
        val capsuleWidths = lenses.map { lens ->
            val label = stringResource(lens.labelRes)
            val labelWidth = remember(label, labelStyle, density) {
                with(density) { measurer.measure(label, labelStyle, maxLines = 1, softWrap = false).size.width.toDp() }
            }
            val count = countText(counts[lens], hasQuery)
            val countWidth = if (count == null) {
                0.dp
            } else {
                CountGap + remember(count, countStyle, density) {
                    with(density) { measurer.measure(count, countStyle, maxLines = 1, softWrap = false).size.width.toDp() }
                }
            }
            CapsulePad + CapsuleIcon + CapsuleGap + labelWidth + countWidth + CapsulePad + CapsuleSlack
        }
        val open = lenses.map { lens ->
            animateFloatAsState(if (scope.lens == lens) 1f else 0f, tween(140), label = "lens capsule").value
        }

        // Every lens is as wide as a symbol slot, plus its share of the way to its capsule. The
        // slot is whatever makes the eight add up to the rail.
        var opened = 0f
        var taken = 0.dp
        lenses.indices.forEach { i ->
            opened += open[i]
            taken += capsuleWidths[i] * open[i]
        }
        val slot = ((railWidth - taken) / (lenses.size - opened)).coerceAtLeast(MinSymbolSlot)

        Row(modifier = Modifier.fillMaxSize()) {
            lenses.forEachIndexed { i, lens ->
                val width = slot + (capsuleWidths[i] - slot) * open[i]
                CoverLensSegment(
                    lens = lens,
                    selected = scope.lens == lens,
                    anySelected = anySelected,
                    count = counts[lens],
                    hasQuery = hasQuery,
                    colors = colors,
                    labelStyle = labelStyle,
                    countStyle = countStyle,
                    onClick = { onSelect(lens) },
                    // As weights the widths always add up to the rail exactly.
                    modifier = Modifier.weight(width.value.coerceAtLeast(1f)),
                )
            }
        }
    }
}

@Composable
private fun CoverLensSegment(
    lens: SearchLens,
    selected: Boolean,
    anySelected: Boolean,
    count: Int?,
    hasQuery: Boolean,
    colors: DeckColors,
    labelStyle: TextStyle,
    countStyle: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(lens.labelRes)
    val empty = hasQuery && !selected && count == 0
    val shownCount = countText(count, hasQuery)
    val fill by animateColorAsState(if (selected) colors.accentTile else Color.Transparent, tween(120))
    val rim by animateColorAsState(if (selected) colors.accentBorder else Color.Transparent, tween(120))
    // With no lens picked all eight are equally live. Once one is, the rest step back behind it.
    val symbolTint by animateColorAsState(
        if (anySelected) colors.contentMuted else colors.content.copy(alpha = 0.84f),
        tween(120),
    )
    val interactions = remember { MutableInteractionSource() }

    // The segment is as tall as the rail, so the whole rail is the touch target. It is not
    // clipped, so a count can stand beside its symbol. The capsule is a layer of its own, inset
    // from the rail, and it is the one that shows the press.
    Box(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .alpha(if (empty) EmptyLensAlpha else 1f),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = RailInset)
                .deckGlass(fill = fill, rim = rim, shape = CapsuleShape, rimWidth = 0.75.dp)
                .indication(interactions, LocalIndication.current),
        ) {
            if (selected) {
                // Laid out at its full width from the first frame and unveiled by the capsule as
                // it opens, so the name is never squeezed on the way.
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(align = Alignment.Start, unbounded = true)
                        .padding(horizontal = CapsulePad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(lens.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(CapsuleIcon),
                        tint = colors.accent,
                    )
                    Spacer(Modifier.width(CapsuleGap))
                    Text(
                        text = label,
                        style = labelStyle,
                        color = colors.content,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                    if (shownCount != null) {
                        Spacer(Modifier.width(CountGap))
                        LensCount(text = shownCount, selected = true, colors = colors, style = countStyle)
                    }
                }
            }
        }
        if (!selected) {
            SymbolWithCount(
                icon = lens.iconRes,
                // The symbol is all there is to read, so it carries the name of the lens.
                description = label,
                size = if (anySelected) 19.dp else 20.dp,
                tint = symbolTint,
                count = shownCount,
                colors = colors,
                countStyle = countStyle,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * A lens as its symbol alone, centred in its slot, with its count tucked off the symbol's top end
 * corner. A count too long to fit beside a centred symbol moves the symbol over by what is missing,
 * so the numeral stays inside the slot and never lands on the lens next to it.
 */
@Composable
private fun SymbolWithCount(
    @DrawableRes icon: Int,
    description: String,
    size: Dp,
    tint: Color,
    count: String?,
    colors: DeckColors,
    countStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Icon(
                painter = painterResource(icon),
                contentDescription = description,
                modifier = Modifier.size(size),
                tint = tint,
            )
            if (count != null) {
                LensCount(text = count, selected = false, colors = colors, style = countStyle)
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val symbol = measurables[0].measure(Constraints())
        val numeral = measurables.getOrNull(1)?.measure(Constraints())
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        layout(width, height) {
            var x = (width - symbol.width) / 2
            val y = (height - symbol.height) / 2
            if (numeral != null) {
                val spill = x + symbol.width + numeral.width - width
                if (spill > 0) x = (x - spill).coerceAtLeast(0)
                numeral.placeRelative(x + symbol.width, y - CountRise.roundToPx())
            }
            symbol.placeRelative(x, y)
        }
    }
}

/**
 * All, the eight lenses and both modifiers for the unfolded screen, named, in the same rail as on
 * the cover: white glass for the lens that is picked, and Online and Hidden at the trailing end.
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
    val countStyle = LocalTextStyle.current.merge(CountStyle)
    Row(
        modifier = modifier.lensRail(colors, UnfoldedRailHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnfoldedLensSegment(
            lens = SearchLens.All,
            selected = scope.lens == SearchLens.All,
            count = null,
            hasQuery = hasQuery,
            colors = colors,
            countStyle = countStyle,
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
                countStyle = countStyle,
                onClick = { onSelect(lens) },
                modifier = Modifier.weight(lens.rowWeight),
            )
        }
        Spacer(
            Modifier
                .padding(horizontal = 3.dp)
                .width(1.dp)
                .height(18.dp)
                .background(colors.divider)
        )
        ModifierSegment(
            icon = R.drawable.public_20px,
            label = stringResource(R.string.search_deck_online),
            checked = scope.online,
            tone = colors.signal,
            colors = colors,
            onToggle = onToggleOnline,
            modifier = Modifier.weight(0.95f),
        )
        ModifierSegment(
            icon = if (scope.hidden) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
            label = stringResource(R.string.search_deck_hidden),
            checked = scope.hidden,
            tone = colors.content,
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
    countStyle: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val empty = hasQuery && !selected && count == 0
    val shownCount = countText(count, hasQuery)
    val fill by animateColorAsState(if (selected) colors.accentTile else Color.Transparent, tween(120))
    val rim by animateColorAsState(if (selected) colors.accentBorder else Color.Transparent, tween(120))
    val interactions = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .alpha(if (empty) EmptyLensAlpha else 1f),
    ) {
        Row(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = RailInset)
                .deckGlass(fill = fill, rim = rim, shape = CapsuleShape, rimWidth = 0.75.dp)
                .indication(interactions, LocalIndication.current)
                .padding(horizontal = 3.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(lens.iconRes),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = if (selected) colors.accent else colors.contentMuted,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(lens.labelRes),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.1.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.content else colors.contentMuted,
                maxLines = 1,
                softWrap = false,
            )
            // After the name, in the room the name leaves: the name is never cut to fit a count,
            // and a count that does not fit whole is left out rather than shown as half a number.
            if (shownCount != null) {
                LensCount(
                    text = shownCount,
                    selected = selected,
                    colors = colors,
                    style = countStyle,
                    modifier = Modifier
                        .onlyIfItFits()
                        .padding(start = CountGap),
                )
            }
        }
    }
}

/**
 * What a lens says about how many results it holds, or null when it says nothing. It speaks only
 * while something is typed: with nothing typed the numbers are how many apps are installed and how
 * many events are in the calendar, which is noise.
 */
private fun countText(count: Int?, hasQuery: Boolean): String? = when {
    !hasQuery || count == null || count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

/** How many results a lens holds: a bare numeral beside the lens, never a blob on top of it. */
@Composable
private fun LensCount(
    text: String,
    selected: Boolean,
    colors: DeckColors,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = if (selected) colors.accent else colors.contentFaint,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}

/** Takes its full width or none: the content is dropped when the room left for it is too small. */
private fun Modifier.onlyIfItFits(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    if (placeable.width > constraints.maxWidth) {
        layout(0, 0) {}
    } else {
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
}

/**
 * Online or Hidden on the unfolded screen. On, it is its glyph in [tone] inside a whisper-thin
 * ring of the same colour: lit, never filled, and not to be mistaken for the lens that is picked.
 */
@Composable
private fun ModifierSegment(
    @DrawableRes icon: Int,
    label: String,
    checked: Boolean,
    tone: Color,
    colors: DeckColors,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring by animateColorAsState(if (checked) tone.copy(alpha = 0.34f) else Color.Transparent, tween(120))
    val iconTint by animateColorAsState(if (checked) tone else colors.contentMuted, tween(120))
    val content = if (checked) colors.content else colors.contentMuted
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .toggleable(
                value = checked,
                interactionSource = interactions,
                indication = null,
                role = Role.Switch,
                onValueChange = { onToggle() },
            ),
    ) {
        Row(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = RailInset)
                .clip(CapsuleShape)
                .border(BorderStroke(0.75.dp, ring), CapsuleShape)
                .indication(interactions, LocalIndication.current)
                .padding(horizontal = 3.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = iconTint,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.1.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                color = content,
                maxLines = 1,
                softWrap = false,
            )
        }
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
