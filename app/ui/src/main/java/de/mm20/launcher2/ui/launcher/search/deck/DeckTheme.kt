package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.transparency.LocalTransparencyScheme

/**
 * The palette of Search. In the dark it is one obsidian ramp, each step a little lighter than the
 * one it sits on:
 *
 * [scrim] (the page) → [background] (the header and the strip above the keyboard) → [card] →
 * [tile] and [field] (what sits on a card or in the header) → [divider] and [tileBorder].
 *
 * The accent is the theme's primary colour and is only ever a tint ([accentTile]) with a hairline
 * ([accentBorder]) and accent-coloured content on it. Nothing in Search is a solid slab of it.
 */
@Immutable
internal data class DeckColors(
    val isDark: Boolean,
    /** Washed over the launcher's own page background, so the wallpaper stops tinting Search. */
    val scrim: Color,
    val background: Color,
    /** Every card of results, and the pane beside them on the unfolded screen. */
    val card: Color,
    val divider: Color,
    val tile: Color,
    val tileBorder: Color,
    val field: Color,
    val content: Color,
    val contentMuted: Color,
    /** Captions and counts: there to be found, not to be read first. */
    val contentFaint: Color,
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
            scrim = Color(0xFF07090D).copy(alpha = 0.66f),
            // Deep obsidian glass, a touch see-through, with only a hint of the theme's own tint.
            background = lerp(Color(0xF20A0C12), scheme.surfaceContainerLowest, 0.10f),
            card = lerp(Color(0xFF13161D), scheme.surfaceContainer, 0.12f),
            divider = Color.White.copy(alpha = 0.08f),
            tile = Color.White.copy(alpha = 0.06f),
            tileBorder = Color.White.copy(alpha = 0.08f),
            field = Color.White.copy(alpha = 0.08f),
            content = scheme.onSurface,
            contentMuted = scheme.onSurfaceVariant,
            contentFaint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
            accent = scheme.primary,
            accentTile = scheme.primary.copy(alpha = 0.20f),
            accentBorder = scheme.primary.copy(alpha = 0.45f),
            onAccent = scheme.onPrimary,
        )
    } else {
        DeckColors(
            isDark = false,
            scrim = Color.Transparent,
            background = scheme.surfaceContainerLow,
            card = scheme.surface,
            divider = scheme.outlineVariant.copy(alpha = 0.45f),
            tile = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
            tileBorder = scheme.outlineVariant.copy(alpha = 0.34f),
            field = scheme.surfaceContainerHighest,
            content = scheme.onSurface,
            contentMuted = scheme.onSurfaceVariant,
            contentFaint = scheme.onSurfaceVariant.copy(alpha = 0.78f),
            accent = scheme.primary,
            accentTile = scheme.primary.copy(alpha = 0.16f),
            accentBorder = scheme.primary.copy(alpha = 0.55f),
            onAccent = scheme.onPrimary,
        )
    }
}

/** The quiet upper-case label above a card, or at the top of one. Write its text in upper case. */
internal val DeckEyebrowStyle = TextStyle(
    fontSize = 11.sp,
    lineHeight = 14.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
)

/**
 * Whether grids of icons are drawn at Search's density: the same icons, with less air around each
 * one. Off everywhere else, so the home screen keeps the spacing it has always had.
 */
val LocalDenseGrid = staticCompositionLocalOf { false }

/** Cards in Search are never more see-through than this, so they read as solid on the page. */
private const val MinCardOpacity = 0.96f

/**
 * Gives everything inside it the surfaces of Search. In the dark, the cards, the tiles on them and
 * the tonal buttons and chips all come from the deck's obsidian ramp instead of the theme's slate
 * greys, so the list reads as one sheet with the header above it. In the light the theme's own
 * colours already do that and are left alone.
 */
@Composable
internal fun SearchSurfaces(content: @Composable () -> Unit) {
    val colors = deckColors()
    val scheme = MaterialTheme.colorScheme
    val searchScheme = remember(colors, scheme) { if (colors.isDark) scheme.onObsidian(colors) else scheme }
    val transparency = LocalTransparencyScheme.current
    MaterialTheme(colorScheme = searchScheme) {
        CompositionLocalProvider(
            LocalDenseGrid provides true,
            LocalTransparencyScheme provides if (colors.isDark) {
                transparency.copy(surface = transparency.surface.coerceAtLeast(MinCardOpacity))
            } else {
                transparency
            },
            content = content,
        )
    }
}

private fun ColorScheme.onObsidian(colors: DeckColors): ColorScheme {
    fun raised(by: Float) = Color.White.copy(alpha = by).compositeOver(colors.card)
    return copy(
        surface = colors.card,
        surfaceContainerLowest = Color.Black.copy(alpha = 0.22f).compositeOver(colors.card),
        surfaceContainerLow = raised(0.02f),
        surfaceContainer = raised(0.04f),
        surfaceContainerHigh = raised(0.07f),
        surfaceContainerHighest = raised(0.10f),
        surfaceVariant = raised(0.08f),
        outlineVariant = raised(0.10f),
        // Tonal buttons, chips and row icons: a deep tint of the accent with accent content,
        // in place of the theme's washed-out slate.
        secondaryContainer = colors.accent.copy(alpha = 0.18f).compositeOver(colors.card),
        onSecondaryContainer = colors.accent,
    )
}
