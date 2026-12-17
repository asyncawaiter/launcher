package de.mm20.launcher2.ui.launcher.search.lens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.mm20.launcher2.ui.R

/** How a lens is named and drawn. Kept apart from [SearchLens] so the lens model stays pure. */
@get:StringRes
val SearchLens.labelRes: Int
    get() = when (this) {
        SearchLens.All -> R.string.search_lens_all
        SearchLens.Apps -> R.string.search_lens_apps
        SearchLens.People -> R.string.search_lens_people
        SearchLens.Events -> R.string.search_lens_events
        SearchLens.Files -> R.string.search_lens_files
        SearchLens.Jots -> R.string.search_lens_jots
        SearchLens.Alerts -> R.string.search_lens_alerts
        SearchLens.System -> R.string.search_lens_system
        SearchLens.Web -> R.string.search_lens_web
    }

/** The placeholder shown in the search field while the lens is selected. */
@get:StringRes
val SearchLens.hintRes: Int
    get() = when (this) {
        SearchLens.All -> R.string.search_hint_all
        SearchLens.Apps -> R.string.search_hint_apps
        SearchLens.People -> R.string.search_hint_people
        SearchLens.Events -> R.string.search_hint_events
        SearchLens.Files -> R.string.search_hint_files
        SearchLens.Jots -> R.string.search_hint_jots
        SearchLens.Alerts -> R.string.search_hint_alerts
        SearchLens.System -> R.string.search_hint_system
        SearchLens.Web -> R.string.search_hint_web
    }

@get:DrawableRes
val SearchLens.iconRes: Int
    get() = when (this) {
        SearchLens.All -> R.drawable.search_24px
        SearchLens.Apps -> R.drawable.apps_20px
        SearchLens.People -> R.drawable.person_20px
        SearchLens.Events -> R.drawable.today_20px
        SearchLens.Files -> R.drawable.folder_24px
        SearchLens.Jots -> R.drawable.sticky_note_2_24px
        SearchLens.Alerts -> R.drawable.notifications_24px
        SearchLens.System -> R.drawable.settings_20px
        SearchLens.Web -> R.drawable.travel_explore_24px
    }
