package com.anis.tecnocc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.min

fun View.springTo(target: Float) {
    for (p in arrayOf(DynamicAnimation.SCALE_X, DynamicAnimation.SCALE_Y)) {
        SpringAnimation(this, p, target).apply {
            spring.setStiffness(SpringForce.STIFFNESS_MEDIUM)
            spring.setDampingRatio(SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
        }.start()
    }
}

fun View.pressSpring(to: Float = 0.9f) {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.springTo(to)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.springTo(1f)
        }
        false
    }
}

/** Translucent rounded surface; tries a real background blur, falls back to plain tint. */
open class GlassFrame(
    ctx: Context,
    private val round: Boolean,
    private val radiusDp: Float = 26f
) : FrameLayout(ctx) {

    private val tint = GradientDrawable()
    private var blur: Drawable? = null
    protected var radiusPx: Float = ctx.dp(radiusDp)

    var lit = false
        set(v) { field = v; applyStyle() }

    init { background = tint }

    open fun applyStyle() {
        val a = (Cfg.opacity * 2.55f).toInt().coerceIn(0, 255)
        tint.cornerRadius = radiusPx
        tint.setColor(if (lit) Color.argb(235, 255, 255, 255) else Color.argb(a, 255, 255, 255))
        tint.setStroke(context.dp(1f).toInt().coerceAtLeast(1), Color.argb(64, 255, 255, 255))
        blur?.let {
            try {
                it.reflect("setBlurRadius", context.dp(Cfg.blur * 0.4f).toInt())
                it.reflect("setCornerRadius", radiusPx)
            } catch (_: Throwable) {}
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        radiusPx = if (round) min(w, h) / 2f else context.dp(radiusDp)
        applyStyle()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setupBlur()
        applyStyle()
    }

    private fun setupBlur() {
        if (blur != null || Build.VERSION.SDK_INT < 31) return
        try {
            val vri = reflect("getViewRootImpl") ?: return
            val d = vri.reflect("createBackgroundBlurDrawable") as? Drawable ?: return
            blur = d
            background = LayerDrawable(arrayOf(d, tint))
        } catch (t: Throwable) {
            if (!warned) { warned = true; L.e("background blur unavailable -> translucent fallback", t) }
        }
    }

    companion object { private var warned = false }
}

class GlassTile(
    ctx: Context,
    glyph: String,
    label: String?,
    private val circle: Boolean,
    private val act: Act?,
    private val onTap: (() -> Unit)?
) : GlassFrame(ctx, circle, 22f) {

    private val tv = TextView(ctx)

    init {
        tv.text = if (label != null) "$glyph  $label" else glyph
        tv.gravity = Gravity.CENTER
        tv.textSize = if (label != null) 15f else 22f
        tv.setTextColor(Color.WHITE)
        addView(tv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        isClickable = true
        pressSpring()
        setOnClickListener { click() }
    }

    private fun click() {
        try {
            if (onTap != null) onTap.invoke()
            else if (act != null) {
                act.set(!act.get())
                postDelayed({ refreshState() }, 300)
            }
        } catch (t: Throwable) {
            L.e("tile action failed", t)
        }
    }

    fun refreshState() {
        lit = try { act?.get?.invoke() == true } catch (_: Throwable) { false }
    }

    override fun applyStyle() {
        super.applyStyle()
        tv.setTextColor(if (lit) Color.BLACK else Color.WHITE)
    }

    override fun onMeasure(w: Int, h: Int) {
        if (circle) {
            val s = min(View.MeasureSpec.getSize(w), View.MeasureSpec.getSize(h))
            val spec = View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY)
            super.onMeasure(spec, spec)
        } else super.onMeasure(w, h)
    }
}

class GlassSlider(ctx: Context, glyph: String) : GlassFrame(ctx, false, 34f) {

    var onChange: ((Float) -> Unit)? = null
    var dragging = false
        private set

    var value = 0.5f
        set(v) { field = v.coerceIn(0f, 1f); updateGlyph(); invalidate() }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 255, 255, 255) }
    private val path = Path()
    private val icon = TextView(ctx)

    init {
        icon.text = glyph
        icon.textSize = 24f
        icon.gravity = Gravity.CENTER
        icon.setTextColor(Color.WHITE)
        addView(icon, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = ctx.dp(18f).toInt() })
        isClickable = true
    }

    private fun updateGlyph() { icon.setTextColor(if (value > 0.1f) Color.BLACK else Color.WHITE) }

    override fun dispatchDraw(c: Canvas) {
        path.reset()
        path.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radiusPx, radiusPx, Path.Direction.CW)
        c.save()
        c.clipPath(path)
        c.drawRect(0f, height * (1f - value), width.toFloat(), height.toFloat(), fill)
        c.restore()
        super.dispatchDraw(c)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                springTo(1.04f)
                touchSet(e)
            }
            MotionEvent.ACTION_MOVE -> touchSet(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                springTo(1f)
            }
        }
        return true
    }

    private fun touchSet(e: MotionEvent) {
        value = 1f - e.y / height.coerceAtLeast(1)
        onChange?.invoke(value)
    }
}
