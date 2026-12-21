package de.mm20.launcher2.ui.launcher.drawer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import kotlin.math.roundToInt

/** Visible pill capsule width on the trailing edge. */
internal val AlphaRailWidth = 24.dp

/** Breathing gap between the pill capsule and the physical screen edge. */
private val RailEndMargin = 4.dp

/** Generous ergonomic touch zone so a right-hand thumb never misses the rail. */
private val RailTouchWidth = 42.dp

/** Vertical cap/floor per letter step: compact enough to keep `#..Z` inside one-handed thumb reach. */
private val MaxStep = 14.5.dp
private val MinStep = 10.dp
private val CapsuleVerticalPad = 6.dp

/** Horizontal wave nudge when scrubbing so letters peek out clear of the thumb. */
private val WaveShift = 5.dp

private val BubbleSize = 62.dp
private val BubbleShape = RoundedCornerShape(20.dp)
private val TrackShape = RoundedCornerShape(12.dp)
private val ActiveLetterShape = RoundedCornerShape(6.dp)

/**
 * Bottom-anchored ergonomic A–Z fast-scroll rail on the trailing edge of the app drawer.
 *
 * Anchored in the lower thumb zone right above the bottom deck so `#` through `Z` are all reachable
 * without shifting grip. Touching or scrubbing jumps smoothly with per-letter haptics, highlights
 * the active letter inside an obsidian pill capsule, gently waves neighboring letters clear of the
 * finger, and floats a large thumb-clear loupe showing the letter and app count.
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
    val layoutDirection = LocalLayoutDirection.current
    val jump by rememberUpdatedState(onJump)

    // The section under the finger, or -1 while the rail is not being touched.
    var scrubbed by remember(sections) { mutableIntStateOf(-1) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    // Loupe state outlives release so the exit animation stays populated.
    var bubbleLabel by remember { mutableStateOf("") }
    var bubbleCount by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val innerMaxHeight = (maxHeight - CapsuleVerticalPad * 2).coerceAtLeast(0.dp)
        val capacity = (innerMaxHeight / MinStep).toInt()
        val shown = remember(sections.size, capacity) { railLabelIndices(sections.size, capacity) }
        if (shown.size < 2) return@BoxWithConstraints

        val step = (innerMaxHeight / shown.size).coerceAtMost(MaxStep)
        val lettersHeight = step * shown.size
        val railHeight = lettersHeight + CapsuleVerticalPad * 2
        val railTop = railBottomAnchoredTop(
            availableHeight = maxHeight.value,
            railHeight = railHeight.value,
        ).dp

        val isScrubbing = scrubbed >= 0
        val marked = if (isScrubbing) scrubbed else currentSection
        // With more letters than fit, the mark goes on the nearest one drawn at or before it.
        val markedLabel = shown.lastOrNull { it <= marked } ?: shown.first()
        val scrubbedSlot = if (isScrubbing) {
            shown.indexOfLast { it <= scrubbed }.coerceAtLeast(0)
        } else {
            -1
        }

        val trackFill by animateColorAsState(
            if (isScrubbing) colors.tile else colors.dock,
            tween(120),
            label = "alpha_rail_fill",
        )
        val trackRim by animateColorAsState(
            if (isScrubbing) colors.accentBorder else colors.dockRim,
            tween(120),
            label = "alpha_rail_rim",
        )
        val activeFill = if (colors.isDark) colors.signalTile else colors.accentTile
        val activeText = if (colors.isDark) colors.signal else colors.accent
        val railDescription = stringResource(R.string.app_drawer_index)
        val padPx = with(density) { CapsuleVerticalPad.toPx() }
        val wavePx = with(density) { WaveShift.toPx() }
        val waveSign = if (layoutDirection == LayoutDirection.Rtl) 1f else -1f

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = railTop)
                .width(RailTouchWidth)
                .height(railHeight)
                .semantics { contentDescription = railDescription }
                .pointerInput(sections, padPx) {
                    fun reach(y: Float, initial: Boolean) {
                        val usable = (size.height - padPx * 2f).coerceAtLeast(1f)
                        val localY = (y - padPx).coerceIn(0f, usable)
                        fingerY = y.coerceIn(0f, size.height.toFloat())
                        val index = railSectionAt(localY / usable, sections.size)
                        if (index != scrubbed) {
                            scrubbed = index
                            bubbleLabel = sections[index].label
                            bubbleCount = sections[index].count
                            haptics.performHapticFeedback(
                                if (initial) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                            )
                            jump(index)
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        reach(down.position.y, initial = true)
                        try {
                            drag(down.id) { change ->
                                change.consume()
                                reach(change.position.y, initial = false)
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
                    .padding(end = RailEndMargin)
                    .width(AlphaRailWidth)
                    .height(railHeight)
                    .clip(TrackShape)
                    .background(trackFill)
                    .border(BorderStroke(if (isScrubbing) 0.75.dp else 0.5.dp, trackRim), TrackShape)
                    .padding(vertical = CapsuleVerticalPad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val baseFontSize = with(density) { (step * 0.68f).coerceIn(8.5.dp, 10.5.dp).toSp() }
                shown.forEachIndexed { slot, sectionIdx ->
                    val isMarked = sectionIdx == markedLabel
                    val waveTarget = railWaveFactor(slot, scrubbedSlot)
                    val wave by animateFloatAsState(waveTarget, tween(80), label = "alpha_wave")
                    val textColor = when {
                        isMarked -> activeText
                        waveTarget > 0f -> colors.content
                        isScrubbing -> colors.contentMuted
                        else -> colors.contentFaint
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(step)
                            .graphicsLayer {
                                translationX = waveSign * wave * wavePx
                                val scale = 1f + wave * 0.16f
                                scaleX = scale
                                scaleY = scale
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height((step - 0.5.dp).coerceAtLeast(10.dp))
                                .clip(ActiveLetterShape)
                                .background(if (isMarked) activeFill else colors.dock.copy(alpha = 0f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = sections[sectionIdx].label,
                                fontSize = baseFontSize,
                                lineHeight = baseFontSize,
                                fontWeight = if (isMarked || waveTarget > 0.5f) FontWeight.Bold else FontWeight.SemiBold,
                                color = textColor,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // Thumb-clear floating loupe: offset cleanly left and slightly above the finger so a right
        // thumb never obscures the letter being aimed at.
        val bubbleSizePx = with(density) { BubbleSize.roundToPx() }
        val railTopPx = with(density) { railTop.toPx() }
        val boundsPx = with(density) { maxHeight.roundToPx() }
        AnimatedVisibility(
            visible = isScrubbing,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = -(RailTouchWidth + 22.dp).roundToPx(),
                        y = (railTopPx + fingerY - bubbleSizePx * 0.85f)
                            .roundToInt()
                            .coerceIn(0, (boundsPx - bubbleSizePx).coerceAtLeast(0)),
                    )
                },
            enter = fadeIn(tween(70)) + scaleIn(tween(110), initialScale = 0.82f, transformOrigin = TransformOrigin(1f, 0.5f)),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f, transformOrigin = TransformOrigin(1f, 0.5f)),
        ) {
            Column(
                modifier = Modifier
                    .size(BubbleSize)
                    .shadow(12.dp, BubbleShape)
                    .clip(BubbleShape)
                    .background(colors.card.copy(alpha = 1f))
                    .background(activeFill)
                    .border(BorderStroke(0.75.dp, colors.accentBorder), BubbleShape),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = bubbleLabel,
                    fontSize = 27.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    color = activeText,
                    maxLines = 1,
                    softWrap = false,
                )
                if (bubbleCount > 0) {
                    Text(
                        text = bubbleCount.toString(),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.contentMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** Room the pill rail needs at the trailing edge of the grid so icons never collide with it. */
internal val AlphaRailInset: Dp = AlphaRailWidth + RailEndMargin + 4.dp
