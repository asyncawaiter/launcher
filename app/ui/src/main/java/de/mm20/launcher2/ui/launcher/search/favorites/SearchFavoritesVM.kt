package de.mm20.launcher2.ui.launcher.search.favorites

import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.preferences.ui.UiState
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.common.FavoritesVM
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import org.koin.core.component.inject

class SearchFavoritesVM : FavoritesVM() {
    private val uiState: UiState by inject()

    override val tagsExpanded: Flow<Boolean> = uiState.favoritesTagsExpanded

    override fun setTagsExpanded(expanded: Boolean) {
        uiState.setFavoritesTagsExpanded(expanded)
    }

    override val compactTags: Flow<Boolean> = settings.compactTags

    val showFavoritesTab: Flow<Boolean> = settings.showFavoritesTab

    val effectiveSelectedTag: Flow<String?> = combine(
        selectedTag,
        pinnedTags,
        showFavoritesTab,
    ) { selected, tags, showFav ->
        if (showFav) {
            selected
        } else {
            when {
                selected != null && tags.any { it.tag == selected } -> selected
                else -> tags.firstOrNull()?.tag
            }
        }
    }.distinctUntilChanged()

    init {
        viewModelScope.launch {
            effectiveSelectedTag.collect { tag ->
                if (selectedTag.value != tag) {
                    selectedTag.value = tag
                }
            }
        }
    }

    override val favorites: Flow<List<SavableSearchable>> = combine(
        showFavoritesTab,
        effectiveSelectedTag,
    ) { showFav, tag ->
        showFav to tag
    }.flatMapLatest { (showFav, tag) ->
        if (!showFav && tag == null) {
            flowOf(emptyList())
        } else {
            super.favorites
        }
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

}
