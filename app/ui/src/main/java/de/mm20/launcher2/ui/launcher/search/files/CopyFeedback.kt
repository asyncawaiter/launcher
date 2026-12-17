package de.mm20.launcher2.ui.launcher.search.files

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.delay

/** How long a copy button shows its tick after a copy. */
private const val CopiedMillis = 1200L

/** Whether something was copied a moment ago, for the control that copied it to say so in place. */
@Stable
internal class CopyFlash {
    var copied by mutableStateOf(false)
        internal set

    internal var shows by mutableIntStateOf(0)
        private set

    /** Shows the tick for [CopiedMillis], starting over if it is already showing. */
    fun show() {
        shows++
    }
}

@Composable
internal fun rememberCopyFlash(key: Any? = Unit): CopyFlash {
    val flash = remember(key) { CopyFlash() }
    LaunchedEffect(flash, flash.shows) {
        if (flash.shows == 0) return@LaunchedEffect
        flash.copied = true
        delay(CopiedMillis)
        flash.copied = false
    }
    return flash
}

/** The copy icon, which turns into a tick while [copied]. */
@Composable
internal fun CopyGlyph(
    copied: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    copiedTint: Color = tint,
) {
    AnimatedContent(
        targetState = copied,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(90)) + scaleIn(tween(140), initialScale = 0.6f)) togetherWith fadeOut(tween(60))
        },
        label = "copy glyph",
    ) { done ->
        Icon(
            painter = painterResource(if (done) R.drawable.check_20px else R.drawable.content_copy_24px),
            contentDescription = null,
            modifier = Modifier.size(size),
            tint = if (done) copiedTint else tint,
        )
    }
}
