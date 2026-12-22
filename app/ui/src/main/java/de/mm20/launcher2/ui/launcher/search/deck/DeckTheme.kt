package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.transparency.LocalTransparencyScheme

/**
 * The palette of Search and the app drawer.
 *
 * In the dark it is neutral obsidian and white, with no trace of the theme's own tint:
 *
 * [scrim] (the page) → [background] (behind the status bar) and [deck] (the command deck, which is
 * solid) → [card] (smoked glass with a [cardRim]) → [tile], [field] and [dock] (what sits on a
 * card or in the deck).
 *
 * What is picked or active is white glass: [accentTile] with an [accentBorder] and [accent]
 * content on it. The one action a card is there for is a solid [cta] pill. Colour is kept for
 * meaning alone: [signal] where something is switched on or about to run, [live] for what is
 * happening now and for "done".
 *
 * In the light the theme's own colours fill the same roles.
 */
@Immutable
internal data class DeckColors(
    val isDark: Boolean,
    /** Washed over the launcher's own page background, so the wallpaper stops tinting Search. */
    val scrim: Color,
    val background: Color,
    /**
     * The sheet of the command deck. It has no transparency at all: results scroll away under it,
     * and nothing of them shows through the lenses, the launch keys or the field.
     */
    val deck: Color,
    /** The hairline that finishes the deck's top edge. */
    val headerEdge: Color,
    /** Every card of results, and the pane beside them on the unfolded screen. */
    val card: Color,
    val cardRim: Color,
    /** Between two rows of the same card. */
    val hairline: Color,
    val divider: Color,
    val tile: Color,
    val tileBorder: Color,
    val field: Color,
    val fieldBorder: Color,
    val fieldBorderFocused: Color,
    /** The unified B+ Composer slab: lifted input half, darker brand-logo tray, and top edge highlight. */
    val composerField: Color,
    val composerTray: Color,
    val composerTopRim: Color,
    /** The recessed tray the launch targets stand in. */
    val dock: Color,
    val dockRim: Color,
    val content: Color,
    val contentMuted: Color,
    /** Captions and counts: there to be found, not to be read first. */
    val contentFaint: Color,
    val accent: Color,
    val accentTile: Color,
    val accentBorder: Color,
    val onAccent: Color,
    val cta: Color,
    val onCta: Color,
    val signal: Color,
    val signalTile: Color,
    val signalBorder: Color,
    val live: Color,
    val onLive: Color,
)

private val Ink = Color(0xFFF5F7FA)
private val Obsidian = Color(0xFF0B0D12)
private val Sky = Color(0xFF7DD3FC)
private val Emerald = Color(0xFF34D399)

/** The card colour without its transparency: what muted text and raised tiles are mixed over. */
private val CardBase = Color(0xFF12151C)

private fun onCard(alpha: Float) = Color.White.copy(alpha = alpha).compositeOver(CardBase)

private val ObsidianDeck = DeckColors(
    isDark = true,
    scrim = Color(0xCC07090E),
    background = Color(0xF20A0C12),
    deck = Color(0xFF0A0C12),
    headerEdge = Color.White.copy(alpha = 0.06f),
    card = Color(0xD612151C),
    cardRim = Color.White.copy(alpha = 0.085f),
    hairline = Color.White.copy(alpha = 0.055f),
    divider = Color.White.copy(alpha = 0.08f),
    tile = Color.White.copy(alpha = 0.06f),
    tileBorder = Color.White.copy(alpha = 0.09f),
    field = Color.White.copy(alpha = 0.075f),
    fieldBorder = Color.White.copy(alpha = 0.09f),
    fieldBorderFocused = Color.White.copy(alpha = 0.16f),
    composerField = Color(0xFF232833),
    composerTray = Color(0xFF151922),
    composerTopRim = Color.White.copy(alpha = 0.14f),
    dock = Color.White.copy(alpha = 0.045f),
    dockRim = Color.White.copy(alpha = 0.07f),
    content = Ink,
    // Opaque, so a call site that sets its own alpha on them dims them rather than brightens them.
    contentMuted = onCard(0.62f),
    contentFaint = onCard(0.44f),
    accent = Ink,
    accentTile = Color.White.copy(alpha = 0.13f),
    accentBorder = Color.White.copy(alpha = 0.20f),
    onAccent = Obsidian,
    cta = Ink,
    onCta = Obsidian,
    signal = Sky,
    signalTile = Sky.copy(alpha = 0.14f),
    signalBorder = Sky.copy(alpha = 0.36f),
    live = Emerald,
    onLive = Color(0xFF04261A),
)

