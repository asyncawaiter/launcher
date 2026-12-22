package de.mm20.launcher2.ui.launcher.search.deck

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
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
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal val CoverTrayHeight = 42.dp
internal val DeckKeyShape = RoundedCornerShape(12.dp)

private val DefaultLogoSize = 24.dp
private val FallbackIconShape = RoundedCornerShape(7.dp)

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
 * Bare colored brand logo for Tier 3 of the B+ Composer slab: zero outer box, zero tile border,
 * zero inner icon plate. Full-height touch target directly inside the composer tray.
 */
@Composable
internal fun ComposerLaunchLogo(
    target: DispatchTarget,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = DefaultLogoSize,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = target.label, onClick = onClick)
            .semantics { contentDescription = target.label }
            .alpha(if (enabled) 1f else 0.42f),
        contentAlignment = Alignment.Center,
    ) {
        if (target == DispatchTarget.PanesAI) {
            Text(
                text = target.shortLabel,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                color = colors.signal,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            BareTargetMark(target = target, size = iconSize, colors = colors)
        }
    }
}

@Composable
private fun BareTargetMark(
    target: DispatchTarget,
    size: Dp,
    colors: DeckColors,
) {
    val brandVector = target.brandVectorRes
    if (brandVector != null) {
        Icon(
            painter = painterResource(brandVector),
            contentDescription = null,
            modifier = Modifier.size(size),
            tint = Color.Unspecified,
        )
        return
    }

    val appIcon = rememberAppIcon(target.appPackage)
    if (appIcon != null) {
        AsyncImage(
            model = appIcon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(FallbackIconShape),
        )
        return
    }

    Icon(
        painter = painterResource(target.iconRes),
        contentDescription = null,
        modifier = Modifier.size(size * 0.86f),
        tint = if (target.tintUnspecified) Color.Unspecified else colors.content,
    )
}

@get:DrawableRes
private val DispatchTarget.brandVectorRes: Int?
    get() = when (this) {
        DispatchTarget.Gemini -> R.drawable.ic_brand_gemini_24dp
        DispatchTarget.Claude -> R.drawable.ic_brand_claude_24dp
        DispatchTarget.Maps -> R.drawable.ic_brand_maps_24dp
        DispatchTarget.YouTube -> R.drawable.ic_brand_youtube_24dp
        DispatchTarget.PlayStore -> R.drawable.ic_brand_play_24dp
        DispatchTarget.Google -> R.drawable.ic_google_g_20dp
        else -> null
    }
