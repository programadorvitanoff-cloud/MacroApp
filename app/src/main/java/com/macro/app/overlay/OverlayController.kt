package com.macro.app.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.LinearLayout
import android.widget.TextView
import com.macro.app.core.Engine
import com.macro.app.data.Macro
import com.macro.app.data.MacroRepository
import com.macro.app.data.Step
import com.macro.app.data.StepType
import com.macro.app.service.MacroAccessibilityService
import kotlin.math.hypot

/**
 * Panel flotante + círculos + capa de grabación.
 * Usa TYPE_ACCESSIBILITY_OVERLAY (no necesita permiso de "superponer sobre otras apps").
 */
class OverlayController(private val svc: MacroAccessibilityService) {

    private class Item(
        var type: StepType, var x: Int, var y: Int,
        var endX: Int = -1, var endY: Int = -1,
        var dur: Long = 50L, var wait: Long = 0L
    ) {
        var view: TextView? = null
        var lp: LP? = null
    }

    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val items = mutableListOf<Item>()
    private val intervals = listOf(300L, 500L, 800L, 1500L, 3000L)

    private var panel: LinearLayout? = null
    private var panelLp: LP? = null
    private var info: TextView? = null
    private var recBtn: TextView? = null
    private var playBtn: TextView? = null
    private var loopBtn: TextView? = null
    private var timeBtn: TextView? = null
    private var recView: View? = null
    private var recording = false
    private var locked = false
    private var loop = true
    private var interval = 800L
    private var lastRecT = 0L

    private fun dp(v: Int) = (v * svc.resources.displayMetrics.density).toInt()

    private fun lp(w: Int, h: Int, extra: Int = 0) = LP(
        w, h, LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or
            LP.FLAG_NOT_TOUCH_MODAL or extra,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun btn(t: String, onClick: () -> Unit) = TextView(svc).apply {
        text = t; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(8), dp(7), dp(8), dp(7))
        setOnClickListener { onClick() }
    }

    private fun loopLabel() = if (loop) "🔁∞" else "1×"
    private fun timeLabel() = "⏱${interval / 1000.0}s"

