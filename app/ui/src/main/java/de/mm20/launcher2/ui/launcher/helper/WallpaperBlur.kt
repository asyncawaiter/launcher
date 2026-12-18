package de.mm20.launcher2.ui.launcher.helper

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import de.mm20.launcher2.ktx.isAtLeastApiLevel

@Composable
fun WallpaperBlur(blurRadius: () -> Int) {
    if (!isAtLeastApiLevel(31)) return
    val context = LocalContext.current
    val activity = context as? Activity ?: return

    val radius = blurRadius().coerceAtLeast(0)
    var lastAppliedRadius by remember(activity) { mutableIntStateOf(-1) }
    LaunchedEffect(radius) {
        if (radius == lastAppliedRadius) return@LaunchedEffect
        val window = activity.window
        val attrs = window.attributes
        val wantsBlur = radius > 0
        val hasBlurFlag = (attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
        if (wantsBlur != hasBlurFlag) {
            attrs.flags = if (wantsBlur) {
                attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            } else {
                attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            }
            window.attributes = attrs
        }
        window.setBackgroundBlurRadius(radius)
        lastAppliedRadius = radius
    }
}