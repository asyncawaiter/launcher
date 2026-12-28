package de.mm20.launcher2.ui.launcher

import android.content.Intent
import com.android.launcher3.GestureNavContract
import de.mm20.launcher2.ui.launcher.scaffold.ScaffoldPage
import de.mm20.launcher2.ui.launcher.tent.TentDesk


class LauncherActivity: SharedLauncherActivity(LauncherActivityMode.Launcher) {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val navContract = intent.let { GestureNavContract.fromIntent(it) }
        if (navContract != null) {
            val page = if (System.currentTimeMillis() - pauseTime > 5000L || pauseOnHome) {
                ScaffoldPage.Home
            } else {
                ScaffoldPage.Secondary
            }
            enterHomeTransitionManager.resolve(navContract, window, page)
        }
    }

    private val tentDesk by lazy { TentDesk(this) }

    override fun onResume() {
        super.onResume()
        tentDesk.start()
    }

    override fun onPause() {
        super.onPause()
        tentDesk.stop()
        enterHomeTransitionManager.clear()
    }
}