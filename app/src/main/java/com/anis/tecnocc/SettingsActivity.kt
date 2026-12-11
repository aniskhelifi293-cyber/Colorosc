package com.anis.tecnocc

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File

class SettingsActivity : Activity() {

    private lateinit var sp: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sp = openPrefs()
        val pad = dp(16f).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        root.addView(Switch(this).apply {
            text = "Enable TecnoCC"
            isChecked = sp.getBoolean(Cfg.ENABLED, true)
            setOnCheckedChangeListener { _, c -> save { putBoolean(Cfg.ENABLED, c) } }
        })
        root.addView(seek("Blur strength", Cfg.BLUR, 60, 0, 100))
        root.addView(seek("Glass opacity %", Cfg.OPACITY, 22, 0, 100))
        root.addView(seek("Show panel when height >= (dp)", Cfg.MINH, 300, 100, 900))
        root.addView(TextView(this).apply {
            setPadding(0, pad, 0, 0)
            text = "Changes apply live (every ~1.5s) while the panel is open.\n\n" +
                "Reset crash counter (root):\nsu -c rm /data/user/0/com.android.systemui/files/tecnocc_crash.txt\n\n" +
                "Restart System UI:\nsu -c pkill -f com.android.systemui"
        })
        setContentView(ScrollView(this).apply { addView(root) })
        save { }  // make sure the prefs file exists
    }

    @Suppress("DEPRECATION", "WorldReadableFiles")
    private fun openPrefs(): SharedPreferences = try {
        getSharedPreferences(Cfg.FILE, Context.MODE_WORLD_READABLE)
    } catch (t: SecurityException) {
        Toast.makeText(this, "MODE_WORLD_READABLE refused: settings may not reach System UI", Toast.LENGTH_LONG).show()
        getSharedPreferences(Cfg.FILE, Context.MODE_PRIVATE)
    }

    private fun save(block: SharedPreferences.Editor.() -> Unit) {
        val e = sp.edit()
        e.block()
        e.commit()
        try {
            val dir = File(applicationInfo.dataDir)
            dir.setExecutable(true, false)
            val sd = File(dir, "shared_prefs")
            sd.setExecutable(true, false)
            sd.setReadable(true, false)
            File(sd, Cfg.FILE + ".xml").setReadable(true, false)
        } catch (_: Throwable) {}
    }

    private fun seek(label: String, key: String, def: Int, min: Int, max: Int): View {
        val cur = sp.getInt(key, def)
        val tv = TextView(this).apply { text = "$label: $cur" }
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    val v = p + min
                    tv.text = "$label: $v"
                    if (fromUser) save { putInt(key, v) }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12f).toInt(), 0, 0)
            addView(tv)
            addView(sb)
        }
    }
}
