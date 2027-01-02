package de.mm20.launcher2.ui.launcher.widgets.clock.parts

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.badges.Badge
import de.mm20.launcher2.icons.ColorLayer
import de.mm20.launcher2.icons.LauncherIcon
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.VectorLayer
import de.mm20.launcher2.search.NullSerializer
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.LocalIconShape
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.launcher.search.command.SystemToggle
import de.mm20.launcher2.ui.launcher.search.command.SystemToggleEngine
import de.mm20.launcher2.ui.launcher.search.command.ToggleStatus

/** A system switch that sits in the dock between the apps. */
internal data class DockToggle(
    val toggle: SystemToggle,
    override val key: String,
    override val label: String,
    @DrawableRes val iconRes: Int,
) : SavableSearchable {
    override fun overrideLabel(label: String) = copy(label = label)
    override val preferDetailsOverLaunch = false
    override val domain = "toggle"

    /** Flips the switch. Always false: it opens nothing, so there is no launch to count. */
    override fun launch(context: Context, options: Bundle?): Boolean {
        if (SystemToggleEngine.flip(context, toggle) == null) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        return false
    }

    override fun getPlaceholderIcon(context: Context) = StaticLauncherIcon(VectorLayer(iconRes), ColorLayer())
    override fun getSerializer() = NullSerializer()

    companion object {
        /** The keys are stored in the dock order, and in Migration10 to 12. */
        fun all(context: Context) = listOf(
            DockToggle(
                SystemToggle.WirelessDebugging, "toggle://wireless_debugging",
                context.getString(R.string.dock_toggle_wireless_debugging), R.drawable.wifi_24px,
            ),
            DockToggle(
                SystemToggle.BankingMode, "toggle://banking_mode",
                context.getString(R.string.dock_toggle_banking_mode), R.drawable.account_balance_24px,
            ),
        )
    }
}

/** The icon of anything that can be in the dock. */
@Composable
internal fun DockItemIcon(
    item: SavableSearchable,
    size: Dp,
    icon: LauncherIcon?,
    modifier: Modifier = Modifier,
    badge: () -> Badge? = { null },
) {
    if (item is DockToggle) {
        DockToggleIcon(item, size, modifier)
    } else {
        ShapedLauncherIcon(modifier = modifier, size = size, icon = { icon }, badge = badge)
    }
}

/** On: filled. Off: hollow and struck through, so it never depends on telling colors apart. */
@Composable
private fun DockToggleIcon(item: DockToggle, size: Dp, modifier: Modifier) {
    val on = isOn(item.toggle)
    val shape = LocalIconShape.current
    val fill = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val state = stringResource(if (on) R.string.search_inspect_on else R.string.search_inspect_off)
    Column(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(fill)
            .then(if (on) Modifier else Modifier.border(1.5.dp, ink.copy(alpha = 0.7f), shape))
            .clearAndSetSemantics { stateDescription = state },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(item.iconRes),
            contentDescription = null,
            tint = ink,
            modifier = Modifier
                .size(size * 0.46f)
                .drawWithContent {
                    drawContent()
                    if (!on) {
                        val start = Offset(this.size.width * 0.1f, this.size.height * 0.1f)
                        val end = Offset(this.size.width * 0.9f, this.size.height * 0.9f)
                        drawLine(fill, start, end, strokeWidth = 5.dp.toPx())
                        drawLine(ink, start, end, strokeWidth = 2.dp.toPx())
                    }
                },
        )
        // The icons mean something else on their own, such as plain Wi-Fi
        val caption = if (item.toggle == SystemToggle.BankingMode) stringResource(R.string.dock_toggle_banking_mode_short) else "ADB"
        val fontSize = with(LocalDensity.current) { (size * 0.2f).toSp() }
        Text(text = caption, color = ink, fontSize = fontSize, lineHeight = fontSize, fontWeight = FontWeight.Bold)
    }
}

/** Follows the setting, which also changes from Settings or when the phone leaves the Wi-Fi. */
@Composable
private fun isOn(toggle: SystemToggle): Boolean {
    val context = LocalContext.current
    fun read() = (SystemToggleEngine.status(context, toggle) as? ToggleStatus.Ready)?.on == true
    var on by remember(toggle) { mutableStateOf(read()) }
    // Banking mode can change without any system setting changing
    val revision by SystemToggleEngine.revision.collectAsState()
    DisposableEffect(toggle, revision) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                on = read()
            }
        }
        context.contentResolver.registerContentObserver(Settings.Global.CONTENT_URI, true, observer)
        on = read()
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return on
}
