package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.TextLayer
import de.mm20.launcher2.icons.VectorLayer
import de.mm20.launcher2.search.Tag
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import org.koin.compose.koinInject

/**
 * How a [DeckPill] is cut: the roomy one heads the app drawer, the slim one is the heading of the
 * quick access card in Search, where every dp of height is one fewer for results.
 */
internal data class DeckPillSize(
    val height: Dp,
    val horizontalPadding: Dp,
    val glyph: Dp,
    val glyphGap: Dp,
    val corner: Dp,
    val text: TextStyle,
) {
    companion object {
        val Regular = DeckPillSize(
            height = 34.dp,
            horizontalPadding = 12.dp,
            glyph = 16.dp,
            glyphGap = 6.dp,
            corner = 12.dp,
            text = TextStyle(
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.1.sp,
            ),
        )
        val Slim = DeckPillSize(
            height = 28.dp,
            horizontalPadding = 10.dp,
            glyph = 13.dp,
            glyphGap = 5.dp,
            corner = 10.dp,
            text = TextStyle(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.1.sp,
            ),
        )
    }
}

/**
 * One choice in a row of filters, in the deck's own language: a quiet tile when it is not picked,
 * and white glass with a crisp rim and white content when it is. Never a solid slab of colour.
 *
 * @param label the text, or null for a pill that is only its [glyph].
 * @param description read out instead of [label]. Needed when there is no label.
 * @param glyph drawn before the label, in the colour it is handed.
 */
@Composable
internal fun DeckPill(
    label: String?,
    selected: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DeckPillSize = DeckPillSize.Regular,
    description: String? = null,
    onLongClick: (() -> Unit)? = null,
    glyph: (@Composable (tint: Color) -> Unit)? = null,
) {
    val shape = RoundedCornerShape(size.corner)
    val background by animateColorAsState(if (selected) colors.accentTile else colors.tile, tween(90))
    val border by animateColorAsState(if (selected) colors.accentBorder else Color.Transparent, tween(90))
    val glyphTint = if (selected) colors.accent else colors.contentMuted
    val textColor = if (selected) colors.content else colors.contentMuted
    val weight = if (selected) FontWeight.SemiBold else size.text.fontWeight

    Row(
        modifier = modifier
            .height(size.height)
            .clip(shape)
            .background(background)
            .border(BorderStroke(0.75.dp, border), shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
                if (description != null) contentDescription = description
            }
            .padding(horizontal = size.horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            glyph(glyphTint)
            if (label != null) Spacer(Modifier.width(size.glyphGap))
        }
        if (label != null) {
            Text(
                text = label,
                // A tag is named by the user. A long one is cut, not left to push the others away.
                modifier = Modifier.widthIn(max = 148.dp),
                style = size.text,
                fontWeight = weight,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * What stands for [tag] in a pill: the emoji or picture the user gave it, or a plain # when they
 * gave it none.
 */
@Composable
internal fun TagGlyph(tag: Tag, size: Dp, tint: Color) {
    val iconService: IconService = koinInject()
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx() }
    val icon by remember(tag, sizePx) { iconService.getIcon(tag, sizePx) }.collectAsState(null)
    val layer = (icon as? StaticLauncherIcon)?.foregroundLayer
    when {
        layer is TextLayer -> Text(
            text = layer.text,
            fontSize = with(density) { (size * 0.86f).toSp() },
            lineHeight = with(density) { size.toSp() },
            maxLines = 1,
            softWrap = false,
        )

        layer != null && layer !is VectorLayer -> ShapedLauncherIcon(size = size, icon = { icon }, shape = CircleShape)

        else -> Icon(
            painter = painterResource(R.drawable.tag_20px),
            contentDescription = null,
            modifier = Modifier.size(size),
            tint = tint,
        )
    }
}

/** The star that stands for the favourites in a row of tag pills. */
@Composable
internal fun FavoritesGlyph(size: Dp, tint: Color) {
    Icon(
        painter = painterResource(R.drawable.star_20px_filled),
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = tint,
    )
}
