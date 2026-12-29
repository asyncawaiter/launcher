package de.mm20.launcher2.ui.launcher.tent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.mm20.launcher2.ktx.tryStartActivity

/**
 * T3's desk view holds the cover screen on, and Android lets only the app in front end that. When
 * the phone is opened with another app in front, T3 asks here, since the home app may open a screen
 * from behind: an invisible one of T3's, which gives the big screen back. It opens nothing else.
 */
class EndCoverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.tryStartActivity(
            Intent("com.t3tools.tent.action.END_COVER")
                .setPackage(T3_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }
}
