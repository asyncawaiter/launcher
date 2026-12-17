package de.mm20.launcher2.ui.launcher.search.results

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.theme.transparency.transparency

/**
 * The sources Search only reads if the user says so. Each is offered by one quiet line in its own
 * lens, and never again once that line is dismissed.
 */
enum class SearchOptIn(val permission: String) {
    SmsCodes(android.Manifest.permission.READ_SMS),
    CallLog(android.Manifest.permission.READ_CALL_LOG);

    fun isDismissed(context: Context): Boolean = try {
        preferences(context).getBoolean(name, false)
    } catch (_: RuntimeException) {
        // Preferences are out of reach before the first unlock. Offering nothing is the safe answer.
        true
    }

    fun dismiss(context: Context) {
        try {
            preferences(context).edit().putBoolean(name, true).apply()
        } catch (_: RuntimeException) {
        }
    }

    /**
     * Asks for the permission. Android shows its dialog at most twice, and not at all for a
     * sideloaded app until restricted settings are allowed, so every ask after the first goes to
     * the app's page in Settings, where the permission can always be changed.
     */
    fun request(context: Context, attempt: Int) {
        val activity = context as? Activity
        if (activity != null && attempt == 0) {
            ActivityCompat.requestPermissions(activity, arrayOf(permission), RequestCode + ordinal)
            return
        }
        context.tryStartActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences("search_opt_ins", Context.MODE_PRIVATE)

    private companion object {
        const val RequestCode = 7300
    }
}

/** One line offering an opt-in source: what it adds, Allow, and a way to never be asked again. */
fun LazyListScope.OptInChip(
    key: String,
    @DrawableRes icon: Int,
    text: String,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    item(key = "opt-in-$key", contentType = "opt-in") {
        val shape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .height(48.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = MaterialTheme.transparency.surface))
                .clickable(role = Role.Button, onClick = onAllow)
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.search_toggle_allow),
                modifier = Modifier.padding(horizontal = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.close_20px),
                    contentDescription = stringResource(R.string.search_opt_in_dismiss),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
