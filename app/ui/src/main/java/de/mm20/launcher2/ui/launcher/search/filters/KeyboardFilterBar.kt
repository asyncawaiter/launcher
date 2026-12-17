package de.mm20.launcher2.ui.launcher.search.filters

import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.CommandScope
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.dispatchQueryToTarget
import de.mm20.launcher2.ui.launcher.search.command.isPanesInstalled
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling
import de.mm20.launcher2.ui.settings.SettingsActivity

/**
 * Adaptive smoked-glass Command Deck docked above the keyboard (or screen bottom when unfolded):
 *
 * Unfolded (landscape / tablet):
 * - Expandable Inline Filter Matrix (2-row structured grid of all 9 search sources + reset + customize)
 * - Row 1 (when typing): Split-capsule Dispatch Row — AI Cluster (Panes 3×, Gemini, Claude, ChatGPT)
 *   on the left + Search & Apps Cluster (Google, Maps, YouTube, Play, Edit) on the right, using
 *   optically normalized 25dp squircle icons and crisp zero-overlap 3× AI icon tray.
 * - Row 2 (always visible): Split-capsule Control Bar — Scopes (All, Apps, People, Calendar, Files,
 *   Settings, Alerts) on the left + Live Power Toggles (Online, Hidden, 2-Col, Filters drawer) on the right.
 *
 * Cover (compact phone):
 * - Expandable Inline Filter Drawer (Online, Hidden, and all 9 search sources)
 * - Row 1 (when typing): Generous 26dp squircle Dispatch Row
 * - Row 2 (always visible): Scopes + Filters drawer toggle
 */
@Composable
fun KeyboardFilterBar(
    query: String,
    activeScope: CommandScope,
    scopeCounts: Map<CommandScope, Int>,
    filters: SearchFilters,
    isUsingCustomFilters: Boolean,
    unfoldedTwoColumnSearch: Boolean,
    onScopeSelected: (CommandScope) -> Unit,
    onToggleOnline: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleTwoColumn: () -> Unit,
    onFiltersChange: (SearchFilters) -> Unit,
    onResetFilters: () -> Unit,
    customDispatchTargetIds: List<String> = emptyList(),
    onDispatchExecuted: () -> Unit = {},
    onContentHeightChange: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = LocalDarkTheme.current
    val isUnfolded = LocalIsUnfolded.current
    val panesInstalled = remember { isPanesInstalled(context) }

    var showFilterDrawer by remember { mutableStateOf(false) }

    val deckBg = if (isDark) {
        lerp(Color(0xFF06070B), MaterialTheme.colorScheme.surfaceContainerLowest, 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val capsuleBg = if (isDark) {
        Color.White.copy(alpha = 0.055f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    }

    val capsuleBorder = if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
    }

    val hasQuery = query.isNotBlank()
    val dispatchTargets = remember(customDispatchTargetIds, isUnfolded, panesInstalled) {
        DispatchTarget.resolveForDeck(
            customIds = customDispatchTargetIds,
            isUnfolded = isUnfolded,
            panesInstalled = panesInstalled,
        )
    }

    val openSearchSettings = {
        context.startActivity(
            Intent(context, SettingsActivity::class.java).apply {
                putExtra(SettingsActivity.EXTRA_ROUTE, SettingsActivity.ROUTE_SEARCH)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onContentHeightChange(it.height) },
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = if (isDark) Color.White.copy(alpha = 0.11f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )

            // Expandable Inline Granular Filter & Options Drawer
            AnimatedVisibility(
                visible = showFilterDrawer,
                enter = fadeIn(tween(80)) + expandVertically(tween(110, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(65)) + shrinkVertically(tween(85, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom),
            ) {
                InlineFilterMatrixDrawer(
                    filters = filters,
                    isUsingCustomFilters = isUsingCustomFilters,
                    isUnfolded = isUnfolded,
                    isDark = isDark,
                    onFiltersChange = onFiltersChange,
                    onToggleOnline = onToggleOnline,
                    onToggleHidden = onToggleHidden,
                    onReset = onResetFilters,
                    onCustomize = {
                        showFilterDrawer = false
                        openSearchSettings()
                    },
                    onClose = { showFilterDrawer = false },
                )
            }

            if (isUnfolded) {
                UnfoldedCommandDeck(
                    query = query,
                    hasQuery = hasQuery,
                    activeScope = activeScope,
                    scopeCounts = scopeCounts,
                    filters = filters,
                    isUsingCustomFilters = isUsingCustomFilters,
                    unfoldedTwoColumnSearch = unfoldedTwoColumnSearch,
                    showFilterDrawer = showFilterDrawer,
                    dispatchTargets = dispatchTargets,
                    isDark = isDark,
                    capsuleBg = capsuleBg,
                    capsuleBorder = capsuleBorder,
                    onScopeSelected = { scope ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onScopeSelected(scope)
                    },
                    onToggleOnline = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleOnline()
                    },
                    onToggleHidden = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleHidden()
                    },
                    onToggleTwoColumn = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleTwoColumn()
                    },
                    onToggleFilterDrawer = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFilterDrawer = !showFilterDrawer
                    },
                    onDispatch = { target ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        dispatchQueryToTarget(context, target, query)
                        onDispatchExecuted()
                    },
                    onCustomize = openSearchSettings,
                )
            } else {
                CoverCommandDeck(
                    query = query,
                    hasQuery = hasQuery,
                    activeScope = activeScope,
                    scopeCounts = scopeCounts,
                    isUsingCustomFilters = isUsingCustomFilters,
                    showFilterDrawer = showFilterDrawer,
                    dispatchTargets = dispatchTargets,
                    isDark = isDark,
                    capsuleBg = capsuleBg,
                    capsuleBorder = capsuleBorder,
                    onScopeSelected = { scope ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onScopeSelected(scope)
                    },
                    onToggleFilterDrawer = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFilterDrawer = !showFilterDrawer
                    },
                    onDispatch = { target ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        dispatchQueryToTarget(context, target, query)
                        onDispatchExecuted()
                    },
                )
            }
        }
    }
}

