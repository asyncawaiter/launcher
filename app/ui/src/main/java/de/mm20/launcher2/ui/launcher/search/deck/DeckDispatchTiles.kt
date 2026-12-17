package de.mm20.launcher2.ui.launcher.search.deck

import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Every launch key, the Jot pill beside them and the line that replaces them are this one cut. */
internal val DeckKeyHeight = 38.dp
internal val DeckKeyShape = RoundedCornerShape(12.dp)

/** The logo in a key: smaller than the key by a clear margin, so the glass frames every one. */
private val CoverKeyIcon = 20.dp
private val UnfoldedKeyIcon = 19.dp
private val KeyIconShape = RoundedCornerShape(6.dp)

private val iconCache = ConcurrentHashMap<String, Drawable>()
private val iconMissing = ConcurrentHashMap.newKeySet<String>()

/**
 * Smoked glass cut to [shape]: lit a little from above, so it reads as a raised key rather than a
 * flat tint, with a hairline [rim] around it.
 */
internal fun Modifier.deckGlass(
    fill: Color,
    rim: Color,
    shape: Shape,
    rimWidth: Dp = 0.5.dp,
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                fill.copy(alpha = (fill.alpha * 1.3f).coerceAtMost(1f)),
                fill.copy(alpha = fill.alpha * 0.8f),
            )
        )
    )
    .border(rimWidth, rim, shape)

/** The installed app's own icon, loaded off the main thread once and then remembered. */
@Composable
private fun rememberAppIcon(packageName: String?): Drawable? {
    val context = LocalContext.current
    val cached = remember(packageName) { packageName?.let { iconCache[it] } }
    val loaded by produceState(initialValue = cached, key1 = packageName) {
        if (packageName == null || value != null || packageName in iconMissing) return@produceState
        val drawable = withContext(Dispatchers.IO) {
            context.packageManager.getApplicationIconOrNull(packageName)
        }
        if (drawable != null) {
            iconCache[packageName] = drawable
            value = drawable
        } else {
            iconMissing.add(packageName)
        }
    }
    return loaded
}

/**
 * One place to send the query: a key of smoked glass of its own, [DeckKeyHeight] tall. The key is
 * the same whatever stands on it, so a loud white app icon and a plain vector come out as one set
 * of keys rather than a row of loose logos.
 *
 * @param label the name to show beside the icon, or null for the icon alone, which is how the
 * narrow cover screen fits six targets beside the Jot button.
 * @param enabled false while the key is still on screen with nothing left to send: it stays in
 * place, dimmed, and does nothing.
 */
@Composable
internal fun DispatchTile(
    target: DispatchTarget,
    label: String?,
    enabled: Boolean,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Panes opens three assistants at once, so it is the one key in the signal colour.
    val panes = target == DispatchTarget.PanesAI
    Row(
        modifier = modifier
            .height(DeckKeyHeight)
            .deckGlass(
                fill = if (panes) colors.signalTile else colors.tile,
                rim = if (panes) colors.signalBorder else colors.tileBorder,
                shape = DeckKeyShape,
                rimWidth = if (panes) 0.75.dp else 0.5.dp,
            )
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = target.label, onClick = onClick)
            // A key with no name on it still has one to read out.
            .then(if (label == null) Modifier.semantics { contentDescription = target.label } else Modifier)
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = if (label == null) 0.dp else 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (panes) {
            PanesLegend(label = label, short = target.shortLabel, colors = colors)
        } else {
            TargetIcon(target = target, size = if (label == null) CoverKeyIcon else UnfoldedKeyIcon, colors = colors)
            if (label != null) {
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * What stands on the Panes key. It is not one app, so it has no icon of its own: on the cover,
 * where there is no room for names, it is its short name, and unfolded it is the assistants it
 * opens with its name beside them.
 */
@Composable
private fun PanesLegend(label: String?, short: String, colors: DeckColors) {
    if (label != null) {
        PanesIcons()
        Spacer(Modifier.width(7.dp))
    }
    Text(
        text = label ?: short,
        fontSize = if (label == null) 13.sp else 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.2.sp,
        color = colors.signal,
        maxLines = 1,
        softWrap = false,
    )
}

/** The assistants Panes opens side by side, as far as they are installed. */
@Composable
private fun PanesIcons() {
    val icons = listOf("com.google.android.apps.bard", "com.anthropic.claude", "com.openai.chatgpt")
        .mapNotNull { rememberAppIcon(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        icons.forEach { icon ->
            AsyncImage(
                model = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(17.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
        }
    }
}

/**
 * Draws every target inside the same rounded square with the same hairline around it, so a plain
 * vector such as Google's G and an installed app's adaptive icon stand on their keys as one set.
 */
@Composable
private fun TargetIcon(
    target: DispatchTarget,
    size: Dp,
    colors: DeckColors,
) {
    val rim = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val appIcon = rememberAppIcon(target.appPackage)

    if (appIcon != null) {
        AsyncImage(
            model = appIcon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(KeyIconShape)
                .border(0.5.dp, rim, KeyIconShape),
        )
        return
    }
    val plate = if (target == DispatchTarget.Google) Color.White else colors.accentTile
    Box(
        modifier = Modifier
            .size(size)
            .clip(KeyIconShape)
            .background(plate)
            .border(0.5.dp, rim, KeyIconShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(target.iconRes),
            contentDescription = null,
            modifier = Modifier.size(size * 0.68f),
            tint = if (target.tintUnspecified || target == DispatchTarget.Google) Color.Unspecified else colors.accent,
        )
    }
}
