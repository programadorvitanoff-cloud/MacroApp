package com.macro.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.macro.app.core.Engine
import com.macro.app.data.Macro
import com.macro.app.data.MacroRepository

class MacroViewModel(app: Application) : AndroidViewModel(app) {
    init { MacroRepository.init(app) }

    val macros = MacroRepository.macros
    val engine = Engine.state

    /** Desde la app esperamos 3 s para que alcances a abrir la app donde quieres usarla. */
    fun play(m: Macro) { Engine.service?.play(m.name, m.steps, m.repeat, m.defaultWaitMs, 3000L) }
    fun stop() { Engine.service?.stopPlayback() }
    fun loadToOverlay(m: Macro) { Engine.service?.loadIntoOverlay(m) }
    fun showOverlay() { Engine.service?.showOverlay() }
    fun hideOverlay() { Engine.service?.hideOverlay() }
    fun save(m: Macro) { MacroRepository.upsert(m) }
    fun delete(m: Macro) { MacroRepository.delete(m.id) }
}