@Composable
private fun UnfoldedCommandDeck(
    query: String,
    hasQuery: Boolean,
    activeScope: CommandScope,
    scopeCounts: Map<CommandScope, Int>,
    filters: SearchFilters,
    isUsingCustomFilters: Boolean,
    unfoldedTwoColumnSearch: Boolean,
    showFilterDrawer: Boolean,
    dispatchTargets: List<DispatchTarget>,
    isDark: Boolean,
    capsuleBg: Color,
    capsuleBorder: Color,
    onScopeSelected: (CommandScope) -> Unit,
    onToggleOnline: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleTwoColumn: () -> Unit,
    onToggleFilterDrawer: () -> Unit,
    onDispatch: (DispatchTarget) -> Unit,
    onCustomize: () -> Unit,
) {
    val aiTargets = remember(dispatchTargets) { dispatchTargets.filter { it.isAiTarget } }
    val webTargets = remember(dispatchTargets) { dispatchTargets.filter { !it.isAiTarget } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val useWideDispatchLabels = maxWidth >= 780.dp
        val useWideScopeLabels = maxWidth >= 900.dp
        val showToggleLabels = maxWidth >= 700.dp

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1 (auto-revealed when typing): Two semantic dispatch capsules (AI | Web & Apps)
            AnimatedVisibility(
                visible = hasQuery,
                enter = fadeIn(tween(80)) + expandVertically(tween(110, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(65)) + shrinkVertically(tween(85, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (aiTargets.isNotEmpty()) {
                        fun DispatchTarget.tileWeight(): Float = when (this) {
                            DispatchTarget.PanesAI -> 1.46f
                            DispatchTarget.ChatGPT, DispatchTarget.YouTube -> 1.14f
                            DispatchTarget.PlayStore, DispatchTarget.Maps -> 0.88f
                            else -> 1.0f
                        }
                        val aiWeight = aiTargets.sumOf { (it.tileWeight() * 100f).toDouble() }.toFloat()
                        val webWeight = (webTargets.sumOf { (it.tileWeight() * 100f).toDouble() }.toFloat() + 46f)
                            .coerceAtLeast(100f)
                        val aiCapsuleBg = if (isDark) {
                            lerp(capsuleBg, MaterialTheme.colorScheme.primary, 0.08f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        }
                        val aiCapsuleBorder = if (isDark) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        }

                        Surface(
                            modifier = Modifier
                                .weight(if (webTargets.isEmpty()) 1f else aiWeight)
                                .height(56.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = aiCapsuleBg,
                            border = BorderStroke(0.75.dp, aiCapsuleBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (target in aiTargets) {
                                    UnfoldedDispatchTile(
                                        target = target,
                                        isDark = isDark,
                                        showFullLabel = useWideDispatchLabels,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(target.tileWeight()),
                                        onClick = { onDispatch(target) },
                                    )
                                }
                            }
                        }

                        if (webTargets.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .weight(webWeight)
                                    .height(56.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = capsuleBg,
                                border = BorderStroke(0.75.dp, capsuleBorder),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (target in webTargets) {
                                        UnfoldedDispatchTile(
                                            target = target,
                                            isDark = isDark,
                                            showFullLabel = useWideDispatchLabels,
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .weight(target.tileWeight()),
                                            onClick = { onDispatch(target) },
                                        )
                                    }
                                    CustomizeDeckIconButton(
                                        isDark = isDark,
                                        onClick = onCustomize,
                                    )
                                }
                            }
                        }
                    } else if (webTargets.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = capsuleBg,
                            border = BorderStroke(0.75.dp, capsuleBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (target in webTargets) {
                                    UnfoldedDispatchTile(
                                        target = target,
                                        isDark = isDark,
                                        showFullLabel = useWideDispatchLabels,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(1f),
                                        onClick = { onDispatch(target) },
                                    )
                                }
                                CustomizeDeckIconButton(
                                    isDark = isDark,
                                    onClick = onCustomize,
                                )
                            }
                        }
                    }
                }
            }

            // Row 2 (always visible): Left Scopes Capsule + Right Power Toggles Capsule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Capsule: 7 crisp scopes (All, Apps, People, Cal, Files, Sys, Alerts)
                Surface(
                    modifier = Modifier
                        .weight(if (showToggleLabels) 1.92f else 2.35f)
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = capsuleBg,
                    border = BorderStroke(0.75.dp, capsuleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (scope in CommandScope.unfoldedDeckScopes) {
                            val isSelected = if (scope == CommandScope.All) {
                                activeScope == CommandScope.All && filters.allCategoriesEnabled
                            } else {
                                activeScope == scope
                            }
                            val count = when {
                                scope == CommandScope.All -> 0
                                hasQuery || scope == CommandScope.Alerts -> scopeCounts[scope] ?: 0
                                else -> 0
                            }
                            val segWeight = when (scope) {
                                CommandScope.All -> 0.62f
                                CommandScope.Apps -> 0.96f
                                CommandScope.People -> 1.12f
                                CommandScope.Calendar -> if (useWideScopeLabels) 1.24f else 0.88f
                                CommandScope.Files -> 0.94f
                                CommandScope.Settings -> if (useWideScopeLabels) 1.20f else 0.86f
                                CommandScope.Alerts -> 1.02f
                            }
                            UnfoldedScopeSegment(
                                scope = scope,
                                selected = isSelected,
                                count = count,
                                useFullLabel = useWideScopeLabels,
                                isDark = isDark,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(segWeight),
                                onClick = {
                                    val next = if (isSelected && scope != CommandScope.All) {
                                        CommandScope.All
                                    } else {
                                        scope
                                    }
                                    onScopeSelected(next)
                                },
                            )
                        }
                    }
                }

                // Right Capsule: Instant Power Toggles (Online, Hidden, 2-Col, Filters drawer)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = capsuleBg,
                    border = BorderStroke(0.75.dp, capsuleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PowerTogglePill(
                            iconRes = R.drawable.language_20px,
                            label = stringResource(R.string.command_deck_toggle_online),
                            showLabel = showToggleLabels,
                            active = filters.allowNetwork,
                            accentColor = MaterialTheme.colorScheme.primary,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1.04f),
                            onClick = onToggleOnline,
                        )
                        PowerTogglePill(
                            iconRes = if (filters.hiddenItems) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
                            label = stringResource(R.string.command_deck_toggle_hidden),
                            showLabel = showToggleLabels,
                            active = filters.hiddenItems,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1.06f),
                            onClick = onToggleHidden,
                        )
                        PowerTogglePill(
                            iconRes = R.drawable.splitscreen_right_20px,
                            label = stringResource(R.string.command_deck_toggle_two_col),
                            showLabel = showToggleLabels,
                            active = unfoldedTwoColumnSearch,
                            accentColor = MaterialTheme.colorScheme.primary,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(0.92f),
                            onClick = onToggleTwoColumn,
                        )
                        FilterDrawerToggleButton(
                            expanded = showFilterDrawer,
                            hasActiveBadge = isUsingCustomFilters,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(44.dp),
                            onClick = onToggleFilterDrawer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverCommandDeck(
    query: String,
    hasQuery: Boolean,
    activeScope: CommandScope,
    scopeCounts: Map<CommandScope, Int>,
    isUsingCustomFilters: Boolean,
    showFilterDrawer: Boolean,
    dispatchTargets: List<DispatchTarget>,
    isDark: Boolean,
    capsuleBg: Color,
    capsuleBorder: Color,
    onScopeSelected: (CommandScope) -> Unit,
    onToggleFilterDrawer: () -> Unit,
    onDispatch: (DispatchTarget) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1 (when typing): Generous 26dp optical-matched squircle Dispatch Row
        AnimatedVisibility(
            visible = hasQuery,
            enter = fadeIn(tween(80)) + expandVertically(tween(110, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(65)) + shrinkVertically(tween(85, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (target in dispatchTargets) {
                    CoverDispatchTile(
                        target = target,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                        onClick = { onDispatch(target) },
                    )
                }
            }
        }

        // Row 2: Scopes capsule + Filters drawer button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                color = capsuleBg,
                border = BorderStroke(0.75.dp, capsuleBorder),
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
                        val count = if (hasQuery || scope == CommandScope.Alerts) {
                            scopeCounts[scope] ?: 0
                        } else 0
                        CoverScopeSegment(
                            scope = scope,
                            selected = isSelected,
                            count = count,
                            isDark = isDark,
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1f),
                            onClick = {
                                val next = if (isSelected) CommandScope.All else scope
                                onScopeSelected(next)
                            },
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .width(48.dp)
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                color = capsuleBg,
                border = BorderStroke(0.75.dp, capsuleBorder),
            ) {
                FilterDrawerToggleButton(
                    expanded = showFilterDrawer,
                    hasActiveBadge = isUsingCustomFilters,
                    isDark = isDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(3.dp),
                    onClick = onToggleFilterDrawer,
                )
            }
        }
    }
}

private data class SourceFilterOption(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val selected: Boolean,
    val onToggle: () -> SearchFilters,
)

@Composable
private fun InlineFilterMatrixDrawer(
    filters: SearchFilters,
    isUsingCustomFilters: Boolean,
    isUnfolded: Boolean,
    isDark: Boolean,
    onFiltersChange: (SearchFilters) -> Unit,
    onToggleOnline: () -> Unit,
    onToggleHidden: () -> Unit,
    onReset: () -> Unit,
    onCustomize: () -> Unit,
    onClose: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val allCategoriesEnabled = filters.allCategoriesEnabled

    val allOptions = listOf(
        SourceFilterOption(
            labelRes = R.string.search_scope_apps,
            iconRes = R.drawable.apps_24px,
            selected = filters.apps && !allCategoriesEnabled,
            onToggle = { filters.toggleApps() },
        ),
        SourceFilterOption(
            labelRes = R.string.command_deck_filter_shortcuts,
            iconRes = R.drawable.mobile_arrow_up_right_24px,
            selected = filters.shortcuts && !allCategoriesEnabled,
            onToggle = { filters.toggleShortcuts() },
        ),
        SourceFilterOption(
            labelRes = R.string.search_scope_people,
            iconRes = R.drawable.person_24px,
            selected = filters.contacts && !allCategoriesEnabled,
            onToggle = { filters.toggleContacts() },
        ),
        SourceFilterOption(
            labelRes = if (isUnfolded) R.string.search_scope_calendar_full else R.string.search_scope_calendar,
            iconRes = R.drawable.today_24px,
            selected = filters.events && !allCategoriesEnabled,
            onToggle = { filters.toggleEvents() },
        ),
        SourceFilterOption(
            labelRes = R.string.search_scope_files,
            iconRes = R.drawable.description_24px,
            selected = filters.files && !allCategoriesEnabled,
            onToggle = { filters.toggleFiles() },
        ),
        SourceFilterOption(
            labelRes = R.string.command_deck_filter_wiki,
            iconRes = R.drawable.wikipedia,
            selected = filters.articles && !allCategoriesEnabled,
            onToggle = { filters.toggleArticles() },
        ),
        SourceFilterOption(
            labelRes = R.string.command_deck_filter_web,
            iconRes = R.drawable.public_24px,
            selected = filters.websites && !allCategoriesEnabled,
            onToggle = { filters.toggleWebsites() },
        ),
        SourceFilterOption(
            labelRes = R.string.command_deck_filter_places,
            iconRes = R.drawable.location_on_24px,
            selected = filters.places && !allCategoriesEnabled,
            onToggle = { filters.togglePlaces() },
        ),
        SourceFilterOption(
            labelRes = R.string.command_deck_filter_tools,
            iconRes = R.drawable.handyman_24px,
            selected = filters.tools && !allCategoriesEnabled,
            onToggle = { filters.toggleTools() },
        ),
    )

    val gridRows = if (isUnfolded) {
        listOf(allOptions.subList(0, 5), allOptions.subList(5, 9))
    } else {
        allOptions.chunked(3)
    }

    val panelBg = if (isDark) {
        Color.White.copy(alpha = 0.045f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
    }
    val panelBorder = if (isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isUnfolded) 12.dp else 8.dp,
                end = if (isUnfolded) 12.dp else 8.dp,
                top = 8.dp,
            ),
        shape = RoundedCornerShape(20.dp),
        color = panelBg,
        border = BorderStroke(0.75.dp, panelBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header with section eyebrow + Reset / Customize / Close actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.command_deck_sources_header).uppercase(),
                    fontSize = 11.sp,
                    letterSpacing = 0.9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
                Spacer(modifier = Modifier.weight(1f))
                if (isUsingCustomFilters) {
                    DrawerActionChip(
                        iconRes = R.drawable.restart_alt_20px,
                        label = stringResource(R.string.command_deck_reset),
                        isDark = isDark,
                        accent = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onReset()
                        },
                    )
                }
                DrawerActionChip(
                    iconRes = R.drawable.edit_20px,
                    label = stringResource(R.string.command_deck_customize),
                    isDark = isDark,
                    accent = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCustomize()
                    },
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDark) Color.White.copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close_20px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Cover screen exposes Online + Hidden toggles inside drawer too
            if (!isUnfolded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SourceToggleTile(
                        iconRes = R.drawable.language_20px,
                        label = stringResource(R.string.search_filter_online),
                        selected = filters.allowNetwork,
                        accentColor = MaterialTheme.colorScheme.primary,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleOnline()
                        },
                    )
                    SourceToggleTile(
                        iconRes = if (filters.hiddenItems) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
                        label = stringResource(R.string.preference_hidden_items),
                        selected = filters.hiddenItems,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHidden()
                        },
                    )
                }
            }

            // Structured source grid: 5+4 on unfolded, 3x3 on cover (zero text truncation!)
            for (rowItems in gridRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    for (opt in rowItems) {
                        SourceToggleTile(
                            iconRes = opt.iconRes,
                            label = stringResource(opt.labelRes),
                            selected = opt.selected,
                            accentColor = MaterialTheme.colorScheme.primary,
                            isDark = isDark,
                            compact = !isUnfolded,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onFiltersChange(opt.onToggle())
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionChip(
    @DrawableRes iconRes: Int,
    label: String,
    isDark: Boolean,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        accent -> MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.20f else 0.14f)
        isDark -> Color.White.copy(alpha = 0.07f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = fg,
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun SourceToggleTile(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    accentColor: Color,
    isDark: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val bg by animateColorAsState(
        targetValue = when {
            selected && isDark -> accentColor.copy(alpha = 0.22f)
            selected -> accentColor.copy(alpha = 0.16f)
            isDark -> Color.White.copy(alpha = 0.055f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(80),
        label = "sourceBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> accentColor.copy(alpha = 0.55f)
            isDark -> Color.White.copy(alpha = 0.08f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        },
        animationSpec = tween(80),
        label = "sourceBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
        animationSpec = tween(80),
        label = "sourceFg",
    )

    Surface(
        modifier = modifier
            .height(if (compact) 44.dp else 46.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = BorderStroke(if (selected) 1.dp else 0.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(if (compact) 20.dp else 21.dp),
                tint = if (selected) accentColor else contentColor,
            )
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
            Text(
                text = label,
                fontSize = if (compact) 13.sp else 13.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun UnfoldedScopeSegment(
    scope: CommandScope,
    selected: Boolean,
    count: Int,
    useFullLabel: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val accent = MaterialTheme.colorScheme.primary
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && isDark -> accent.copy(alpha = 0.22f)
            selected -> accent.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(80),
        label = "uScopeBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.52f) else Color.Transparent,
        animationSpec = tween(80),
        label = "uScopeBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.84f),
        animationSpec = tween(80),
        label = "uScopeFg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) accent else contentColor,
        animationSpec = tween(80),
        label = "uScopeIcon",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (scope != CommandScope.All) {
                Icon(
                    painter = painterResource(scope.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = iconTint,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = stringResource(if (useFullLabel) scope.unfoldedLabelRes else scope.labelRes),
                fontSize = 13.5.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (selected) accent
                        else accent.copy(alpha = 0.24f)
                    )
                    .padding(horizontal = 4.5.dp, vertical = 0.5.dp),
            ) {
                Text(
                    text = if (count > 99) "99+" else count.toString(),
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else accent,
                )
            }
        }
    }
}

@Composable
private fun CoverScopeSegment(
    scope: CommandScope,
    selected: Boolean,
    count: Int,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val accent = MaterialTheme.colorScheme.primary
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && isDark -> accent.copy(alpha = 0.22f)
            selected -> accent.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(80),
        label = "cScopeBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.50f) else Color.Transparent,
        animationSpec = tween(80),
        label = "cScopeBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.84f),
        animationSpec = tween(80),
        label = "cScopeFg",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(scope.iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) accent else contentColor,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(scope.labelRes),
                fontSize = 11.sp,
                lineHeight = 12.sp,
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
                    .padding(top = 3.dp, end = 4.dp)
                    .clip(CircleShape)
                    .background(accent)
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

@Composable
private fun PowerTogglePill(
    @DrawableRes iconRes: Int,
    label: String,
    showLabel: Boolean,
    active: Boolean,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val bg by animateColorAsState(
        targetValue = when {
            active && isDark -> accentColor.copy(alpha = 0.20f)
            active -> accentColor.copy(alpha = 0.15f)
            else -> Color.Transparent
        },
        animationSpec = tween(80),
        label = "toggleBg",
    )
    val border by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.48f) else Color.Transparent,
        animationSpec = tween(80),
        label = "toggleBorder",
    )
    val fg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        animationSpec = tween(80),
        label = "toggleFg",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                modifier = Modifier.size(19.dp),
                tint = if (active) accentColor else fg,
            )
            if (showLabel) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    fontSize = 13.sp,
                    letterSpacing = (-0.15).sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun FilterDrawerToggleButton(
    expanded: Boolean,
    hasActiveBadge: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val accent = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        targetValue = when {
            expanded && isDark -> accent.copy(alpha = 0.24f)
            expanded -> accent.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        animationSpec = tween(80),
        label = "drawerBtnBg",
    )
    val border by animateColorAsState(
        targetValue = if (expanded) accent.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(80),
        label = "drawerBtnBorder",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(
                if (expanded) R.drawable.keyboard_arrow_down_24px else R.drawable.tune_24px
            ),
            contentDescription = stringResource(R.string.command_deck_toggle_filters),
            modifier = Modifier.size(20.dp),
            tint = if (expanded || hasActiveBadge) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasActiveBadge && !expanded) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary),
            )
        }
    }
}

@Composable
private fun CustomizeDeckIconButton(
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
            .width(38.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(
                if (isDark) Color.White.copy(alpha = 0.045f)
                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.edit_20px),
            contentDescription = stringResource(R.string.command_deck_customize),
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}

private val dispatchIconCache = ConcurrentHashMap<String, Drawable>()
private val dispatchIconMissing = ConcurrentHashMap.newKeySet<String>()

@Composable
private fun rememberPackageIconAsync(packageName: String?): Drawable? {
    val context = LocalContext.current
    val cached = remember(packageName) {
        if (packageName == null) null else dispatchIconCache[packageName]
    }
    val loaded by produceState<Drawable?>(initialValue = cached, key1 = packageName) {
        if (packageName == null || value != null || packageName in dispatchIconMissing) return@produceState
        val drawable = withContext(Dispatchers.IO) {
            context.packageManager.getApplicationIconOrNull(packageName)
        }
        if (drawable != null) {
            dispatchIconCache[packageName] = drawable
            value = drawable
        } else {
            dispatchIconMissing.add(packageName)
        }
    }
    return loaded
}

@Composable
private fun UnfoldedDispatchTile(
    target: DispatchTarget,
    isDark: Boolean,
    showFullLabel: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val isPanes = target == DispatchTarget.PanesAI

    val appDrawable = rememberPackageIconAsync(target.appPackage)
    val geminiIcon = rememberPackageIconAsync(if (isPanes) "com.google.android.apps.bard" else null)
    val claudeIcon = rememberPackageIconAsync(if (isPanes) "com.anthropic.claude" else null)
    val gptIcon = rememberPackageIconAsync(if (isPanes) "com.openai.chatgpt" else null)
    val panesAiDrawables = remember(isPanes, geminiIcon, claudeIcon, gptIcon) {
        if (!isPanes) emptyList() else listOfNotNull(geminiIcon, claudeIcon, gptIcon)
    }

    val accent = MaterialTheme.colorScheme.primary
    val bg = when {
        isPanes && isDark -> accent.copy(alpha = 0.22f)
        isPanes -> accent.copy(alpha = 0.16f)
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
    }
    val border = when {
        isPanes -> BorderStroke(1.dp, accent.copy(alpha = 0.55f))
        isDark -> BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isPanes && panesAiDrawables.isNotEmpty()) {
                // Clean side-by-side 3-icon mini-dock (zero muddy overlap)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isDark) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.55f))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    panesAiDrawables.forEach { drawable ->
                        AsyncImage(
                            model = drawable,
                            contentDescription = null,
                            modifier = Modifier
                                .size(19.dp)
                                .clip(RoundedCornerShape(5.dp)),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = target.unfoldedLabel,
                    fontSize = 13.5.sp,
                    letterSpacing = (-0.1).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            } else {
                NormalizedAppIcon(
                    target = target,
                    appDrawable = appDrawable,
                    size = 26.dp,
                    isDark = isDark,
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (showFullLabel) target.unfoldedLabel else target.shortLabel,
                    fontSize = 13.5.sp,
                    letterSpacing = (-0.15).sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun CoverDispatchTile(
    target: DispatchTarget,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(15.dp)
    val isPanes = target == DispatchTarget.PanesAI

    val appDrawable = rememberPackageIconAsync(target.appPackage)
    val accent = MaterialTheme.colorScheme.primary
    val bg = when {
        isPanes && isDark -> accent.copy(alpha = 0.22f)
        isPanes -> accent.copy(alpha = 0.16f)
        isDark -> Color.White.copy(alpha = 0.065f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
    }
    val border = when {
        isPanes -> BorderStroke(1.dp, accent.copy(alpha = 0.55f))
        isDark -> BorderStroke(0.5.dp, Color.White.copy(alpha = 0.09f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
    }

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bg,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isPanes) {
                Text(
                    text = "3× AI",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                NormalizedAppIcon(
                    target = target,
                    appDrawable = appDrawable,
                    size = 26.dp,
                    isDark = isDark,
                )
            }
        }
    }
}

/**
 * Renders every dispatch icon inside a uniform rounded-squircle silhouette so vector icons
 * (like Google's G) match the exact optical size and shape of native AdaptiveIconDrawables.
 */
@Composable
private fun NormalizedAppIcon(
    target: DispatchTarget,
    appDrawable: Any?,
    size: Dp,
    isDark: Boolean,
) {
    val shape = RoundedCornerShape(size * 0.30f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    if (appDrawable != null) {
        AsyncImage(
            model = appDrawable,
            contentDescription = target.label,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .border(0.5.dp, rimColor, shape),
        )
    } else if (target == DispatchTarget.Google) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(Color.White)
                .border(0.5.dp, rimColor, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(target.iconRes),
                contentDescription = target.label,
                modifier = Modifier.size(size * 0.68f),
                tint = Color.Unspecified,
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                .border(0.5.dp, rimColor, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(target.iconRes),
                contentDescription = target.label,
                modifier = Modifier.size(size * 0.68f),
                tint = if (target.tintUnspecified) Color.Unspecified else MaterialTheme.colorScheme.primary,
            )
        }
    }
}
