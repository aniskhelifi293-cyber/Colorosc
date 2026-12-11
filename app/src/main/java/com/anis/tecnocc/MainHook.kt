package com.anis.tecnocc

import android.widget.FrameLayout
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return
        try {
            L.i("loaded in process=${lpparam.processName}")
            if (!Guard.init(lpparam.appInfo.dataDir)) return

            val cl = lpparam.classLoader
            val all = Scanner.allClasses(cl)
            val cands = Scanner.candidates(all)
            L.i("dex classes=${all.size} candidates=${cands.size}")
            cands.take(500).forEach { L.i("candidate: $it") }

            val target = pickTarget(cl, all)
            if (target == null) {
                L.i("NO TARGET container found -> stock panel untouched")
                return
            }
            L.i("target container = ${target.name}")

            XposedBridge.hookAllConstructors(target, object : XC_MethodHook() {
                override fun afterHookedMethod(param: XC_MethodHook.MethodHookParam) {
                    try {
                        Overlay.install(param.thisObject as FrameLayout)
                    } catch (t: Throwable) {
                        Guard.fail("ctor hook", t)
                    }
                }
            })
            L.i("hooks installed")
        } catch (t: Throwable) {
            Guard.fail("handleLoadPackage", t)
        }
    }

    private fun pickTarget(cl: ClassLoader, all: List<String>): Class<*>? {
        val names = LinkedHashSet<String>()
        names.add("com.android.systemui.qs.QSContainerImpl")
        val rx = Regex("^com\\.android\\.systemui\\.[\\w.]*QS\\w*Container\\w*$")
        all.filter { rx.matches(it) }.forEach { names.add(it) }
        for (n in names) {
            val c = XposedHelpers.findClassIfExists(n, cl)
            if (c == null) { L.i("target? $n -> not found"); continue }
            val ok = FrameLayout::class.java.isAssignableFrom(c)
            L.i("target? $n -> found, isFrameLayout=$ok")
            if (ok) return c
        }
        return null
    }
}
