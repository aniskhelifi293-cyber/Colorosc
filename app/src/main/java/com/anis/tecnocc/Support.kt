package com.anis.tecnocc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import dalvik.system.DexFile
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.io.File

fun Context.dp(x: Float): Float = x * resources.displayMetrics.density

/** Calls a public method by name + arg count. Throws NoSuchMethodException if absent. */
fun Any.reflect(name: String, vararg args: Any?): Any? {
    val m = javaClass.methods.firstOrNull { it.name == name && it.parameterTypes.size == args.size }
        ?: throw NoSuchMethodException(name)
    m.isAccessible = true
    return m.invoke(this, *args)
}

object Cfg {
    const val PKG = "com.anis.tecnocc"
    const val FILE = "cc_prefs"
    const val ENABLED = "enabled"
    const val BLUR = "blur"
    const val OPACITY = "opacity"
    const val MINH = "min_height_dp"

    @Volatile var enabled = true
    @Volatile var blur = 60
    @Volatile var opacity = 22
    @Volatile var minHeightDp = 300
}

object L {
    const val TAG = "TecnoCC"
    fun i(m: String) {
        Log.i(TAG, m)
        try { XposedBridge.log("[$TAG] $m") } catch (_: Throwable) {}
    }
    fun e(m: String, t: Throwable? = null) {
        Log.e(TAG, m, t)
        try {
            XposedBridge.log("[$TAG] ERROR $m")
            if (t != null) XposedBridge.log(t)
        } catch (_: Throwable) {}
    }
}

object XPrefs {
    private var xp: XSharedPreferences? = null
    private var logged = false

    fun reload() {
        try {
            val p = xp ?: XSharedPreferences(Cfg.PKG, Cfg.FILE).also { xp = it }
            p.reload()
            Cfg.enabled = p.getBoolean(Cfg.ENABLED, true)
            Cfg.blur = p.getInt(Cfg.BLUR, 60)
            Cfg.opacity = p.getInt(Cfg.OPACITY, 22)
            Cfg.minHeightDp = p.getInt(Cfg.MINH, 300)
            if (!logged) {
                logged = true
                L.i("prefs: enabled=${Cfg.enabled} blur=${Cfg.blur} opacity=${Cfg.opacity} minH=${Cfg.minHeightDp}dp")
            }
        } catch (t: Throwable) {
            if (!logged) { logged = true; L.e("prefs read failed, using defaults", t) }
        }
    }
}

object Guard {
    private const val MAX = 3
    @Volatile var softErrors = 0
    @Volatile var disabledAtRuntime = false
    private var file: File? = null

    /** true = module may run. Counter = process starts that did not survive 30s. */
    fun init(dataDir: String): Boolean {
        val dir = File(dataDir, "files")
        dir.mkdirs()
        val f = File(dir, "tecnocc_crash.txt")
        file = f
        val n = read()
        if (n >= MAX) {
            L.i("MODULE DISABLED: crash counter=$n. Reset with: su -c rm ${f.absolutePath}")
            return false
        }
        write(n + 1)
        L.i("crash counter=${n + 1}/$MAX (resets after 30s of stable run)")
        Handler(Looper.getMainLooper()).postDelayed({
            if (softErrors == 0) { write(0); L.i("stable 30s -> crash counter reset") }
        }, 30_000)
        return true
    }

    fun fail(where: String, t: Throwable) {
        softErrors++
        disabledAtRuntime = true
        L.e("soft failure in $where -> stock panel restored", t)
    }

    private fun read(): Int = try { file!!.readText().trim().toInt() } catch (_: Throwable) { 0 }
    private fun write(n: Int) { try { file!!.writeText(n.toString()) } catch (_: Throwable) {} }
}

object Scanner {
    private val KEYS = listOf(
        "QSPanel", "QuickSettings", "QSContainer", "NotificationPanel", "QSTile",
        "ShadeController", "QSFragment", "QuickQSPanel", "NotificationShadeWindowView",
        "QuickStatusBarHeader", "ControlCenter"
    )

    fun allClasses(cl: ClassLoader): List<String> {
        val out = ArrayList<String>()
        try {
            val pathList = XposedHelpers.getObjectField(cl, "pathList")
            val elements = XposedHelpers.getObjectField(pathList, "dexElements") as Array<*>
            for (el in elements) {
                if (el == null) continue
                val df = XposedHelpers.getObjectField(el, "dexFile") as? DexFile ?: continue
                val en = df.entries()
                while (en.hasMoreElements()) out.add(en.nextElement())
            }
        } catch (t: Throwable) {
            L.e("dex scan failed", t)
        }
        return out
    }

    fun candidates(all: List<String>): List<String> = all.filter { n -> KEYS.any { n.contains(it) } }
}
