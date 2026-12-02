package com.macro.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

class MacroService : AccessibilityService() {

    companion object { var instance: MacroService? = null }

    /** Un paso de la macro: tap (endX = -1) o swipe. gap = espera antes de ejecutarlo (0 = usar intervalo). */
    class Act(
        var x: Int, var y: Int,
        var endX: Int = -1, var endY: Int = -1,
        var dur: Long = 50, var gap: Long = 0
    ) {
        var view: TextView? = null
        var p: LP? = null
    }

    private lateinit var wm: WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val acts = mutableListOf<Act>()
    private var panel: LinearLayout? = null
    private var panelP: LP? = null
    private var info: TextView? = null
    private var recBtn: TextView? = null
    private var playBtn: TextView? = null
    private var recView: View? = null
    private var recording = false
    private var playing = false
    private var loop = true
    private var interval = 800L
    private var idx = 0
    private var lastX = -1
    private var lastY = -1
    private var lastRecT = 0L

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lp(w: Int, hh: Int, extra: Int = 0) = LP(
        w, hh, LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or
            LP.FLAG_NOT_TOUCH_MODAL or extra,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showPanel()
    }

    // ---- Escaneo en tiempo real: detecta clicks hechos en cualquier app ----
    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            e.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) return
        if (e.packageName == packageName) return
        val n = e.source ?: return
        val r = Rect()
        n.getBoundsInScreen(r)
        lastX = r.centerX(); lastY = r.centerY()
        val label = (n.text ?: n.contentDescription ?: n.viewIdResourceName ?: n.className)
            ?.toString()?.take(22)
        say("Click: $label\n($lastX, $lastY)\n${e.packageName}")
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        closeAll()
        instance = null
        return super.onUnbind(intent)
    }

    private fun say(t: String) { info?.text = t }

    // ---- Panel flotante ----
    private fun btn(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(8), dp(7), dp(8), dp(7))
        setOnClickListener { onClick() }
    }

    fun showPanel() {
        if (panel != null) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xCC202124.toInt()); cornerRadius = dp(14).toFloat() }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val handle = btn("⠿") {}
        val rec = btn("⏺") { toggleRecord() }
        val play = btn("▶") { if (playing) stopPlay() else startPlay() }
        val loopB = btn("🔁∞") {}
        loopB.setOnClickListener { loop = !loop; loopB.text = if (loop) "🔁∞" else "1×" }
        val timeB = btn("⏱0.8s") {}
        timeB.setOnClickListener {
            val o = listOf(300L, 500L, 800L, 1500L, 3000L)
            interval = o[(o.indexOf(interval) + 1) % o.size]
            timeB.text = "⏱${interval / 1000.0}s"
        }
        recBtn = rec; playBtn = play
        info = TextView(this).apply {
            textSize = 10f; setTextColor(0xFFB0FFB0.toInt()); maxWidth = dp(140); text = "Listo"
        }
        listOf(
            handle,
            btn("＋") { addManual(resources.displayMetrics.widthPixels / 2, resources.displayMetrics.heightPixels / 2) },
            btn("📍") { if (lastX < 0) say("Aún no detecto clicks") else addManual(lastX, lastY) },
            rec, play, loopB, timeB,
            btn("🗑") { clearAll() },
            btn("✕") { closeAll() },
            info!!
        ).forEach { box.addView(it) }

        val p = lp(LP.WRAP_CONTENT, LP.WRAP_CONTENT).apply { x = dp(8); y = dp(120) }
        panel = box; panelP = p
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    p.x = sx + (e.rawX - tx).toInt(); p.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(box, p)
                }
            }
            true
        }
        wm.addView(box, p)
    }

    // ---- Círculos ----
    private fun addManual(cx: Int, cy: Int) {
        val a = Act(cx, cy)
        acts.add(a)
        attachCircle(a)
    }

    private fun attachCircle(a: Act) {
        val size = dp(52)
        val v = TextView(this).apply {
            gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 16f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(0x99FF3B30.toInt()); setStroke(dp(2), Color.WHITE)
            }
        }
        val locked = recording || playing
        val p = lp(size, size, if (locked) LP.FLAG_NOT_TOUCHABLE else 0).apply {
            x = a.x - size / 2; y = a.y - size / 2
        }
        a.view = v; a.p = p
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var t0 = 0L; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY; t0 = e.eventTime; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(e.rawX - tx, e.rawY - ty) > dp(8)) moved = true
                    if (moved) {
                        p.x = sx + (e.rawX - tx).toInt(); p.y = sy + (e.rawY - ty).toInt()
                        a.x = p.x + size / 2; a.y = p.y + size / 2
                        wm.updateViewLayout(v, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved && e.eventTime - t0 > 600) removeAct(a)
            }
            true
        }
        wm.addView(v, p)
        renumber()
    }

    private fun removeAct(a: Act) {
        a.view?.let { runCatching { wm.removeView(it) } }
        acts.remove(a)
        renumber()
    }

    private fun renumber() { acts.forEachIndexed { i, a -> a.view?.text = "${i + 1}" } }

    private fun lockCircles(lock: Boolean) {
        acts.forEach { a ->
            val v = a.view; val p = a.p
            if (v != null && p != null) {
                p.flags = if (lock) p.flags or LP.FLAG_NOT_TOUCHABLE else p.flags and LP.FLAG_NOT_TOUCHABLE.inv()
                v.alpha = if (playing) 0.35f else 1f
                runCatching { wm.updateViewLayout(v, p) }
            }
        }
    }

    // ---- Grabación: capa transparente que captura tus toques y los reenvía a la app ----
    private fun toggleRecord() {
        if (playing) { say("Detén la reproducción primero"); return }
        recording = !recording
        if (recording) {
            lastRecT = 0L
            lockCircles(true)
            val v = View(this).apply { setBackgroundColor(0x22FF0000) }
            val p = lp(LP.MATCH_PARENT, LP.MATCH_PARENT)
            recView = v
            attachRecTouch(v, p)
            wm.addView(v, p)
            panel?.let { wm.removeView(it); wm.addView(it, panelP!!) } // panel siempre encima
            say("Grabando: usa tu pantalla normal")
        } else {
            recView?.let { runCatching { wm.removeView(it) } }
            recView = null
            lockCircles(false)
            say("Grabado: ${acts.size} pasos")
        }
        recBtn?.text = if (recording) "🔴" else "⏺"
    }

    private fun attachRecTouch(v: View, p: LP) {
        var dx = 0f; var dy = 0f; var t0 = 0L
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; t0 = e.eventTime }
                MotionEvent.ACTION_UP -> {
                    val ux = e.rawX; val uy = e.rawY
                    val swipe = hypot(ux - dx, uy - dy) > dp(16)
                    val gap = if (lastRecT == 0L) 0L else (t0 - lastRecT).coerceIn(150L, 10000L)
                    lastRecT = e.eventTime
                    val a = if (swipe) Act(dx.toInt(), dy.toInt(), ux.toInt(), uy.toInt(), (e.eventTime - t0).coerceIn(120L, 2000L), gap)
                    else Act(dx.toInt(), dy.toInt(), gap = gap)
                    acts.add(a)
                    if (swipe) renumber() else attachCircle(a)
                    say("Paso ${acts.size}: (${a.x}, ${a.y})")
                    // dejar pasar el gesto a la app de abajo
                    p.flags = p.flags or LP.FLAG_NOT_TOUCHABLE
                    wm.updateViewLayout(v, p)
                    h.postDelayed({
                        performAct(a)
                        h.postDelayed({
                            if (recording) {
                                p.flags = p.flags and LP.FLAG_NOT_TOUCHABLE.inv()
                                runCatching { wm.updateViewLayout(v, p) }
                            }
                        }, a.dur + 150)
                    }, 60L)
                }
            }
            true
        }
    }

    // ---- Reproducción ----
    private fun performAct(a: Act) {
        val path = Path().apply {
            moveTo(a.x.toFloat(), a.y.toFloat())
            if (a.endX >= 0) lineTo(a.endX.toFloat(), a.endY.toFloat())
        }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, a.dur.coerceAtLeast(1L)))
            .build()
        dispatchGesture(g, null, null)
    }

    private fun startPlay() {
        if (acts.isEmpty()) { say("Agrega círculos o graba primero"); return }
        if (recording) toggleRecord()
        playing = true; idx = 0
        lockCircles(true)
        playBtn?.text = "⏹"
        runNext()
    }

    private fun runNext() {
        if (!playing) return
        if (acts.isEmpty()) { stopPlay(); return }
        if (idx >= acts.size) { if (loop) idx = 0 else { stopPlay(); return } }
        val a = acts[idx]
        val wait = if (a.gap > 0) a.gap else interval
        h.postDelayed({
            if (!playing) return@postDelayed
            performAct(a)
            idx++
            runNext()
        }, wait)
    }

    private fun stopPlay() {
        playing = false
        h.removeCallbacksAndMessages(null)
        lockCircles(false)
        playBtn?.text = "▶"
    }

    private fun clearAll() {
        stopPlay()
        if (recording) toggleRecord()
        acts.toList().forEach { removeAct(it) }
        say("Todo borrado")
    }

    private fun closeAll() {
        clearAll()
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
    }
}
