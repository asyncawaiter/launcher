package de.mm20.launcher2.ui.launcher.widgets.clock

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.transparency.transparency

private const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
private const val GEMINI_APP_PACKAGE = "com.google.android.apps.bard"
private const val SHAZAM_APP_PACKAGE = "com.shazam.android"

/**
 * Tasteful persistent home-screen search pill combining:
 * - Google Search (tap bar / G icon)
 * - Gemini Voice Mode (tap sparkle-wave button; long-press opens Gemini app)
 * - Google Lens (tap viewfinder button)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersistentGoogleSearchBar(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val isDark = LocalDarkTheme.current
    val pillShape = RoundedCornerShape(26.dp)
    val surfaceAlpha = if (isDark) 0.84f else (MaterialTheme.transparency.surface * 0.80f).coerceIn(0.56f, 0.88f)
    val baseColor = if (isDark) {
        Color(0xFF0B0D12)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val surfaceColor = baseColor.copy(alpha = surfaceAlpha)
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
    }
    val dividerColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    }

    val searchDesc = stringResource(R.string.google_bar_search_hint)
    val geminiDesc = stringResource(R.string.google_bar_gemini_voice)
    val lensDesc = stringResource(R.string.google_bar_lens)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .height(60.dp),
            shape = pillShape,
            color = surfaceColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = if (isDark) 0.dp else 2.dp,
            shadowElevation = if (isDark) 0.dp else 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Google Search tap target (G icon + subtle hint)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(role = Role.Button) {
                            launchGoogleSearch(context)
                        }
                        .padding(start = 14.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_google_g_20dp),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = Color.Unspecified,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = searchDesc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Subtle hairline divider separating search from AI/visual modes
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(24.dp)
                        .background(dividerColor)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Gemini Voice Mode button (generous 48dp touch target)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f))
                            .semantics { contentDescription = geminiDesc }
                            .combinedClickable(
                                role = Role.Button,
                                onClick = { launchGeminiVoiceMode(context) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    launchGeminiApp(context)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gemini_voice_20dp),
                            contentDescription = geminiDesc,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Google Lens button (generous 48dp touch target)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDark) Color.White.copy(alpha = 0.06f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
                            )
                            .semantics { contentDescription = lensDesc }
                            .clickable(role = Role.Button) {
                                launchGoogleLens(context)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_google_lens_20dp),
                            contentDescription = lensDesc,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun tryLaunchFirst(context: Context, intents: List<Intent>): Boolean {
    for (intent in intents) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) != null) {
            if (context.tryStartActivity(intent)) return true
        }
    }
    return false
}

internal fun launchGoogleSearch(context: Context) {
    val candidates = listOf(
        // Direct Google Search box input (same action as Google's own Search widget)
        Intent("com.google.android.googlequicksearchbox.TEXT_ASSIST").setPackage(GOOGLE_APP_PACKAGE),
        Intent("android.search.action.GLOBAL_SEARCH").setPackage(GOOGLE_APP_PACKAGE),
        Intent("com.google.android.googlequicksearchbox.GOOGLE_SEARCH").setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_WEB_SEARCH).setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
    )
    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun launchGeminiVoiceMode(context: Context) {
    // Google App gates Gemini's internal `feature=liveconv` deeplink strictly to the
    // Google-signed `com.google.android.apps.bard` caller, so third-party launchers cannot
    // jump straight into Gemini Live via `bard.google.com/android`. Instead, route through
    // Google App's public Search Live deeplink (`LiveActivity`, real-time voice + camera AI
    // Live mode with no caller allowlist), falling back to Google Voice Assist.
    val candidates = listOfNotNull(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://search.google/ways-to-search/voice/try"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/searchliveapp"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent("android.intent.action.VOICE_ASSIST").setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VOICE_COMMAND).setPackage(GOOGLE_APP_PACKAGE),
        Intent("com.samsung.android.intent.action.AI_ASSIST").setPackage(GOOGLE_APP_PACKAGE),
        context.packageManager.getLaunchIntentForPackage(GEMINI_APP_PACKAGE),
    )

    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun launchGeminiApp(context: Context) {
    val candidates = listOfNotNull(
        context.packageManager.getLaunchIntentForPackage(GEMINI_APP_PACKAGE),
        Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(
                GOOGLE_APP_PACKAGE,
                "com.google.android.apps.search.assistant.surfaces.voice.robin.launcher.RobinEntryPointActivity"
            )
        },
        Intent("com.samsung.android.intent.action.AI_ASSIST").setPackage(GOOGLE_APP_PACKAGE),
    )
    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun launchGoogleLens(context: Context) {
    // `google://lens` resolves to `LensExportedActivity`, which checks Google's first-party
    // caller allowlist and silently finishes for third-party launchers. Use Google App's
    // public `LensDeeplink` routes instead (no caller-package restriction).
    val candidates = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://search.google/ways-to-search/lens/try"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google/trylens"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://search.google/ways-to-search/lens/try"))
            .addCategory(Intent.CATEGORY_BROWSABLE),
    )
    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun launchGoogleSongSearch(context: Context) {
    val candidates = listOf(
        Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH")
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/songsearch"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(GOOGLE_APP_PACKAGE),
        Intent("com.shazam.android.intent.actions.START_TAGGING")
            .setPackage(SHAZAM_APP_PACKAGE),
    )
    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}

internal fun launchShazam(context: Context) {
    val candidates = listOfNotNull(
        Intent("com.shazam.android.intent.actions.START_TAGGING")
            .setPackage(SHAZAM_APP_PACKAGE),
        context.packageManager.getLaunchIntentForPackage(SHAZAM_APP_PACKAGE),
        Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH")
            .setPackage(GOOGLE_APP_PACKAGE),
    )
    if (!tryLaunchFirst(context, candidates)) {
        Toast.makeText(context, R.string.google_bar_app_unavailable, Toast.LENGTH_SHORT).show()
    }
}
