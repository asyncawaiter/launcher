package de.mm20.launcher2.ui.settings.foldable

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.Banner
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SliderPreference
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.launcher.sheets.ConfigureDockSheet
import kotlinx.serialization.Serializable

@Serializable
data object FoldableSettingsRoute : NavKey

@Composable
fun FoldableSettingsScreen() {
    val viewModel: FoldableSettingsScreenVM = viewModel(factory = FoldableSettingsScreenVM.Factory)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    var showConfigureDockSheet by remember { mutableStateOf(false) }

    val isUnfolded = configuration.smallestScreenWidthDp >= 600
    val postureText = stringResource(
        if (isUnfolded) R.string.preference_foldable_posture_unfolded
        else R.string.preference_foldable_posture_cover,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
    )

    PreferenceScreen(title = stringResource(R.string.preference_screen_foldable)) {
        item {
            Banner(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                text = postureText,
                icon = R.drawable.dashboard_2_24px,
            )
        }
        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.preference_foldable_separate_layout),
                    summary = stringResource(R.string.preference_foldable_separate_layout_summary),
                    value = settings.separateLayout,
                    onValueChanged = { viewModel.setSeparateLayout(it) },
                )
            }
        }
        item {
            AnimatedVisibility(settings.separateLayout) {
                PreferenceCategory(
                    title = stringResource(R.string.preference_category_foldable_grid)
                ) {
                    SliderPreference(
                        title = stringResource(R.string.preference_foldable_grid_columns),
                        value = settings.unfoldedGridColumnCount,
                        min = 4,
                        max = 16,
                        onValueChanged = { viewModel.setUnfoldedGridColumnCount(it) },
                    )
                    SliderPreference(
                        title = stringResource(R.string.preference_foldable_grid_icon_size),
                        value = settings.unfoldedGridIconSize,
                        min = 32,
                        max = 72,
                        step = 4,
                        onValueChanged = { viewModel.setUnfoldedGridIconSize(it) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_grid_labels),
                        summary = stringResource(R.string.preference_foldable_grid_labels_summary),
                        value = settings.unfoldedGridLabels,
                        onValueChanged = { viewModel.setUnfoldedGridLabels(it) },
                    )
                    SliderPreference(
                        title = stringResource(R.string.preference_foldable_frequently_used_rows),
                        value = settings.unfoldedFavoritesFrequentlyUsedRows,
                        min = 1,
                        max = 6,
                        onValueChanged = { viewModel.setUnfoldedFavoritesFrequentlyUsedRows(it) },
                    )
                }
            }
        }
        item {
            AnimatedVisibility(settings.separateLayout) {
                PreferenceCategory(
                    title = stringResource(R.string.preference_category_foldable_homescreen)
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_dock),
                        summary = stringResource(R.string.preference_foldable_dock_summary),
                        value = settings.unfoldedHomeScreenDock,
                        onValueChanged = { viewModel.setUnfoldedHomeScreenDock(it) },
                    )
                    AnimatedVisibility(settings.unfoldedHomeScreenDock) {
                        Column {
                            Preference(
                                title = stringResource(R.string.dock_configure_title),
                                summary = stringResource(R.string.dock_configure_summary),
                                onClick = { showConfigureDockSheet = true },
                            )
                            SliderPreference(
                                title = stringResource(R.string.preference_foldable_dock_rows),
                                value = settings.unfoldedHomeScreenDockRows,
                                min = 1,
                                max = 6,
                                onValueChanged = { viewModel.setUnfoldedHomeScreenDockRows(it) },
                            )
                        }
                    }
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_widgets_on_home),
                        summary = stringResource(R.string.preference_foldable_widgets_on_home_summary),
                        value = settings.unfoldedHomeScreenWidgets,
                        onValueChanged = { viewModel.setUnfoldedHomeScreenWidgets(it) },
                    )
                    AnimatedVisibility(settings.unfoldedHomeScreenWidgets) {
                        SwitchPreference(
                            title = stringResource(R.string.preference_foldable_split_home),
                            summary = stringResource(R.string.preference_foldable_split_home_summary),
                            value = settings.unfoldedSplitHomeLayout,
                            onValueChanged = { viewModel.setUnfoldedSplitHomeLayout(it) },
                        )
                    }
                }
            }
        }
        item {
            AnimatedVisibility(settings.separateLayout) {
                PreferenceCategory(
                    title = stringResource(R.string.preference_category_foldable_widgets)
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_separate_widgets),
                        summary = stringResource(R.string.preference_foldable_separate_widgets_summary),
                        value = settings.unfoldedSeparateWidgets,
                        onValueChanged = { viewModel.setUnfoldedSeparateWidgets(it) },
                    )
                    ListPreference(
                        title = stringResource(R.string.preference_foldable_widget_columns),
                        value = settings.unfoldedWidgetColumns,
                        items = listOf(
                            stringResource(R.string.preference_foldable_widget_columns_1) to 1,
                            stringResource(R.string.preference_foldable_widget_columns_2) to 2,
                            stringResource(R.string.preference_foldable_widget_columns_3) to 3,
                        ),
                        onValueChanged = {
                            if (it != null) viewModel.setUnfoldedWidgetColumns(it)
                        },
                    )
                    AnimatedVisibility(settings.unfoldedSeparateWidgets) {
                        SliderPreference(
                            title = stringResource(R.string.preference_foldable_widget_drawer_pages),
                            value = settings.unfoldedWidgetDrawerPageCount,
                            min = WidgetScreenTarget.MIN_PAGES,
                            max = WidgetScreenTarget.MAX_PAGES,
                            onValueChanged = { viewModel.setUnfoldedWidgetDrawerPageCount(it) },
                        )
                    }
                    AnimatedVisibility(settings.unfoldedSeparateWidgets) {
                        Preference(
                            title = stringResource(R.string.preference_foldable_copy_widgets),
                            summary = stringResource(R.string.preference_foldable_copy_widgets_summary),
                            onClick = {
                                viewModel.copyCoverWidgetsToUnfolded { copied ->
                                    val msg = if (copied > 0) {
                                        context.getString(R.string.preference_foldable_copy_widgets_done, copied)
                                    } else {
                                        context.getString(R.string.preference_foldable_copy_widgets_none)
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }
        item {
            AnimatedVisibility(settings.separateLayout) {
                PreferenceCategory(
                    title = stringResource(R.string.preference_category_foldable_display)
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_allow_rotation),
                        summary = stringResource(R.string.preference_foldable_allow_rotation_summary),
                        value = settings.unfoldedAllowRotation,
                        onValueChanged = { viewModel.setUnfoldedAllowRotation(it) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.preference_foldable_hinge_margin),
                        summary = stringResource(R.string.preference_foldable_hinge_margin_summary),
                        value = settings.unfoldedHingeMargin,
                        onValueChanged = { viewModel.setUnfoldedHingeMargin(it) },
                    )
                    ListPreference(
                        title = stringResource(R.string.preference_foldable_content_width),
                        value = settings.unfoldedContentMaxWidth,
                        items = listOf(
                            stringResource(R.string.preference_foldable_content_width_full) to 0,
                            stringResource(R.string.preference_foldable_content_width_wide) to 720,
                            stringResource(R.string.preference_foldable_content_width_compact) to 600,
                        ),
                        onValueChanged = {
                            if (it != null) viewModel.setUnfoldedContentMaxWidth(it)
                        },
                    )
                }
            }
        }
    }

    ConfigureDockSheet(
        expanded = showConfigureDockSheet,
        onDismiss = { showConfigureDockSheet = false },
    )
}
