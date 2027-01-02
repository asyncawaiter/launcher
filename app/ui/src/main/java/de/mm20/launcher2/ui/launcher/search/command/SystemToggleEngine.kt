package de.mm20.launcher2.ui.launcher.search.command

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A system switch Search can flip in place.
 *
 * @param adbOnly it writes a secure setting, which Android only allows once the permission has
 * been granted from a computer with [SystemToggleEngine.grantCommand].
 */
enum class SystemToggle(val adbOnly: Boolean = false) {
    Flashlight,
    RingerMute,
    DoNotDisturb,
    AutoRotate,
    PrivateDns(adbOnly = true),
    AlwaysOnDisplay(adbOnly = true),
    HighRefreshRate(adbOnly = true),
    WirelessDebugging(adbOnly = true),
    BankingMode(adbOnly = true),
}

sealed interface ToggleStatus {
    /** The switch can be flipped right now. */
    data class Ready(val on: Boolean) : ToggleStatus

    /** The user can allow it on the screen [grant] opens. */
    data class NeedsAccess(val grant: Intent) : ToggleStatus

    /** Not on this device, or not allowed. The entry behaves like any other settings screen. */
    data object Unavailable : ToggleStatus
}

/**
 * Reads and flips [SystemToggle]s. Every call is guarded: a toggle the device refuses reports
 * [ToggleStatus.Unavailable] or fails quietly, and the caller opens the settings screen instead.
 */
object SystemToggleEngine {

    private const val PrivateDnsMode = "private_dns_mode"
    private const val PrivateDnsSpecifier = "private_dns_specifier"
    private const val DozeAlwaysOn = "doze_always_on"
    private const val SamsungAodMode = "aod_mode"
    private const val SamsungRefreshMode = "refresh_rate_mode"
    private const val SamsungCoverRefreshMode = "refresh_rate_mode_cover"
    private const val PeakRefreshRate = "peak_refresh_rate"
    private const val AdbWifiEnabled = "adb_wifi_enabled"

    private val _revision = MutableStateFlow(0)

