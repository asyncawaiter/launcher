package de.mm20.launcher2.preferences

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Represents different widget screen targets.
 * Each target corresponds to a separate widget area with its own scope.
 */
@Serializable
enum class WidgetScreenTarget {
    Widgets1,
    Widgets2,
    Widgets3,
    Widgets4;

    /**
     * Returns the UUID used as parent identifier for widget repository operations.
     * These are deterministic UUIDs generated using UUID v5 (name-based).
     */
    val id: UUID
        get() = when (this) {
            Widgets1 -> UUID.fromString("00000000-0000-0000-0000-000000000001")
            Widgets2 -> UUID.fromString("00000000-0000-0000-0000-000000000002")
            Widgets3 -> UUID.fromString("00000000-0000-0000-0000-000000000003")
            Widgets4 -> UUID.fromString("00000000-0000-0000-0000-000000000004")
        }

    /**
     * Separate deterministic UUID used for unfolded foldable inner screens when
     * separate unfolded widget layouts are enabled.
     */
    val unfoldedId: UUID
        get() = when (this) {
            Widgets1 -> UUID.fromString("00000000-0000-0000-0001-000000000001")
            Widgets2 -> UUID.fromString("00000000-0000-0000-0001-000000000002")
            Widgets3 -> UUID.fromString("00000000-0000-0000-0001-000000000003")
            Widgets4 -> UUID.fromString("00000000-0000-0000-0001-000000000004")
        }

    fun idForPosture(unfolded: Boolean, separateUnfoldedWidgets: Boolean): UUID {
        return if (unfolded && separateUnfoldedWidgets) unfoldedId else id
    }

    /**
     * Deterministic parent UUID for a specific posture and 0-based page index inside
     * the swipe-up widget drawer.
     *
     * Page 0 matches [idForPosture] exactly so all existing widgets remain untouched.
     */
    fun idForPostureAndPage(
        unfolded: Boolean,
        separateUnfoldedWidgets: Boolean,
        pageIndex: Int,
    ): UUID {
        val safePage = pageIndex.coerceAtLeast(0)
        if (safePage == 0) {
            return idForPosture(unfolded, separateUnfoldedWidgets)
        }
        val targetNumber = when (this) {
            Widgets1 -> 1L
            Widgets2 -> 2L
            Widgets3 -> 3L
            Widgets4 -> 4L
        }
        val postureBits = if (unfolded && separateUnfoldedWidgets) (1L shl 48) else 0L
        val pageBits = safePage.toLong() shl 8
        return UUID(0L, postureBits or pageBits or targetNumber)
    }

    companion object {
        /**
         * The default widget screen target
         */
        val Default = Widgets1

        const val MIN_PAGES = 1
        const val MAX_PAGES = 8
    }
}
