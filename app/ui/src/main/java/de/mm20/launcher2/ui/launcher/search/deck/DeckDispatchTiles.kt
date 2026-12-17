package de.mm20.launcher2.ui.launcher.search.deck

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Every launch icon in the dock is framed the same: this square, with this corner. */
private val DockIconSize = 24.dp
private val DockIconShape = RoundedCornerShape(7.dp)

/** What a press on a target lights up, and the badge that sets Panes apart. */
private val TileShape = RoundedCornerShape(11.dp)
private val BadgeShape = RoundedCornerShape(9.dp)
private val BadgeHeight = 28.dp

private val iconCache = ConcurrentHashMap<String, Drawable>()
private val iconMissing = ConcurrentHashMap.newKeySet<String>()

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
 * One place to send the query, as it stands in the launch dock.
 *
 * @param label the name to show beside the icon, or null for the icon alone, which is how the
 * narrow cover screen fits six targets beside the Jot button.
 * @param enabled false while the dock is still on screen with nothing left to send: the target
 * stays in place, dimmed, and does nothing.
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
    Box(
        modifier = modifier
            .clip(TileShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = target.label, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = if (label == null) 2.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (target == DispatchTarget.PanesAI) {
            PanesBadge(label = label, short = target.shortLabel, colors = colors)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TargetIcon(target = target, colors = colors)
                if (label != null) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.content,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Panes opens three assistants at once, so it is the one target that is not an app icon: a badge
 * in the signal colour. On the cover, where there is no room for names, it is its short name.
 */
@Composable
private fun PanesBadge(label: String?, short: String, colors: DeckColors) {
    Row(
        modifier = Modifier
            .height(BadgeHeight)
            .clip(BadgeShape)
            .background(colors.signalTile)
            .border(BorderStroke(0.75.dp, colors.signalBorder), BadgeShape)
            .padding(horizontal = if (label == null) 7.dp else 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) {
            PanesIcons()
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = label ?: short,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
            color = colors.signal,
            maxLines = 1,
            softWrap = false,
        )
    }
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
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
        }
    }
}

/**
 * Draws every target inside the same rounded square with the same hairline around it, so a plain
 * vector such as Google's G and an installed app's adaptive icon stand in the dock as one set.
 */
@Composable
private fun TargetIcon(
    target: DispatchTarget,
    colors: DeckColors,
) {
    val rim = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val appIcon = rememberAppIcon(target.appPackage)

    if (appIcon != null) {
        AsyncImage(
            model = appIcon,
            contentDescription = null,
            modifier = Modifier
                .size(DockIconSize)
                .clip(DockIconShape)
                .border(0.5.dp, rim, DockIconShape),
        )
        return
    }
    val plate = if (target == DispatchTarget.Google) Color.White else colors.accentTile
    Box(
        modifier = Modifier
            .size(DockIconSize)
            .clip(DockIconShape)
            .background(plate)
            .border(0.5.dp, rim, DockIconShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(target.iconRes),
            contentDescription = null,
            modifier = Modifier.size(DockIconSize * 0.68f),
            tint = if (target.tintUnspecified || target == DispatchTarget.Google) Color.Unspecified else colors.accent,
        )
    }
}
