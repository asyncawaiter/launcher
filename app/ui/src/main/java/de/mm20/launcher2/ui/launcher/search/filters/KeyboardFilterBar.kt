package de.mm20.launcher2.ui.launcher.search.filters

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ui.launcher.search.command.CommandScope
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.dispatchQueryToTarget
import de.mm20.launcher2.ui.launcher.search.command.isPanesInstalled
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/**
 * Smoked-glass Command Deck docked directly above the keyboard:
 * - Row 1 (always visible): Sleek borderless segmented scope bar (Apps, People, Cal, Files, Sys, Alerts).
 * - Row 2 (auto-revealed when typing): Clean 1-tap Deep App Dispatch pills rendered with real native app icons,
 *   including an overlapping 3-AI cluster pill for Panes 3× on unfolded displays.
 */
@Composable
fun KeyboardFilterBar(
    query: String,
    activeScope: CommandScope,
    scopeCounts: Map<CommandScope, Int>,
    onScopeSelected: (CommandScope) -> Unit,
    customDispatchTargetIds: List<String> = emptyList(),
    onDispatchExecuted: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = LocalDarkTheme.current
    val isUnfolded = LocalIsUnfolded.current
    val panesInstalled = remember { isPanesInstalled(context) }

    val deckBg = if (isDark) {
        lerp(Color(0xFF06070A), MaterialTheme.colorScheme.surfaceContainerLowest, 0.18f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val trackBg = if (isDark) {
        Color.White.copy(alpha = 0.045f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    }

    val hasQuery = query.isNotBlank()
    val dispatchTargets = remember(customDispatchTargetIds, isUnfolded, panesInstalled) {
        DispatchTarget.resolveForDeck(
            customIds = customDispatchTargetIds,
            isUnfolded = isUnfolded,
            panesInstalled = panesInstalled,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .consumeAllScrolling()
            .background(deckBg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = if (isDark) Color.White.copy(alpha = 0.09f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )

        // Row 2: 1-tap Deep App Dispatch bar with real native app icons
        AnimatedVisibility(
            visible = hasQuery,
            enter = fadeIn(tween(150)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (target in dispatchTargets) {
                    DispatchPill(
                        target = target,
                        isUnfolded = isUnfolded,
                        isDark = isDark,
                        modifier = Modifier.weight(if (target == DispatchTarget.PanesAI && isUnfolded) 1.25f else 1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dispatchQueryToTarget(context, target, query)
                            onDispatchExecuted()
                        },
                    )
                }
            }
        }

        // Row 1: Unified borderless segmented scope track
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp)
                .height(48.dp),
            shape = RoundedCornerShape(18.dp),
            color = trackBg,
            border = BorderStroke(
                0.5.dp,
                if (isDark) Color.White.copy(alpha = 0.06f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (scope in CommandScope.deckScopes) {
                    val isSelected = activeScope == scope
                    val count = scopeCounts[scope] ?: 0
                    ScopeSegment(
                        scope = scope,
                        selected = isSelected,
                        count = if (hasQuery || scope == CommandScope.Alerts) count else 0,
                        isUnfolded = isUnfolded,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = if (isSelected) CommandScope.All else scope
                            onScopeSelected(next)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopeSegment(
    scope: CommandScope,
    selected: Boolean,
    count: Int,
    isUnfolded: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && isDark -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "scopeBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
        },
        animationSpec = tween(160),
        label = "scopeFg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else contentColor,
        animationSpec = tween(160),
        label = "scopeIcon",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(bgColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isUnfolded) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(scope.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconTint,
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = stringResource(scope.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (count > 0) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = if (count > 99) "99+" else count.toString(),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(scope.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = iconTint,
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = stringResource(scope.labelRes),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
                if (count > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 3.dp, end = 5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                    ) {
                        Text(
                            text = if (count > 9) "9+" else count.toString(),
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DispatchPill(
    target: DispatchTarget,
    isUnfolded: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(15.dp)
    val isPanes = target == DispatchTarget.PanesAI

    val appDrawable = remember(target.appPackage) {
        target.appPackage?.let { context.packageManager.getApplicationIconOrNull(it) }
    }
    val panesAiDrawables = remember(isPanes) {
        if (!isPanes) emptyList()
        else listOf(
            "com.google.android.apps.bard",
            "com.anthropic.claude",
            "com.openai.chatgpt",
        ).mapNotNull { context.packageManager.getApplicationIconOrNull(it) }
    }

    val bg = when {
        isPanes && isDark -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
        isPanes -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
        isDark -> Color.White.copy(alpha = 0.065f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val border = when {
        isPanes -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        isDark -> BorderStroke(0.5.dp, Color.White.copy(alpha = 0.07f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    }
    val fg = if (isPanes) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (isUnfolded) 8.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isPanes && panesAiDrawables.isNotEmpty()) {
                // Overlapping 3-AI icon stack (Gemini + Claude + ChatGPT)
                val iconSize = if (isUnfolded) 18.dp else 16.dp
                val step = if (isUnfolded) 11.dp else 9.dp
                Box(
                    modifier = Modifier
                        .width(iconSize + step * (panesAiDrawables.size - 1))
                        .height(iconSize),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    panesAiDrawables.forEachIndexed { idx, drawable ->
                        AsyncImage(
                            model = drawable,
                            contentDescription = null,
                            modifier = Modifier
                                .offset(x = step * idx)
                                .size(iconSize)
                                .clip(CircleShape)
                                .border(1.dp, bg, CircleShape),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isUnfolded) "3× AI" else "3×",
                    fontSize = if (isUnfolded) 12.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            } else {
                val iconSize = if (isUnfolded) 20.dp else 23.dp
                if (appDrawable != null) {
                    AsyncImage(
                        model = appDrawable,
                        contentDescription = target.label,
                        modifier = Modifier
                            .size(iconSize)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                } else {
                    Icon(
                        painter = painterResource(target.iconRes),
                        contentDescription = target.label,
                        modifier = Modifier.size(if (isUnfolded) 18.dp else 20.dp),
                        tint = if (target.tintUnspecified) Color.Unspecified else MaterialTheme.colorScheme.primary,
                    )
                }
                if (isUnfolded) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = target.shortLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
