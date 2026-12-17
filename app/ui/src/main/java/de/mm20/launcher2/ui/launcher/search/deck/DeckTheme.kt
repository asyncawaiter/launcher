package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import de.mm20.launcher2.ui.locals.LocalDarkTheme

/** The smoked-glass palette shared by every part of the deck. */
@Immutable
internal data class DeckColors(
    val isDark: Boolean,
    val background: Color,
    val divider: Color,
    val tile: Color,
    val tileBorder: Color,
    val field: Color,
    val content: Color,
    val contentMuted: Color,
    val accent: Color,
    val accentTile: Color,
    val accentBorder: Color,
    val onAccent: Color,
)

@Composable
internal fun deckColors(): DeckColors {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalDarkTheme.current
    return if (isDark) {
        DeckColors(
            isDark = true,
            background = lerp(Color(0xFF06070B), scheme.surfaceContainerLowest, 0.16f),
            divider = Color.White.copy(alpha = 0.11f),
            tile = Color.White.copy(alpha = 0.055f),
            tileBorder = Color.White.copy(alpha = 0.09f),
            field = Color.White.copy(alpha = 0.085f),
            content = scheme.onSurface,
            contentMuted = scheme.onSurfaceVariant,
            accent = scheme.primary,
            accentTile = scheme.primary.copy(alpha = 0.22f),
            accentBorder = scheme.primary.copy(alpha = 0.55f),
            onAccent = scheme.onPrimary,
        )
    } else {
        DeckColors(
            isDark = false,
            background = scheme.surfaceContainerLow,
            divider = scheme.outlineVariant.copy(alpha = 0.45f),
            tile = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
            tileBorder = scheme.outlineVariant.copy(alpha = 0.34f),
            field = scheme.surfaceContainerHighest,
            content = scheme.onSurface,
            contentMuted = scheme.onSurfaceVariant,
            accent = scheme.primary,
            accentTile = scheme.primary.copy(alpha = 0.16f),
            accentBorder = scheme.primary.copy(alpha = 0.55f),
            onAccent = scheme.onPrimary,
        )
    }
}
