package de.mm20.launcher2.ui.launcher.drawer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import kotlin.math.roundToInt

/** The column of letters itself. The grid keeps this much of its trailing edge clear for it. */
internal val AlphaRailWidth = 20.dp

/** How far in from the edge a finger still lands on the rail: wider than what is drawn. */
private val RailTouchWidth = 30.dp

/** A letter is never taller than this, however tall the screen, and never squeezed under [MinStep]. */
private val MaxStep = 18.dp
private val MinStep = 11.dp

private val BubbleSize = 54.dp
private val BubbleShape = RoundedCornerShape(18.dp)
private val TrackShape = RoundedCornerShape(10.dp)

/**
 * The A–Z rail down the trailing edge of the app drawer, and the letter that floats beside the
 * finger while it is used.
 *
 * Putting a finger on a letter jumps to it at once, and dragging runs through the alphabet with a
 * tick for every letter passed. The rail takes only the touches that land on it, and takes them
 * whole, so scrubbing never scrolls the grid behind it or starts to slide the page away.
 *
 * It fills the area of the grid, so the floating letter has room. Only the rail itself is
 * touchable: everything else here lets touches through to the grid.
 *
 * @param currentSection the section the grid is showing the start of, which is marked on the rail.
 * @param onJump called with a position in [sections] each time the finger reaches a new one.
 */
@Composable
internal fun AlphaRail(
    sections: List<AlphaSection>,
    currentSection: Int,
    colors: DeckColors,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sections.size < 2) return
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val jump by rememberUpdatedState(onJump)

    // The section under the finger, or -1 while the rail is not being touched.
    var scrubbed by remember(sections) { mutableIntStateOf(-1) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    // What the floating letter reads. It outlives the touch, so the letter can fade out.
    var bubbleLabel by remember { mutableStateOf("") }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val capacity = (maxHeight / MinStep).toInt()
        val shown = remember(sections.size, capacity) { railLabelIndices(sections.size, capacity) }
        if (shown.size < 2) return@BoxWithConstraints
        val step = (maxHeight / shown.size).coerceAtMost(MaxStep)
        val railHeight = step * shown.size
        val railTop = (maxHeight - railHeight) / 2

        val marked = if (scrubbed >= 0) scrubbed else currentSection
        // With more letters than fit, the mark goes on the nearest one drawn at or before it.
        val markedLabel = shown.lastOrNull { it <= marked } ?: shown.first()

        val trackColor by animateColorAsState(
            if (scrubbed >= 0) colors.tile else Color.Transparent,
            tween(120),
        )
        val railDescription = stringResource(R.string.app_drawer_index)

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = railTop)
                .width(RailTouchWidth)
                .height(railHeight)
                .semantics { contentDescription = railDescription }
                .pointerInput(sections) {
                    fun reach(y: Float) {
                        fingerY = y.coerceIn(0f, size.height.toFloat())
                        val index = railSectionAt(y / size.height, sections.size)
                        if (index != scrubbed) {
                            scrubbed = index
                            bubbleLabel = sections[index].label
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            jump(index)
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        reach(down.position.y)
                        try {
                            drag(down.id) { change ->
                                change.consume()
                                reach(change.position.y)
                            }
                        } finally {
                            scrubbed = -1
                        }
                    }
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Column(
                modifier = Modifier
                    .width(AlphaRailWidth)
                    .height(railHeight)
                    .clip(TrackShape)
                    .background(trackColor),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val fontSize = with(density) { (step * 0.62f).coerceAtMost(11.dp).toSp() }
                shown.forEach { index ->
                    val isMarked = index == markedLabel
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(step),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sections[index].label,
                            fontSize = fontSize,
                            lineHeight = fontSize,
                            fontWeight = if (isMarked) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isMarked) colors.accent else colors.contentFaint,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // The letter under the finger, beside it and clear of the hand.
        val bubbleSizePx = with(density) { BubbleSize.roundToPx() }
        val railTopPx = with(density) { railTop.toPx() }
        val boundsPx = with(density) { maxHeight.roundToPx() }
        AnimatedVisibility(
            visible = scrubbed >= 0,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = -(RailTouchWidth + 10.dp).roundToPx(),
                        y = (railTopPx + fingerY - bubbleSizePx / 2f)
                            .roundToInt()
                            .coerceIn(0, (boundsPx - bubbleSizePx).coerceAtLeast(0)),
                    )
                },
            enter = fadeIn(tween(70)) + scaleIn(tween(110), initialScale = 0.8f, transformOrigin = TransformOrigin(1f, 0.5f)),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f, transformOrigin = TransformOrigin(1f, 0.5f)),
        ) {
            Box(
                modifier = Modifier
                    .size(BubbleSize)
                    .shadow(10.dp, BubbleShape)
                    .clip(BubbleShape)
                    // Solid under the glass: the bubble casts a shadow, and a see-through one
                    // would show it.
                    .background(colors.card.copy(alpha = 1f))
                    .background(colors.accentTile)
                    .border(BorderStroke(0.75.dp, colors.accentBorder), BubbleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = bubbleLabel,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Room the rail's letters need at the trailing edge of the grid. */
internal val AlphaRailInset: Dp = AlphaRailWidth + 2.dp
