package com.macro.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import com.macro.app.core.Engine
import com.macro.app.core.EngineState
import com.macro.app.core.LastClick
import com.macro.app.data.Macro
import com.macro.app.data.MacroRepository
import com.macro.app.data.Step
import com.macro.app.data.StepType
import com.macro.app.overlay.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class MacroAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var overlay: OverlayController? = null
    private var playJob: Job? = null

    override fun onServiceConnected() {
        Engine.service = this
        MacroRepository.init(this)
        overlay = OverlayController(this)
        Engine.update { it.copy(serviceOn = true) }
        scope.launch {
            Engine.state.map { it.last }.filterNotNull().distinctUntilChanged()
                .collect { overlay?.say("👆 ${it.label}\n(${it.x}, ${it.y})") }
        }
        scope.launch {
            Engine.state.map { it.playing }.distinctUntilChanged()
                .collect { overlay?.setPlayingUi(it) }
        }
        overlay?.show()
    }

    /** "Escaneo" en tiempo real: cada click en cualquier app deja su elemento y coordenadas. */
    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            e.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED
        ) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        val n = e.source ?: return
        val r = Rect()
        n.getBoundsInScreen(r)
        val label = (n.text ?: n.contentDescription ?: n.viewIdResourceName ?: n.className)
            ?.toString()?.take(40) ?: "?"
        Engine.update { it.copy(last = LastClick(label, r.centerX(), r.centerY(), pkg, System.currentTimeMillis())) }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        stopPlayback()
        overlay?.destroy()
        overlay = null
        Engine.service = null
        Engine.update { EngineState() }
        scope.cancel()
        return super.onUnbind(intent)
    }

    // ---- API para la UI y el overlay ----
    fun showOverlay() { overlay?.show() }
    fun hideOverlay() { overlay?.hide() }
    fun loadIntoOverlay(m: Macro) { overlay?.show(); overlay?.load(m) }

    suspend fun perform(step: Step) = suspendCancellableCoroutine<Unit> { cont ->
        val path = Path().apply {
            moveTo(step.x.toFloat(), step.y.toFloat())
            if (step.type == StepType.SWIPE) lineTo(step.endX.toFloat(), step.endY.toFloat())
        }
        val dur = when (step.type) {
            StepType.TAP -> 50L
            StepType.LONG_PRESS -> step.durMs.coerceAtLeast(500L)
            StepType.SWIPE -> step.durMs.coerceIn(100L, 5000L)
        }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, dur))
            .build()
        val ok = dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(Unit)
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(Unit)
            }
        }, null)
        if (!ok && cont.isActive) cont.resume(Unit)
    }

    /** Ejecuta un gesto suelto (lo usa la grabación para "dejar pasar" tu toque). */
    fun fire(step: Step, onDone: () -> Unit = {}) {
        scope.launch { perform(step); onDone() }
    }

    fun play(name: String, steps: List<Step>, repeat: Int, defaultWait: Long, startDelayMs: Long = 0L) {
        if (steps.isEmpty() || Engine.state.value.playing) return
        overlay?.setRecording(false)
        playJob = scope.launch {
            Engine.update { it.copy(playing = true, playingName = name, stepIndex = -1) }
            overlay?.setLocked(true)
            try {
                if (startDelayMs > 0) delay(startDelayMs)
                var round = 0
                while (isActive && (repeat == 0 || round < repeat)) {
                    for ((i, s) in steps.withIndex()) {
                        delay(if (s.waitMs > 0) s.waitMs else defaultWait)
                        Engine.update { it.copy(stepIndex = i) }
                        overlay?.highlight(i)
                        perform(s)
                    }
                    round++
                }
            } finally {
                overlay?.setLocked(false)
                overlay?.highlight(-1)
                Engine.update { it.copy(playing = false, playingName = "", stepIndex = -1) }
            }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
    }
}
