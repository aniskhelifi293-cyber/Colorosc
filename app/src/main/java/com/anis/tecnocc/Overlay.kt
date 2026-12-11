package com.anis.tecnocc

import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import java.lang.reflect.Method
import java.util.WeakHashMap

object Overlay {
    private val map = WeakHashMap<FrameLayout, Controller>()

    fun install(host: FrameLayout) {
        synchronized(map) {
            if (map.containsKey(host)) return
            map[host] = Controller(host)
        }
        L.i("controller installed on ${host.javaClass.name}")
    }
}

class Controller(private val host: FrameLayout) :
    View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {

    private val MP = ViewGroup.LayoutParams.MATCH_PARENT
    private var cc: ControlCenterView? = null
    private var listening = false
    private var lastShown = false
    private var dimmed = false
    private var logCount = 0

    private val getTA: Method? = try { View::class.java.getMethod("getTransitionAlpha") } catch (_: Throwable) { null }
    private val setTA: Method? = try {
        View::class.java.getMethod("setTransitionAlpha", Float::class.javaPrimitiveType)
    } catch (_: Throwable) { null }

    init {
        host.addOnAttachStateChangeListener(this)
        if (host.isAttachedToWindow) onViewAttachedToWindow(host)
    }

    override fun onViewAttachedToWindow(v: View) {
        try {
            XPrefs.reload()
            if (!listening) {
                host.viewTreeObserver.addOnPreDrawListener(this)
                listening = true
            }
        } catch (t: Throwable) { fail(t) }
    }

    override fun onViewDetachedFromWindow(v: View) {
        try {
            if (listening) host.viewTreeObserver.removeOnPreDrawListener(this)
        } catch (_: Throwable) {}
        listening = false
    }

    override fun onPreDraw(): Boolean {
        return try {
            !sync()   // if hierarchy changed, cancel this frame and redraw
        } catch (t: Throwable) {
            fail(t); true
        }
    }

    /** returns true if the view hierarchy was changed */
    private fun sync(): Boolean {
        val w = host.width
        val h = host.height
        val minPx = host.context.dp(Cfg.minHeightDp.toFloat())
        val want = !Guard.disabledAtRuntime && Cfg.enabled && w > 0 && h >= minPx
        if ((want != lastShown || logCount < 5) && logCount < 60) {
            logCount++
            L.i("host ${w}x$h minPx=${minPx.toInt()} showing=$want children=${host.childCount}")
        }
        lastShown = want
        if (!want) { restore(); return false }

        var changed = false
        var v = cc
        if (v == null) { v = ControlCenterView(host.context); cc = v }
        if (v.parent !== host) {
            host.addView(v, FrameLayout.LayoutParams(MP, MP))
            changed = true
        } else if (host.getChildAt(host.childCount - 1) !== v) {
            v.bringToFront()
            changed = true
        }
        if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
        for (i in 0 until host.childCount) {
            val c = host.getChildAt(i)
            if (c !== v) transAlpha(c, 0f)
        }
        dimmed = true
        return changed
    }

    private fun restore() {
        val v = cc
        if (dimmed) {
            for (i in 0 until host.childCount) {
                val c = host.getChildAt(i)
                if (c !== v) transAlpha(c, 1f)
            }
            dimmed = false
        }
        if (v != null && v.parent === host && v.visibility != View.GONE) v.visibility = View.GONE
    }

    private fun transAlpha(c: View, a: Float) {
        try {
            val g = getTA
            val s = setTA
            if (g != null && s != null) {
                if ((g.invoke(c) as Float) != a) s.invoke(c, a)
            } else if (c.alpha != a) c.alpha = a
        } catch (_: Throwable) {
            if (c.alpha != a) c.alpha = a
        }
    }

    private fun fail(t: Throwable) {
        Guard.fail("overlay", t)
        try { if (listening) host.viewTreeObserver.removeOnPreDrawListener(this) } catch (_: Throwable) {}
        listening = false
        try { dimmed = true; restore(); cc?.let { host.removeView(it) } } catch (_: Throwable) {}
    }
}
