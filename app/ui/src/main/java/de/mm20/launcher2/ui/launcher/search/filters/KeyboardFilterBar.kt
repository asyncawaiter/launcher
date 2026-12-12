package de.mm20.launcher2.ui.launcher.search.filters

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import de.mm20.launcher2.ui.launcher.search.command.CommandScope
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.dispatchQueryToTarget
import de.mm20.launcher2.ui.launcher.search.command.isPanesInstalled
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/**
 * Zero-scroll power-user Command Deck docked directly above the keyboard:
 * - Row 1: 6 high-signal scopes (Apps, People, Cal, Files, Sys, Alerts) evenly fitted across the width.
 *          Tap any scope to solo-filter (or browse live zero-query view); tap again to return to All.
 * - Row 2: 1-tap Deep App Dispatch targets (auto-revealed as soon as you type 1+ character).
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
        lerp(Color(0xFF07080B), MaterialTheme.colorScheme.surfaceContainerLowest, 0.25f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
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
            color = if (isDark) Color.White.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )

        // Row 2 (above Row 1 visually when typing so scopes stay glued right above keys, or
        // put Dispatch on top and Scopes at bottom right next to thumb):
        // Putting Dispatch Row right above Scopes keeps the 6 Scope buttons at a fixed muscle-memory Y!
        AnimatedVisibility(
            visible = hasQuery,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (target in dispatchTargets) {
                        DispatchPill(
                            target = target,
                            isUnfolded = isUnfolded,
                            isDark = isDark,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dispatchQueryToTarget(context, target, query)
                                onDispatchExecuted()
                            },
                        )
                    }
                }
                HorizontalDivider(
                    color = if (isDark) Color.White.copy(alpha = 0.06f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }
        }

        // Row 1: 6 evenly-spaced zero-scroll Scope Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (scope in CommandScope.deckScopes) {
                val isSelected = activeScope == scope
                val count = scopeCounts[scope] ?: 0
                ScopePill(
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

@Composable
private fun ScopePill(
    scope: CommandScope,
    selected: Boolean,
    count: Int,
    isUnfolded: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
    } else {
        BorderStroke(
            0.5.dp,
            if (isDark) Color.White.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    }

    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = containerColor,
        border = border,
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
                    tint = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(scope.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (count > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (count > 99) "99+" else count.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(scope.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                    )
                    if (count > 0) {
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (count > 9) "9+" else count.toString(),
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = stringResource(scope.labelRes),
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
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
    val shape = RoundedCornerShape(10.dp)
    val isPanes = target == DispatchTarget.PanesAI
    val bg = when {
        isPanes -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.72f else 0.85f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    }
    val fg = if (isPanes) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = BorderStroke(
            if (isPanes) 0.75.dp else 0.5.dp,
            when {
                isPanes -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                isDark -> Color.White.copy(alpha = 0.10f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (isUnfolded) 6.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(target.iconRes),
                contentDescription = target.label,
                modifier = Modifier.size(if (isUnfolded) 17.dp else 15.dp),
                tint = if (target.tintUnspecified) Color.Unspecified else MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(if (isUnfolded) 5.dp else 3.dp))
            Text(
                text = if (isUnfolded) target.label else target.shortLabel,
                fontSize = if (isUnfolded) 12.sp else 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