private fun lightDeck(scheme: ColorScheme) = DeckColors(
    isDark = false,
    scrim = Color.Transparent,
    background = scheme.surfaceContainerLow,
    // Mixed over the page colour, so it stays solid even if a theme gives the role some alpha.
    deck = scheme.surfaceContainerLow.compositeOver(scheme.surface).copy(alpha = 1f),
    headerEdge = scheme.outlineVariant.copy(alpha = 0.45f),
    card = scheme.surface,
    cardRim = scheme.outlineVariant.copy(alpha = 0.50f),
    hairline = scheme.outlineVariant.copy(alpha = 0.40f),
    divider = scheme.outlineVariant.copy(alpha = 0.45f),
    tile = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
    tileBorder = scheme.outlineVariant.copy(alpha = 0.34f),
    field = scheme.surfaceContainerHighest,
    fieldBorder = scheme.outlineVariant.copy(alpha = 0.50f),
    fieldBorderFocused = scheme.primary.copy(alpha = 0.55f),
    composerField = scheme.surfaceContainerHighest,
    composerTray = scheme.surfaceContainerHigh,
    composerTopRim = scheme.outlineVariant.copy(alpha = 0.40f),
    dock = scheme.surfaceContainerHigh.copy(alpha = 0.60f),
    dockRim = scheme.outlineVariant.copy(alpha = 0.34f),
    content = scheme.onSurface,
    contentMuted = scheme.onSurfaceVariant,
    contentFaint = scheme.onSurfaceVariant.copy(alpha = 0.78f),
    accent = scheme.primary,
    accentTile = scheme.primary.copy(alpha = 0.16f),
    accentBorder = scheme.primary.copy(alpha = 0.55f),
    onAccent = scheme.onPrimary,
    cta = scheme.primary,
    onCta = scheme.onPrimary,
    signal = scheme.primary,
    signalTile = scheme.primary.copy(alpha = 0.14f),
    signalBorder = scheme.primary.copy(alpha = 0.45f),
    live = Color(0xFF059669),
    onLive = Color.White,
)

@Composable
internal fun deckColors(): DeckColors {
    val isDark = LocalDarkTheme.current
    if (isDark) return ObsidianDeck
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) { lightDeck(scheme) }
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

/** Every card in Search has this corner and this rim, whatever shape the theme gives its own. */
internal val SearchCardCorner = 18.dp
internal val SearchCardShape = RoundedCornerShape(SearchCardCorner)
internal val SearchCardRim = 0.5.dp

/** An opened row is never more see-through than this: it has to read over the rows around it. */
private const val MinRaisedOpacity = 0.96f

/**
 * The one surface every card of Search is cut from: its fill, the hairline around it, and the
 * hairline between two rows of it.
 */
@Immutable
internal class SearchGlass(val fill: Color, val rim: Color, val hairline: Color)

/** Set inside [SearchSurfaces]. Null everywhere else, where cards keep the theme's own look. */
internal val LocalSearchGlass = staticCompositionLocalOf<SearchGlass?> { null }

@Composable
private fun rememberSearchGlass(colors: DeckColors): SearchGlass {
    val surface = MaterialTheme.colorScheme.surface
    val opacity = LocalTransparencyScheme.current.surface
    return remember(colors, surface, opacity) {
        SearchGlass(
            fill = if (colors.isDark) colors.card else surface.copy(alpha = opacity.coerceIn(0f, 1f)),
            rim = colors.cardRim,
            hairline = colors.hairline,
        )
    }
}

@Composable
internal fun currentSearchGlass(): SearchGlass = LocalSearchGlass.current ?: rememberSearchGlass(deckColors())

/** Makes this the card surface of Search: its fill, clipped to [shape], with the rim around it. */
@Composable
internal fun Modifier.searchGlass(shape: Shape = SearchCardShape): Modifier {
    val glass = currentSearchGlass()
    return clip(shape)
        .background(glass.fill)
        .border(SearchCardRim, glass.rim, shape)
}

/**
 * The canonical card of Search. Everything in Search that is a card of its own is one of these,
 * so no two cards on a screen differ in tone, corner or rim. It has no elevation of any kind.
 */
@Composable
internal fun SearchGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = SearchCardShape,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.searchGlass(shape), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalContentColor provides deckColors().content, content = content)
    }
}

/**
 * Draws the rim of one slice of a card that is laid out as several list items, so the slices read
 * as a single card: the rim runs down both sides of every slice and closes only along an edge that
 * is an outer edge of the card. Where two slices meet there is the card's hairline instead.
 *
 * The slice has to be filled already. [shape] is the slice's own, with the card's corner wherever
 * [topIsEdge] or [bottomIsEdge] is set.
 *
 * @param hairline false for slices that need no line between them, such as rows of a grid.
 */
