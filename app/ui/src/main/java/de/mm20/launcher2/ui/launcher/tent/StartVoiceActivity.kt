package de.mm20.launcher2.ui.launcher.tent

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.core.content.getSystemService
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGeminiVoiceMode

/** The shortcut that starts talking, by its name: apps may rename or renumber the id at any time. */
internal fun voiceShortcut(labels: List<String>): Int? =
    listOf("duet", "voice").firstNotNullOfOrNull { word ->
        labels.indexOfFirst { it.contains(word, ignoreCase = true) }.takeIf { it >= 0 }
    }

/**
 * Starts voice mode in Claude or Gemini for T3's desk view. Android lets only the home app start
 * another app's shortcut, so T3 asks here. It opens these two and nothing else.
 */
class StartVoiceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent.getStringExtra("app")) {
            "claude" -> startClaude()
            "gemini" -> launchGeminiVoiceMode(this)
        }
        finish()
    }

    private fun startClaude() {
        try {
            val launcherApps = getSystemService<LauncherApps>()
            val shortcuts = launcherApps?.getShortcuts(
                LauncherApps.ShortcutQuery().setPackage(CLAUDE_PACKAGE).setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                ),
                Process.myUserHandle(),
            ).orEmpty().filter { it.isEnabled }
            val voice = voiceShortcut(shortcuts.map { "${it.shortLabel} ${it.longLabel}" })
            if (voice != null) {
                launcherApps?.startShortcut(shortcuts[voice], null, null)
                return
            }
        } catch (e: Exception) {
            Log.w("StartVoice", "Claude's voice shortcut did not start", e)
        }
        packageManager.getLaunchIntentForPackage(CLAUDE_PACKAGE)?.let { tryStartActivity(it) }
    }

    private companion object {
        const val CLAUDE_PACKAGE = "com.anthropic.claude"
    }
}
