package com.anis.tecnocc

import android.content.Context
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

class ControlCenterView(ctx: Context) : FrameLayout(ctx) {

    private val MP = ViewGroup.LayoutParams.MATCH_PARENT
    private val ui = Handler(Looper.getMainLooper())
    private val tiles = ArrayList<GlassTile>()
    private val am: AudioManager = ctx.getSystemService(AudioManager::class.java)
    private var styleSnap = ""

    private val title: TextView
    private val bright: GlassSlider
    private val vol: GlassSlider

    private val tick = object : Runnable {
        override fun run() {
            try { refresh() } catch (t: Throwable) { L.e("refresh failed", t) }
            ui.postDelayed(this, 1500)
        }
    }

    init {
        isClickable = true
        setBackgroundColor(Color.argb(70, 0, 0, 0))
        val pad = ctx.dp(14f).toInt()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        addView(root, FrameLayout.LayoutParams(MP, MP))

        // Row A: connectivity card + media card
        val conn = card(vbox(
            hbox(cell(tile("📶", Actions.wifi(ctx))), cell(tile("🔵", Actions.bluetooth()))),
            hbox(cell(tile("↕", Actions.data(ctx))), cell(tile("✈", Actions.airplane(ctx))))
        ))
        title = TextView(ctx).apply {
            text = "Not Playing"
            setTextColor(Color.WHITE)
            textSize = 15f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
        }
        val media = card(vbox(
            title,
            hbox(
                btn("⏮", KeyEvent.KEYCODE_MEDIA_PREVIOUS),
                btn("⏯", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
                btn("⏭", KeyEvent.KEYCODE_MEDIA_NEXT)
            )
        ))
        root.addView(hbox(conn, media), lpH(1.15f))

        // Row B: left (rotate, mute, DND) + right (brightness, volume sliders)
        bright = GlassSlider(ctx, "☀").also { it.onChange = { v -> setBrightness(v) } }
        vol = GlassSlider(ctx, "🔊").also { it.onChange = { v -> setVolume(v) } }
        val left = vbox(
            hbox(cell(tile("🔄", Actions.rotate(ctx))), cell(tile("🔕", Actions.mute(ctx)))),
            tile("🌙", Actions.dnd(ctx), round = false, label = "Do Not Disturb")
        )
        root.addView(hbox(left, hbox(bright, vol)), lpH(2.3f))

        // Row C
        root.addView(hbox(
            cell(tile("🔦", Actions.torch(ctx))),
            cell(tile("📡", Actions.hotspot(ctx), onTap = { Actions.openTether(ctx) })),
            cell(tile("📍", Actions.location(ctx))),
            cell(tile("🔋", Actions.saver(ctx)))
        ), lpH(1f))

        // Row D
        root.addView(hbox(
            cell(tile("▦", onTap = { Actions.openQr(ctx) })),
            cell(tile("⏺", onTap = { Actions.openRecorder(ctx) })),
            cell(tile("⚙", onTap = { Actions.openSettings(ctx) })),
            cell(tile("🎛", onTap = { Actions.openModuleSettings(ctx) }))
        ), lpH(1f))
    }

    // ---------- layout helpers ----------
    private fun lpW(w: Float) = LinearLayout.LayoutParams(0, MP, w).apply {
        val m = context.dp(6f).toInt(); setMargins(m, m, m, m)
    }
    private fun lpH(w: Float) = LinearLayout.LayoutParams(MP, 0, w).apply {
        val m = context.dp(6f).toInt(); setMargins(m, m, m, m)
    }
    private fun hbox(vararg v: View) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        v.forEach { addView(it, lpW(1f)) }
    }
    private fun vbox(vararg v: View) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        v.forEach { addView(it, lpH(1f)) }
    }
    private fun cell(t: View) = FrameLayout(context).also {
        it.addView(t, FrameLayout.LayoutParams(MP, MP, Gravity.CENTER))
    }
    private fun card(content: View) = GlassFrame(context, false).also {
        val p = context.dp(8f).toInt()
        it.setPadding(p, p, p, p)
        it.addView(content, FrameLayout.LayoutParams(MP, MP))
    }
    private fun tile(
        glyph: String, act: Act? = null, onTap: (() -> Unit)? = null,
        round: Boolean = true, label: String? = null
    ): GlassTile = GlassTile(context, glyph, label, round, act, onTap).also { tiles.add(it) }

    private fun btn(glyph: String, key: Int) = TextView(context).apply {
        text = glyph
        textSize = 22f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        pressSpring()
        setOnClickListener { try { mediaKey(key) } catch (t: Throwable) { L.e("media key", t) } }
    }

    // ---------- behaviour ----------
    private fun mediaKey(code: Int) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun setBrightness(v: Float) {
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS,
                (v * 255).toInt().coerceIn(1, 255))
        } catch (t: Throwable) { L.e("brightness", t) }
    }

    private fun setVolume(v: Float) {
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
        } catch (t: Throwable) { L.e("volume", t) }
    }

    private fun readMedia(): String {
        try {
            val msm = context.getSystemService(MediaSessionManager::class.java)
            val c = msm.getActiveSessions(null).firstOrNull() ?: return "Not Playing"
            return c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: c.packageName
        } catch (t: Throwable) {
            return "Not Playing"
        }
    }

    private fun restyle(v: View) {
        if (v is GlassFrame) v.applyStyle()
        if (v is ViewGroup) for (i in 0 until v.childCount) restyle(v.getChildAt(i))
    }

    private fun refresh() {
        XPrefs.reload()
        val snap = "${Cfg.opacity}/${Cfg.blur}"
        if (snap != styleSnap) { styleSnap = snap; restyle(this) }
        if (!isShown) return
        tiles.forEach { it.refreshState() }
        if (!bright.dragging) {
            bright.value = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        }
        if (!vol.dragging) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            vol.value = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }
        title.text = readMedia()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ui.removeCallbacks(tick)
        ui.post(tick)
    }

    override fun onDetachedFromWindow() {
        ui.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    /** Never let our content enlarge the stock container: only measure when size is exact. */
    override fun onMeasure(w: Int, h: Int) {
        if (View.MeasureSpec.getMode(w) != View.MeasureSpec.EXACTLY ||
            View.MeasureSpec.getMode(h) != View.MeasureSpec.EXACTLY
        ) setMeasuredDimension(0, 0)
        else super.onMeasure(w, h)
    }
}
