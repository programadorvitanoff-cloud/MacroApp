package com.macro.app.core

import com.macro.app.service.MacroAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class LastClick(val label: String, val x: Int, val y: Int, val pkg: String, val time: Long)

data class EngineState(
    val serviceOn: Boolean = false,
    val overlayShown: Boolean = false,
    val recording: Boolean = false,
    val playing: Boolean = false,
    val playingName: String = "",
    val stepIndex: Int = -1,
    val draftCount: Int = 0,
    val last: LastClick? = null
)

/** Estado compartido entre la UI (Compose), el servicio y el overlay. */
object Engine {
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state

    @Volatile
    var service: MacroAccessibilityService? = null

    fun update(f: (EngineState) -> EngineState) { _state.update(f) }
}