    // ---------- mostrar / ocultar ----------
    fun show() {
        if (panel != null) return
        val box = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xCC202124.toInt()); cornerRadius = dp(14).toFloat() }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val handle = btn("⠿") {}
        val rec = btn("⏺") { setRecording(!recording) }
        val play = btn("▶") {
            if (Engine.state.value.playing) svc.stopPlayback()
            else svc.play("Borrador", snapshot(), if (loop) 0 else 1, interval)
        }
        val loopB = btn(loopLabel()) {
            loop = !loop
            loopBtn?.text = loopLabel()
        }
        val timeB = btn(timeLabel()) {
            interval = intervals[(intervals.indexOf(interval) + 1) % intervals.size]
            timeBtn?.text = timeLabel()
        }
        recBtn = rec; playBtn = play; loopBtn = loopB; timeBtn = timeB
        val infoView = TextView(svc).apply {
            textSize = 10f; setTextColor(0xFFB0FFB0.toInt()); maxWidth = dp(140); text = "Listo"
        }
        info = infoView
        listOf(
            handle,
            btn("＋") {
                val dm = svc.resources.displayMetrics
                addAt(dm.widthPixels / 2, dm.heightPixels / 2)
            },
            btn("📍") {
                val l = Engine.state.value.last
                if (l == null) say("Aún no detecto clicks") else addAt(l.x, l.y)
            },
            rec, play, loopB, timeB,
            btn("💾") { saveDraft() },
            btn("🗑") { clearAll() },
            btn("✕") { hide() },
            infoView
        ).forEach { box.addView(it) }

        val p = lp(LP.WRAP_CONTENT, LP.WRAP_CONTENT).apply { x = dp(8); y = dp(120) }
        panel = box; panelLp = p
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    p.x = sx + (e.rawX - tx).toInt()
                    p.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(box, p)
                }
            }
            true
        }
        wm.addView(box, p)
        items.forEach { attach(it) }
        Engine.update { it.copy(overlayShown = true, draftCount = items.size) }
    }

    fun hide() {
        setRecording(false)
        items.forEach { removeItemView(it) }
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        Engine.update { it.copy(overlayShown = false) }
    }

    fun destroy() {
        hide()
        items.clear()
    }

    fun say(t: String) { info?.text = t }
    fun setPlayingUi(on: Boolean) { playBtn?.text = if (on) "⏹" else "▶" }

    // ---------- datos ----------
    fun snapshot(): List<Step> = items.map { Step(it.type, it.x, it.y, it.endX, it.endY, it.dur, it.wait) }

    fun load(m: Macro) {
        setRecording(false)
        items.forEach { removeItemView(it) }
        items.clear()
        m.steps.forEach { s ->
            val item = Item(s.type, s.x, s.y, s.endX, s.endY, s.durMs, s.waitMs)
            items.add(item)
            if (panel != null) attach(item)
        }
        loop = m.repeat == 0
        interval = m.defaultWaitMs
        loopBtn?.text = loopLabel()
        timeBtn?.text = timeLabel()
        refreshCount()
        say("Cargada: ${m.name}")
    }

    private fun saveDraft() {
        if (items.isEmpty()) { say("Nada que guardar"); return }
        val n = MacroRepository.macros.value.size + 1
        MacroRepository.upsert(
            Macro(name = "Macro $n", steps = snapshot(), repeat = if (loop) 0 else 1, defaultWaitMs = interval)
        )
        say("Guardado: Macro $n ✔")
    }

    private fun clearAll() {
        setRecording(false)
        items.forEach { removeItemView(it) }
        items.clear()
        refreshCount()
        say("Todo borrado")
    }

    private fun refreshCount() { Engine.update { it.copy(draftCount = items.size) } }

    // ---------- círculos ----------
    private fun addAt(x: Int, y: Int) {
        val item = Item(StepType.TAP, x, y)
        items.add(item)
        attach(item)
    }

    private fun attach(item: Item) {
        val size = dp(52)
        val color = when (item.type) {
            StepType.TAP -> 0x99FF3B30
            StepType.LONG_PRESS -> 0x9934C759
            StepType.SWIPE -> 0x990A84FF
        }.toInt()
        val v = TextView(svc).apply {
            gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 16f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(color); setStroke(dp(2), Color.WHITE)
            }
        }
        val p = lp(size, size, if (locked || recording) LP.FLAG_NOT_TOUCHABLE else 0).apply {
            x = item.x - size / 2
            y = item.y - size / 2
        }
        item.view = v; item.lp = p
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var t0 = 0L; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY; t0 = e.eventTime; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(e.rawX - tx, e.rawY - ty) > dp(8)) moved = true
                    if (moved) {
                        val nx = sx + (e.rawX - tx).toInt()
                        val ny = sy + (e.rawY - ty).toInt()
                        val ddx = nx - p.x
                        val ddy = ny - p.y
                        p.x = nx; p.y = ny
                        item.x = nx + size / 2; item.y = ny + size / 2
                        if (item.endX >= 0) { item.endX += ddx; item.endY += ddy }
                        wm.updateViewLayout(v, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved && e.eventTime - t0 > 600) removeItem(item)
            }
            true
        }
        wm.addView(v, p)
        renumber()
        refreshCount()
    }

    private fun removeItemView(item: Item) {
        item.view?.let { runCatching { wm.removeView(it) } }
        item.view = null
    }

    private fun removeItem(item: Item) {
        removeItemView(item)
        items.remove(item)
        renumber()
        refreshCount()
    }

    private fun renumber() { items.forEachIndexed { i, it -> it.view?.text = "${i + 1}" } }

    private fun applyTouchable() {
        val lock = locked || recording
        items.forEach { item ->
            val v = item.view
            val p = item.lp
            if (v != null && p != null) {
                p.flags = if (lock) p.flags or LP.FLAG_NOT_TOUCHABLE else p.flags and LP.FLAG_NOT_TOUCHABLE.inv()
                v.alpha = if (locked) 0.35f else 1f
                runCatching { wm.updateViewLayout(v, p) }
            }
        }
    }

    fun setLocked(on: Boolean) { locked = on; applyTouchable() }

    fun highlight(index: Int) {
        items.forEachIndexed { k, item ->
            item.view?.apply {
                val on = k == index
                scaleX = if (on) 1.3f else 1f
                scaleY = if (on) 1.3f else 1f
                alpha = if (index < 0) (if (locked) 0.35f else 1f) else if (on) 1f else 0.35f
            }
        }
    }

    // ---------- grabación ----------
    fun setRecording(on: Boolean) {
        if (on == recording) return
        if (on && (panel == null || Engine.state.value.playing)) { say("No se puede grabar ahora"); return }
        recording = on
        if (on) {
            lastRecT = 0L
            applyTouchable()
            val v = View(svc).apply { setBackgroundColor(0x22FF0000) }
            val p = lp(LP.MATCH_PARENT, LP.MATCH_PARENT)
            recView = v
            attachRecTouch(v, p)
            wm.addView(v, p)
            panel?.let { runCatching { wm.removeView(it) }; wm.addView(it, panelLp!!) } // el panel queda encima
            say("Grabando: usa tu pantalla normal")
        } else {
            recView?.let { runCatching { wm.removeView(it) } }
            recView = null
            applyTouchable()
            say("Grabado: ${items.size} pasos")
        }
        recBtn?.text = if (recording) "🔴" else "⏺"
        Engine.update { it.copy(recording = recording) }
    }

    private fun attachRecTouch(v: View, p: LP) {
        var dx = 0f; var dy = 0f; var t0 = 0L
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; t0 = e.eventTime }
                MotionEvent.ACTION_UP -> {
                    val ux = e.rawX
                    val uy = e.rawY
                    val hold = e.eventTime - t0
                    val moved = hypot(ux - dx, uy - dy) > dp(16)
                    val type = when {
                        moved -> StepType.SWIPE
                        hold >= 500 -> StepType.LONG_PRESS
                        else -> StepType.TAP
                    }
                    val wait = if (lastRecT == 0L) 0L else (t0 - lastRecT).coerceIn(150L, 10000L)
                    lastRecT = e.eventTime
                    val dur = when (type) {
                        StepType.TAP -> 50L
                        StepType.LONG_PRESS -> hold.coerceIn(500L, 5000L)
                        StepType.SWIPE -> hold.coerceIn(120L, 2000L)
                    }
                    val item = Item(
                        type, dx.toInt(), dy.toInt(),
                        if (moved) ux.toInt() else -1, if (moved) uy.toInt() else -1,
                        dur, wait
                    )
                    items.add(item)
                    attach(item)
                    say("Paso ${items.size}: ${type.name.lowercase()} (${item.x}, ${item.y})")
                    val step = Step(item.type, item.x, item.y, item.endX, item.endY, item.dur, item.wait)
                    // dejar pasar el gesto a la app de abajo
                    p.flags = p.flags or LP.FLAG_NOT_TOUCHABLE
                    runCatching { wm.updateViewLayout(v, p) }
                    handler.postDelayed({
                        svc.fire(step) {
                            if (recording) {
                                p.flags = p.flags and LP.FLAG_NOT_TOUCHABLE.inv()
                                runCatching { wm.updateViewLayout(v, p) }
                            }
                        }
                    }, 60L)
                }
            }
            true
        }
    }
}
