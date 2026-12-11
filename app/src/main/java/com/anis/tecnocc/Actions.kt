package com.anis.tecnocc

import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import android.widget.Toast

class Act(val get: () -> Boolean, val set: (Boolean) -> Unit)

@Suppress("DEPRECATION")
object Actions {
    private var torchOn = false
    private var torchId: String? = null
    private var torchReg = false

    fun wifi(c: Context): Act {
        val wm = c.getSystemService(WifiManager::class.java)
        return Act({ wm.isWifiEnabled }, { wm.setWifiEnabled(it) })
    }

    fun bluetooth(): Act {
        val ad = BluetoothAdapter.getDefaultAdapter()
        return Act({ ad?.isEnabled == true }, { if (it) ad?.enable() else ad?.disable() })
    }

    fun data(c: Context): Act {
        val tm = c.getSystemService(TelephonyManager::class.java)
        return Act({ tm.isDataEnabled }, { tm.reflect("setDataEnabled", it) })
    }

    fun airplane(c: Context) = Act(
        { Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 },
        { on ->
            try {
                c.getSystemService(ConnectivityManager::class.java).reflect("setAirplaneMode", on)
            } catch (t: Throwable) {
                Settings.Global.putInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, if (on) 1 else 0)
                c.sendBroadcast(Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", on))
            }
        })

    fun torch(c: Context): Act {
        val cm = c.getSystemService(CameraManager::class.java)
        if (!torchReg) {
            torchReg = true
            try {
                torchId = cm.cameraIdList.firstOrNull { id ->
                    val ch = cm.getCameraCharacteristics(id)
                    ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                }
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == torchId) torchOn = enabled
                    }
                }, null)
            } catch (t: Throwable) { L.e("torch init failed", t) }
        }
        return Act({ torchOn }, { on -> val id = torchId; if (id != null) cm.setTorchMode(id, on) })
    }

    fun rotate(c: Context) = Act(
        { Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1 },
        { Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (it) 1 else 0) })

    fun mute(c: Context): Act {
        val am = c.getSystemService(AudioManager::class.java)
        return Act(
            { am.ringerMode != AudioManager.RINGER_MODE_NORMAL },
            { am.setRingerMode(if (it) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL) })
    }

    fun dnd(c: Context): Act {
        val nm = c.getSystemService(NotificationManager::class.java)
        return Act(
            { nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL },
            {
                nm.setInterruptionFilter(
                    if (it) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else NotificationManager.INTERRUPTION_FILTER_ALL
                )
            })
    }

    fun hotspot(c: Context): Act {
        val wm = c.getSystemService(WifiManager::class.java)
        return Act({ try { wm.reflect("isWifiApEnabled") as Boolean } catch (_: Throwable) { false } }, {})
    }

    fun location(c: Context): Act {
        val lm = c.getSystemService(LocationManager::class.java)
        return Act({ lm.isLocationEnabled }, { lm.reflect("setLocationEnabledForUser", it, Process.myUserHandle()) })
    }

    fun saver(c: Context): Act {
        val pm = c.getSystemService(PowerManager::class.java)
        return Act({ pm.isPowerSaveMode }, { pm.reflect("setPowerSaveModeEnabled", it) })
    }

    // ---- launchers (best effort, no guessing of private SystemUI classes) ----

    private fun start(c: Context, i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        try { c.getSystemService("statusbar")?.reflect("collapsePanels") } catch (_: Throwable) {}
        true
    } catch (t: Throwable) {
        L.i("start failed: $i -> ${t.javaClass.simpleName}")
        false
    }

    fun openTether(c: Context) {
        if (!start(c, Intent("android.settings.TETHER_SETTINGS"))) start(c, Intent(Settings.ACTION_WIRELESS_SETTINGS))
    }

    fun openQr(c: Context) {
        val ok = listOf(Intent("com.google.zxing.client.android.SCAN"), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            .any { start(c, it) }
        if (!ok) Toast.makeText(c, "No QR/camera app found", Toast.LENGTH_SHORT).show()
    }

    fun openRecorder(c: Context) {
        val pkgs = listOf("com.transsion.screenrecorder", "com.transsion.screenrecord", "com.android.systemui")
        for (p in pkgs) {
            val i = c.packageManager.getLaunchIntentForPackage(p) ?: continue
            if (start(c, i)) return
        }
        L.i("no screen recorder launcher found among $pkgs")
        Toast.makeText(c, "Screen recorder not found (see log)", Toast.LENGTH_SHORT).show()
    }

    fun openSettings(c: Context) { start(c, Intent(Settings.ACTION_SETTINGS)) }

    fun openModuleSettings(c: Context) {
        start(c, Intent().setClassName(Cfg.PKG, "com.anis.tecnocc.SettingsActivity"))
    }
}