    /** Changes whenever a toggle may have changed, so rows know to read their state again. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    private var torchCamera: String? = null

    @Volatile
    private var torchOn = false

    @Volatile
    private var torchWatched = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchCamera || torchOn == enabled) return
            torchOn = enabled
            _revision.update { it + 1 }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId != torchCamera || !torchOn) return
            torchOn = false
            _revision.update { it + 1 }
        }
    }

    /** The command that unlocks the [SystemToggle.adbOnly] toggles. */
    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}"

    fun canWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED

    fun status(context: Context, toggle: SystemToggle): ToggleStatus {
        val app = context.applicationContext
        return try {
            when (toggle) {
                SystemToggle.Flashlight -> {
                    watchTorch(app)
                    if (torchCamera == null) ToggleStatus.Unavailable else ToggleStatus.Ready(torchOn)
                }

                SystemToggle.RingerMute -> {
                    val audio = app.getSystemService<AudioManager>() ?: return ToggleStatus.Unavailable
                    ToggleStatus.Ready(audio.ringerMode != AudioManager.RINGER_MODE_NORMAL)
                }

                SystemToggle.DoNotDisturb -> {
                    val manager = app.getSystemService<NotificationManager>() ?: return ToggleStatus.Unavailable
                    if (!manager.isNotificationPolicyAccessGranted) {
                        ToggleStatus.NeedsAccess(
                            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        ToggleStatus.Ready(
                            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                        )
                    }
                }

                SystemToggle.AutoRotate -> {
                    if (!Settings.System.canWrite(app)) {
                        ToggleStatus.NeedsAccess(
                            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${app.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        val resolver = app.contentResolver
                        ToggleStatus.Ready(
                            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                        )
                    }
                }

                else -> {
                    if (!canWriteSecureSettings(app)) return ToggleStatus.Unavailable
                    readSecure(app, toggle)?.let { ToggleStatus.Ready(it) } ?: ToggleStatus.Unavailable
                }
            }
        } catch (_: Exception) {
            ToggleStatus.Unavailable
        }
    }

    /**
     * Flips [toggle] if it is [ToggleStatus.Ready]. Returns its new state, or null if it could not
     * be changed.
     */
    fun flip(context: Context, toggle: SystemToggle): Boolean? {
        val current = status(context, toggle) as? ToggleStatus.Ready ?: return null
        return if (set(context, toggle, !current.on)) !current.on else null
    }

    /** Returns true only if the device took the change. */
    fun set(context: Context, toggle: SystemToggle, on: Boolean): Boolean {
        val app = context.applicationContext
        val done = try {
            when (toggle) {
                SystemToggle.Flashlight -> {
                    watchTorch(app)
                    val camera = torchCamera ?: return false
                    app.getSystemService<CameraManager>()?.setTorchMode(camera, on) ?: return false
                    torchOn = on
                    true
                }

                SystemToggle.RingerMute -> {
                    val audio = app.getSystemService<AudioManager>() ?: return false
                    val silentAllowed = app.getSystemService<NotificationManager>()
                        ?.isNotificationPolicyAccessGranted == true
                    // Silencing the ringer outright counts as Do Not Disturb, which needs its own
                    // access. Vibrate does not.
                    audio.ringerMode = when {
                        !on -> AudioManager.RINGER_MODE_NORMAL
                        silentAllowed -> AudioManager.RINGER_MODE_SILENT
                        else -> AudioManager.RINGER_MODE_VIBRATE
                    }
                    (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) == on
                }

                SystemToggle.DoNotDisturb -> {
                    val manager = app.getSystemService<NotificationManager>() ?: return false
                    if (!manager.isNotificationPolicyAccessGranted) return false
                    manager.setInterruptionFilter(
                        if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        else NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                    true
                }

                SystemToggle.AutoRotate -> {
                    if (!Settings.System.canWrite(app)) return false
                    Settings.System.putInt(
                        app.contentResolver,
                        Settings.System.ACCELEROMETER_ROTATION,
                        if (on) 1 else 0,
                    )
                }

                else -> {
                    if (!canWriteSecureSettings(app)) return false
                    writeSecure(app, toggle, on)
                    readSecure(app, toggle) == on
                }
            }
        } catch (_: Exception) {
            false
        }
        _revision.update { it + 1 }
        return done
    }

    private fun readSecure(context: Context, toggle: SystemToggle): Boolean? {
        val resolver = context.contentResolver
        return when (toggle) {
            SystemToggle.PrivateDns ->
                (Settings.Global.getString(resolver, PrivateDnsMode) ?: "opportunistic") != "off"

            SystemToggle.AlwaysOnDisplay -> {
                // One UI keeps its own switch; where it exists it is the one the screen obeys.
                val samsung = Settings.System.getInt(resolver, SamsungAodMode, -1)
                if (samsung >= 0) samsung == 1 else Settings.Secure.getInt(resolver, DozeAlwaysOn, 0) == 1
            }

            SystemToggle.HighRefreshRate -> {
                val samsung = Settings.Secure.getString(resolver, SamsungRefreshMode)
                when {
                    samsung != null -> samsung != "0"
                    else -> {
                        val peak = Settings.System.getFloat(resolver, PeakRefreshRate, -1f)
                        if (peak < 0f) null else peak > 61f
                    }
                }
            }

            SystemToggle.WirelessDebugging -> Settings.Global.getInt(resolver, AdbWifiEnabled, 0) == 1
            SystemToggle.BankingMode -> BankingMode.of(context).isOn
            else -> null
        }
    }

    private fun writeSecure(context: Context, toggle: SystemToggle, on: Boolean) {
        val resolver = context.contentResolver
        when (toggle) {
            SystemToggle.PrivateDns -> {
                // Back on goes to the user's own provider if they had named one.
                val hasProvider = !Settings.Global.getString(resolver, PrivateDnsSpecifier).isNullOrBlank()
                val mode = when {
                    !on -> "off"
                    hasProvider -> "hostname"
                    else -> "opportunistic"
                }
                Settings.Global.putString(resolver, PrivateDnsMode, mode)
            }

            SystemToggle.AlwaysOnDisplay -> {
                Settings.Secure.putInt(resolver, DozeAlwaysOn, if (on) 1 else 0)
                if (Settings.System.getInt(resolver, SamsungAodMode, -1) >= 0) {
                    runCatching { Settings.System.putInt(resolver, SamsungAodMode, if (on) 1 else 0) }
                }
            }

            SystemToggle.HighRefreshRate -> {
                if (Settings.Secure.getString(resolver, SamsungRefreshMode) != null) {
                    val mode = if (on) "1" else "0"
                    Settings.Secure.putString(resolver, SamsungRefreshMode, mode)
                    if (Settings.Secure.getString(resolver, SamsungCoverRefreshMode) != null) {
                        Settings.Secure.putString(resolver, SamsungCoverRefreshMode, mode)
                    }
                } else {
                    Settings.System.putFloat(resolver, PeakRefreshRate, if (on) 120f else 60f)
                }
            }

            SystemToggle.WirelessDebugging -> {
                // On its own it would leave USB debugging off, so it ends banking mode first
                if (on) BankingMode.of(context).run { if (isOn) set(false) }
                Settings.Global.putInt(resolver, AdbWifiEnabled, if (on) 1 else 0)
            }

            SystemToggle.BankingMode -> BankingMode.of(context).set(on)

            else -> Unit
        }
    }

    /** Finds the camera with a flash and starts following its torch, once. */
    @Synchronized
    private fun watchTorch(context: Context) {
        if (torchWatched) return
        torchWatched = true
        val manager = context.getSystemService<CameraManager>() ?: return
        val ids = manager.cameraIdList
        fun hasFlash(id: String) =
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        torchCamera = ids.firstOrNull { id ->
            hasFlash(id) && manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: ids.firstOrNull { hasFlash(it) }
        if (torchCamera != null) {
            manager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        }
    }
}
