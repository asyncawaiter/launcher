package de.mm20.launcher2.ui.launcher.tent

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.getSystemService
import de.mm20.launcher2.ktx.tryStartActivity
import kotlin.math.abs

/**
 * Standing as a tent: hinge partly open, cover screen in use and on its side. [gy] is gravity along
 * the cover's long edge. The same rule as T3's `isTent`, which decides again once it is open.
 */
internal fun isTent(angle: Float?, gy: Float?, smallestWidthDp: Int): Boolean =
    angle != null && gy != null && smallestWidthDp < 600 && angle in 20f..130f && abs(gy) < 5f

/**
 * Opens T3's desk view when the phone is stood up as a tent on the home screen. Only the moment it
 * is stood up counts, so going home while it stands stays home.
 */
internal class TentDesk(private val activity: Activity) : SensorEventListener {
    private val sensors = activity.getSystemService<SensorManager>()
    private val hinge = sensors?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    private val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val handler = Handler(Looper.getMainLooper())
    private var angle: Float? = null
    private var gy: Float? = null
    private var pending: Boolean? = null

    fun start() {
        if (hinge == null || gravity == null) return
        if (SystemClock.elapsedRealtime() - leftAt > FOLDING_MS) wasFlat = false
        sensors?.registerListener(this, hinge, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stop() {
        leftAt = SystemClock.elapsedRealtime()
        sensors?.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
        angle = null
        gy = null
        pending = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_HINGE_ANGLE) {
            val couldBe = event.values[0] in 20f..130f
            // Gravity reports all the time, so it only runs while the hinge could be a tent's.
            if (couldBe && angle?.let { it in 20f..130f } != true) {
                sensors?.registerListener(this, gravity, SensorManager.SENSOR_DELAY_NORMAL)
            } else if (!couldBe) {
                sensors?.unregisterListener(this, gravity)
                gy = null
            }
            angle = event.values[0]
            if (couldBe && gy == null) return
        } else {
            gy = event.values[1]
        }
        val tent = isTent(angle, gy, activity.resources.configuration.smallestScreenWidthDp)
        if (tent == pending) return
        pending = tent
        handler.removeCallbacksAndMessages(null)
        // The phone passes through these poses while it is folded, so a new one has to last.
        handler.postDelayed({
            if (tent && wasFlat) openT3()
            wasFlat = !tent
        }, SETTLE_MS)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private fun openT3() {
        // Its normal start: T3 sees the same tent and shows the desk view over itself.
        val t3 = activity.packageManager.getLaunchIntentForPackage(T3_PACKAGE) ?: return
        activity.tryStartActivity(t3)
    }

    private companion object {
        const val T3_PACKAGE = "com.t3tools.t3code.preview"
        const val SETTLE_MS = 700L
        const val FOLDING_MS = 5_000L

        // Folding to the cover screen recreates the activity, so these outlive it.
        var wasFlat = false
        var leftAt = 0L
    }
}
