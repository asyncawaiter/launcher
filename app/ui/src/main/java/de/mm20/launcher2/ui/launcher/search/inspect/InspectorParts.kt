package de.mm20.launcher2.ui.launcher.search.inspect

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.launcher.search.deck.DeckColors
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.deckColors

/** The deck's palette, handed down so every part of the pane is cut from the same glass. */
internal val LocalPaneColors = compositionLocalOf<DeckColors> { error("No pane colours provided") }

private val TileShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(14.dp)

/**
 * The right-hand pane of unfolded Search: one tall sheet of the deck's smoked glass that scrolls
 * on its own, so the list beside it never moves when the pane's content changes.
 *
 * @param scrollKey a new key starts the pane at its top again.
 */
@Composable
internal fun PaneSurface(
    scrollKey: Any?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = deckColors()
    // Rounded like the cards of the list, whatever shape the theme gives them.
    val shape = MaterialTheme.shapes.medium
    CompositionLocalProvider(
        LocalPaneColors provides colors,
        LocalContentColor provides colors.content,
    ) {
        key(scrollKey) {
            Column(
                modifier = modifier
                    .clip(shape)
                    // The same surface as the cards of the list beside it, so the two panes
                    // read as one sheet.
                    .background(if (colors.isDark) colors.card else colors.background.copy(alpha = 0.94f))
                    .border(BorderStroke(0.5.dp, colors.tileBorder), shape)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

/**
 * What the pane is about: a picture of it, what kind of thing it is, its name and one line more.
 *
 * @param trailing sits at the top corner, for the one control that belongs to the pane itself.
 */
@Composable
internal fun PaneHeader(
    overline: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleLines: Int = 2,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalPaneColors.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = overline,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.contentMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

/** A round badge for a header that has no picture of its own. */
@Composable
internal fun PaneBadge(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val colors = LocalPaneColors.current
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(colors.accentTile),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(26.dp),
            tint = colors.accent,
        )
    }
}

/** A titled group inside the pane. */
@Composable
internal fun PaneSection(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalPaneColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            // The same eyebrow that labels the cards of the list beside the pane.
            Text(
                text = title.uppercase(),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = DeckEyebrowStyle,
                color = colors.contentFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            action()
        }
        content()
    }
}

/** A slightly raised tile, for a group of rows or a block of text. */
@Composable
internal fun PaneTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalPaneColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(colors.tile)
            .border(BorderStroke(0.5.dp, colors.tileBorder), TileShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        content = content,
    )
}

/** Actions laid out side by side, wrapping onto as many lines as they need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaneActions(
    modifier: Modifier = Modifier,
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * One thing the pane can do, as a 48dp pill with its name written out.
 *
 * @param primary the action a tap on the row itself would run.
 */
@Composable
internal fun PaneAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = LocalPaneColors.current
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(PillShape)
            .background(if (primary) colors.accentTile else colors.tile)
            .border(
                BorderStroke(if (primary) 1.dp else 0.5.dp, if (primary) colors.accentBorder else colors.tileBorder),
                PillShape,
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = (if (primary) colors.accent else colors.contentMuted).copy(alpha = alpha),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.content.copy(alpha = alpha),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** A fact about the thing in the pane: an icon, the fact, and optionally what it is a fact of. */
@Composable
internal fun PaneFact(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    maxLines: Int = 3,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalPaneColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.contentMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

/** Text that is the user's or a sender's own words, shown whole. */
@Composable
internal fun PaneBody(text: String, modifier: Modifier = Modifier) {
    PaneTile(modifier = modifier) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** One quiet line for a part of the pane that has nothing to show. */
@Composable
internal fun PaneHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(horizontal = 2.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalPaneColors.current.contentMuted,
    )
}
