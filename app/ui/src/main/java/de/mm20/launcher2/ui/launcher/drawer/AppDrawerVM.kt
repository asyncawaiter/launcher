package de.mm20.launcher2.ui.launcher.drawer

import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.data.customattrs.CustomAttributesRepository
import de.mm20.launcher2.data.customattrs.utils.withCustomLabels
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.ui.common.FavoritesVM
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.inject

/** What the drawer is showing. Exactly one of these is picked at a time. */
sealed interface DrawerFilter {
    /** Every app of the personal profile, A to Z. The only filter with the letter rail. */
    data object All : DrawerFilter

    /** The pinned and most used items. */
    data object Favorites : DrawerFilter

    /** Everything carrying one tag. */
    data class Tagged(val tag: String) : DrawerFilter

    /** Every app of the work profile or the private space. */
    data class OfProfile(val type: Profile.Type) : DrawerFilter
}

/**
 * The grid for one filter. It names the [filter] it was made for, so the drawer never draws one
 * filter's apps under another filter's pill while the next list is on its way.
 */
data class DrawerContent(
    val filter: DrawerFilter,
    val index: AlphaIndex<SavableSearchable>,
    /** False until the first list for [filter] has arrived. */
    val loaded: Boolean,
)

/**
 * The apps and filters of the app drawer. It reads the apps itself rather than from Search, so
 * the drawer is whole whatever is typed or picked there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppDrawerVM : FavoritesVM() {
    private val searchService: SearchService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val profileManager: ProfileManager by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val customAttributes: CustomAttributesRepository by inject()

    // The drawer's tag row is always one line.
    override val tagsExpanded: Flow<Boolean> = flowOf(false)
    override val compactTags: Flow<Boolean> = settings.compactTags
    override fun setTagsExpanded(expanded: Boolean) = Unit

    val showFavoritesTab: Flow<Boolean> = settings.showFavoritesTab

    val profileStates: Flow<Map<Profile.Type, Profile.State>> = profileManager.profileStates
    val hasProfilesPermission: Flow<Boolean> = permissionsManager.hasPermission(PermissionGroup.ManageProfiles)

    /** The profiles besides the personal one (which includes clones) that have a pill: there, and not hidden away. */
    val extraProfiles: Flow<List<Profile>> = combine(profileManager.profiles, profileStates) { profiles, states ->
        profiles.filter {
            it.type != Profile.Type.Personal && it.type != Profile.Type.Clone && states[it.type]?.hidden == false
        }
    }.distinctUntilChanged()

    private val picked = MutableStateFlow<DrawerFilter>(DrawerFilter.All)

    /** The picked filter, or All once the tag or profile it names is gone. */
    val filter: StateFlow<DrawerFilter> = combine(
        picked,
        pinnedTags,
        showFavoritesTab,
        extraProfiles,
    ) { picked, tags, showFavorites, profiles ->
        when (picked) {
            DrawerFilter.All -> picked
            DrawerFilter.Favorites -> picked.takeIf { showFavorites }
            is DrawerFilter.Tagged -> picked.takeIf { tags.any { it.tag == picked.tag } }
            is DrawerFilter.OfProfile -> picked.takeIf { profiles.any { it.type == picked.type } }
        } ?: DrawerFilter.All
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DrawerFilter.All)

    // The list of apps does not notice a profile being unlocked, so it is read again when the
    // state of one changes.
    private val apps = profileStates
        .map { states -> states.mapValues { it.value.locked } }
        .distinctUntilChanged()
        .flatMapLatest { searchService.getAllApps() }
        .combine(
            searchableRepository.getKeys(
                maxVisibility = VisibilityLevel.SearchOnly,
                includeTypes = listOf("app"),
            )
        ) { apps, hidden ->
            val hiddenKeys = hidden.toSet()
            mapOf(
                Profile.Type.Personal to apps.standardProfileApps.filterNot { it.key in hiddenKeys },
                Profile.Type.Work to apps.workProfileApps.filterNot { it.key in hiddenKeys },
                Profile.Type.Private to apps.privateSpaceApps.filterNot { it.key in hiddenKeys },
            )
        }

    val content: StateFlow<DrawerContent> = filter.flatMapLatest { filter ->
        val items: Flow<List<SavableSearchable>> = when (filter) {
            DrawerFilter.All -> apps.map { it[Profile.Type.Personal].orEmpty() }
            is DrawerFilter.OfProfile -> apps.map { it[filter.type].orEmpty() }
            // FavoritesVM's own selectedTag is never set here, so this is always the favourites.
            DrawerFilter.Favorites -> favorites
            // Read per tag rather than through FavoritesVM, whose shared list would replay the
            // previous tag's items for a moment after switching.
            is DrawerFilter.Tagged -> customAttributes.getItemsForTag(filter.tag)
                .withCustomLabels(customAttributes)
                .map { tagged -> tagged.sortedBy { it } }
        }
        items.map { found ->
            // The grid keys its cells by item, and a key may not be used twice.
            val list = found.distinctBy { it.key }
            DrawerContent(
                filter = filter,
                // Favourites keep the order the user gave them: there is no index to build.
                index = if (filter == DrawerFilter.Favorites) {
                    AlphaIndex(list, emptyList())
                } else {
                    buildAlphaIndex(list) { it.labelOverride ?: it.label }
                },
                loaded = true,
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DrawerContent(DrawerFilter.All, AlphaIndex.empty(), loaded = false),
    )

    fun select(filter: DrawerFilter) {
        picked.value = filter
    }

    fun setProfileLock(profile: Profile, locked: Boolean) {
        if (!isAtLeastApiLevel(28)) return
        if (locked) profileManager.lockProfile(profile) else profileManager.unlockProfile(profile)
    }
}