internal fun Modifier.glassSlice(
    glass: SearchGlass,
    shape: Shape,
    topIsEdge: Boolean,
    bottomIsEdge: Boolean,
    hairline: Boolean = true,
): Modifier = drawWithCache {
    val stroke = SearchCardRim.toPx()
    val half = stroke / 2f
    // Past the slice far enough that a corner drawn out there never shows inside it.
    val overshoot = SearchCardCorner.toPx() + stroke
    val corners = (shape.createOutline(size, layoutDirection, this) as? Outline.Rounded)?.roundRect
    val rim = Path().apply {
        addRoundRect(
            RoundRect(
                left = half,
                top = if (topIsEdge) half else -overshoot,
                right = size.width - half,
                bottom = if (bottomIsEdge) size.height - half else size.height + overshoot,
                topLeftCornerRadius = corners?.topLeftCornerRadius ?: CornerRadius.Zero,
                topRightCornerRadius = corners?.topRightCornerRadius ?: CornerRadius.Zero,
                bottomRightCornerRadius = corners?.bottomRightCornerRadius ?: CornerRadius.Zero,
                bottomLeftCornerRadius = corners?.bottomLeftCornerRadius ?: CornerRadius.Zero,
            )
        )
    }
    val inset = SliceHairlineInset.toPx()
    onDrawWithContent {
        drawContent()
        clipRect { drawPath(rim, glass.rim, style = Stroke(stroke)) }
        if (hairline && !topIsEdge) {
            drawLine(
                color = glass.hairline,
                start = Offset(inset, half),
                end = Offset(size.width - inset, half),
                strokeWidth = stroke,
            )
        }
    }
}

private val SliceHairlineInset = 12.dp

/**
 * Gives everything inside it the surfaces of Search: every card is the same glass with the same
 * [SearchCardCorner], in the light and in the dark.
 *
 * In the dark the Material colours are replaced as well, so that a stock button, switch, chip or
 * row icon comes out in obsidian and white instead of the theme's pastel: nothing a result row
 * draws can bring the wallpaper's tint back.
 */
@Composable
internal fun SearchSurfaces(content: @Composable () -> Unit) {
    val colors = deckColors()
    val scheme = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    val transparency = LocalTransparencyScheme.current
    val searchScheme = remember(colors, scheme) { if (colors.isDark) scheme.onObsidian(colors) else scheme }
    val searchShapes = remember(shapes) { shapes.copy(medium = SearchCardShape) }
    val glass = rememberSearchGlass(colors)
    MaterialTheme(colorScheme = searchScheme, shapes = searchShapes) {
        CompositionLocalProvider(
            LocalDenseGrid provides true,
            LocalSearchGlass provides glass,
            LocalTransparencyScheme provides if (colors.isDark) {
                // The surface colour at this opacity is exactly the card's glass, so a card that
                // still fills itself the stock way comes out the same as one that asks for it.
                transparency.copy(
                    surface = colors.card.alpha,
                    elevatedSurface = transparency.elevatedSurface.coerceAtLeast(MinRaisedOpacity),
                )
            } else {
                transparency
            },
            content = content,
        )
    }
}

private fun ColorScheme.onObsidian(colors: DeckColors): ColorScheme {
    val base = colors.card.copy(alpha = 1f)
    fun raised(by: Float) = Color.White.copy(alpha = by).compositeOver(base)
    return copy(
        primary = colors.cta,
        onPrimary = colors.onCta,
        primaryContainer = raised(0.12f),
        onPrimaryContainer = colors.content,
        inversePrimary = colors.onCta,
        secondary = colors.content,
        onSecondary = colors.onCta,
        secondaryContainer = raised(0.09f),
        onSecondaryContainer = colors.content,
        tertiary = colors.signal,
        onTertiary = colors.onCta,
        tertiaryContainer = colors.signal.copy(alpha = 0.16f).compositeOver(base),
        onTertiaryContainer = colors.signal,
        background = base,
        onBackground = colors.content,
        surface = base,
        onSurface = colors.content,
        surfaceVariant = raised(0.08f),
        onSurfaceVariant = colors.contentMuted,
        // A raised Surface mixes this over itself. The card's own colour leaves it unchanged;
        // transparent would not, because it is black underneath and would darken the card.
        surfaceTint = base,
        surfaceDim = base,
        surfaceBright = raised(0.10f),
        surfaceContainerLowest = Color.Black.copy(alpha = 0.22f).compositeOver(base),
        surfaceContainerLow = raised(0.02f),
        surfaceContainer = raised(0.04f),
        surfaceContainerHigh = raised(0.07f),
        surfaceContainerHighest = raised(0.10f),
        outline = raised(0.30f),
        outlineVariant = raised(0.10f),
    )
}
