package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.SearchScope
import de.mm20.launcher2.ui.launcher.search.lens.labelRes

internal val LensBarHeight = 40.dp
private val ActivePillHeight = 28.dp
private val ActivePillShape = RoundedCornerShape(14.dp)
private val LensHorizontalPad = 7.dp
private val UnfoldedLensGap = 16.dp
private val CountGap = 1.5.dp
private val CountRise = 4.dp

/** A lens with nothing for the query steps back, but stays readable and tappable. */
private const val EmptyLensAlpha = 0.38f

private val LensWordStyle = TextStyle(
    fontSize = 13.sp,
    lineHeight = 16.sp,
    letterSpacing = (-0.1).sp,
    fontWeight = FontWeight.Medium,
)

private val LensActiveWordStyle = LensWordStyle.copy(fontWeight = FontWeight.SemiBold)

private val LensCountStyle = TextStyle(
    fontSize = 9.5.sp,
    lineHeight = 11.sp,
    letterSpacing = 0.sp,
    fontWeight = FontWeight.SemiBold,
)

/**
 * Tier 1 of the B+ Composer deck: the seven local lenses as plain typographic words with zero
 * outer rail, zero borders, and zero horizontal jump when picking a lens.
 *
 * - At rest every word is muted ink; while typing, matching lenses show a sky-tinted superscript
 *   count in the trailing padding without shifting neighbors.
 * - Picking a lens flips its word into a crisp solid light pill (`colors.cta` / `colors.onCta`).
 *   Tapping it again (or tapping the inline lens pill inside the search field) clears back to All.
 * - If large system font scale or narrow split-screen causes the 7 words to exceed available width,
 *   the row degrades gracefully to horizontal scrolling so no label is ever truncated.
 */
@Composable
internal fun DeckLensBar(
    scope: SearchScope,
    counts: Map<SearchLens, Int>,
    hasQuery: Boolean,
    isUnfolded: Boolean,
    colors: DeckColors,
    onSelect: (SearchLens) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lenses = SearchLens.selectable
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val inactiveStyle = remember(baseStyle) { baseStyle.merge(LensWordStyle) }
    val activeStyle = remember(baseStyle) { baseStyle.merge(LensActiveWordStyle) }
    val countStyle = remember(baseStyle) { baseStyle.merge(LensCountStyle) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(LensBarHeight)
            .padding(horizontal = 2.dp),
    ) {
        val labels = lenses.map { stringResource(it.labelRes) }
        val totalNeeded = remember(labels, activeStyle, density, isUnfolded) {
            val wordsWidth = labels.sumOf { label ->
                measurer.measure(label, activeStyle, maxLines = 1, softWrap = false).size.width
            }
            val padPx = with(density) { (LensHorizontalPad * 2).roundToPx() } * lenses.size
            val gapPx = if (isUnfolded) {
                with(density) { UnfoldedLensGap.roundToPx() } * (lenses.size - 1)
            } else {
                0
            }
            with(density) { (wordsWidth + padPx + gapPx).toDp() }
        }
        val overflows = totalNeeded > maxWidth

        val rowModifier = if (overflows) {
            Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }
        val arrangement = when {
            overflows -> Arrangement.spacedBy(if (isUnfolded) 12.dp else 4.dp)
            isUnfolded -> Arrangement.spacedBy(UnfoldedLensGap, Alignment.CenterHorizontally)
            else -> Arrangement.SpaceBetween
        }

        Row(
            modifier = rowModifier,
            horizontalArrangement = arrangement,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lenses.forEachIndexed { index, lens ->
                LensWordTab(
                    label = labels[index],
                    selected = scope.lens == lens,
                    count = counts[lens],
                    hasQuery = hasQuery,
                    colors = colors,
                    inactiveStyle = inactiveStyle,
                    activeStyle = activeStyle,
                    countStyle = countStyle,
                    onClick = { onSelect(lens) },
                )
            }
        }
    }
}

@Composable
private fun LensWordTab(
    label: String,
    selected: Boolean,
    count: Int?,
    hasQuery: Boolean,
    colors: DeckColors,
    inactiveStyle: TextStyle,
    activeStyle: TextStyle,
    countStyle: TextStyle,
    onClick: () -> Unit,
) {
    val empty = hasQuery && !selected && count == 0
    val shownCount = if (selected) null else lensCountText(count, hasQuery)
    val pillFill by animateColorAsState(
        targetValue = if (selected) colors.cta else Color.Transparent,
        animationSpec = tween(140),
        label = "lens pill fill",
    )
    val restInk = if (colors.isDark) colors.content.copy(alpha = 0.74f) else colors.contentMuted
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.onCta else restInk,
        animationSpec = tween(140),
        label = "lens text color",
    )
    val interactions = remember { MutableInteractionSource() }
    val accessibilityLabel = if (shownCount != null) "$label, $shownCount" else label

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { contentDescription = accessibilityLabel }
            .alpha(if (empty) EmptyLensAlpha else 1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(ActivePillHeight)
                .clip(ActivePillShape)
                .background(pillFill)
                .indication(interactions, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            WordWithSuperscript(
                label = label,
                style = if (selected) activeStyle else inactiveStyle,
                color = textColor,
                count = shownCount,
                countColor = colors.signal,
                countStyle = countStyle,
            )
        }
    }
}

/**
 * Places [label] centered with fixed horizontal padding and floats [count] as a superscript off
 * the label's top-end corner, so appearing or changing counts never shift adjacent lens words.
 */
@Composable
private fun WordWithSuperscript(
    label: String,
    style: TextStyle,
    color: Color,
    count: String?,
    countColor: Color,
    countStyle: TextStyle,
) {
    Layout(
        content = {
            Text(
                text = label,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
            if (count != null) {
                Text(
                    text = count,
                    style = countStyle,
                    color = countColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        },
    ) { measurables, constraints ->
        val padPx = LensHorizontalPad.roundToPx()
        val word = measurables[0].measure(Constraints())
        val numeral = measurables.getOrNull(1)?.measure(Constraints())
        val width = (word.width + padPx * 2).coerceAtLeast(constraints.minWidth)
        val height = ActivePillHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            val wordX = (width - word.width) / 2
            val wordY = (height - word.height) / 2
            word.placeRelative(wordX, wordY)
            if (numeral != null) {
                val countX = (wordX + word.width + CountGap.roundToPx())
                    .coerceAtMost(width - numeral.width + 2.dp.roundToPx())
                val countY = (wordY - CountRise.roundToPx()).coerceAtLeast(0)
                numeral.placeRelative(countX, countY)
            }
        }
    }
}

/**
 * What a lens says about how many results it holds, or null when it says nothing. It speaks only
 * while something is typed: with nothing typed the numbers are how many apps are installed and how
 * many events are in the calendar, which is noise.
 */
internal fun lensCountText(count: Int?, hasQuery: Boolean): String? = when {
    !hasQuery || count == null || count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}
