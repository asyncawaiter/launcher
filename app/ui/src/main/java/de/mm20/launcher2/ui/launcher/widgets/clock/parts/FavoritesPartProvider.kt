package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.theme.transparency.transparency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class FavoritesPartProvider : PartProvider, KoinComponent {

    private val appRepository: AppRepository by inject()
    private val uiSettings: UiSettings by inject()

    override fun getRanking(context: Context): Flow<Int> = flow {
        emit(Int.MAX_VALUE)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Component(compactLayout: Boolean) {
        val gridSettings = LocalGridSettings.current
        val iconSize = gridSettings.iconSize
        val isUnfolded = LocalIsUnfolded.current
        val foldableSettings = LocalFoldableSettings.current
        val bottomSheetManager = LocalBottomSheetManager.current
        val hapticFeedback = LocalHapticFeedback.current

        val coverDockRows by uiSettings.dockRows.collectAsState(1)
        val dockRows = (if (isUnfolded && foldableSettings.separateLayout) {
            foldableSettings.unfoldedHomeScreenDockRows
        } else {
            coverDockRows
        }).coerceIn(1, 6)

        val dockKeys by uiSettings.dockApps.collectAsState(emptyList())
        val showBackground by uiSettings.dockShowBackground.collectAsState(true)
        val allApps by remember { appRepository.findMany() }.collectAsState(emptyList())

        val appsByKey = remember(allApps) { allApps.associateBy { it.key } }
        val dockApps = remember(dockKeys, appsByKey) {
            dockKeys.mapNotNull { appsByKey[it] }
        }

        val pillShape = RoundedCornerShape(28.dp)
        val surfaceAlpha = (MaterialTheme.transparency.surface * 0.78f).coerceIn(0.45f, 0.88f)
        val pillColor = if (showBackground) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = surfaceAlpha)
        } else {
            Color.Transparent
        }
        val pillBorder = if (showBackground) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        } else {
            null
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (dockApps.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .wrapContentWidth()
                        .clip(pillShape)
                        .combinedClickable(
                            onClick = { bottomSheetManager.showConfigureDockSheet() },
                            onLongClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                bottomSheetManager.showConfigureDockSheet()
                            },
                        ),
                    shape = pillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    tonalElevation = 2.dp,
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.add_20px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.dock_setup_action),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                return@BoxWithConstraints
            }

            // Use a fixed per-icon slot size so a small dock stays a sleek bottom pill
            // instead of stretching GridItem's aspectRatio(1f) vertically across the screen.
            val slotSize = (iconSize + 12).coerceIn(48, 76).dp
            val iconSpacing = 4.dp
            val pillHorizontalPadding = 12.dp
            val usableWidth = (maxWidth - pillHorizontalPadding * 2).coerceAtLeast(slotSize)
            val maxFitPerRow = ((usableWidth + iconSpacing) / (slotSize + iconSpacing))
                .toInt()
                .coerceAtLeast(1)
            val perRow = maxFitPerRow.coerceAtMost(gridSettings.columnCount.coerceAtLeast(1))
            val visibleApps = dockApps.take(perRow * dockRows)
            val rows = remember(visibleApps, perRow) { visibleApps.chunked(perRow) }

            Surface(
                modifier = Modifier
                    .wrapContentWidth()
                    .clip(pillShape)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            bottomSheetManager.showConfigureDockSheet()
                        },
                    ),
                shape = pillShape,
                color = pillColor,
                border = pillBorder,
                tonalElevation = if (showBackground) 2.dp else 0.dp,
                shadowElevation = if (showBackground) 2.dp else 0.dp,
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = pillHorizontalPadding,
                        vertical = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    for (rowApps in rows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(iconSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (app in rowApps) {
                                key(app.key) {
                                    Box(
                                        modifier = Modifier.size(slotSize),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        GridItem(
                                            modifier = Modifier.size(slotSize),
                                            item = app,
                                            showLabels = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
