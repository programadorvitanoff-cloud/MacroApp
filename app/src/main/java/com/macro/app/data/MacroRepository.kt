package com.macro.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File

/** Guarda las macros en filesDir/macros.json y las expone como StateFlow. */
object MacroRepository {
    private val _macros = MutableStateFlow<List<Macro>>(emptyList())
    val macros: StateFlow<List<Macro>> = _macros
    private var file: File? = null

    @Synchronized
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, "macros.json")
        file = f
        _macros.value = runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { arr.getJSONObject(it).toMacro() }
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        val f = file ?: return
        runCatching { f.writeText(JSONArray(_macros.value.map { it.toJson() }).toString()) }
    }

    @Synchronized
    fun upsert(m: Macro) {
        val cur = _macros.value
        _macros.value = if (cur.any { it.id == m.id }) cur.map { if (it.id == m.id) m else it } else cur + m
        persist()
    }

    @Synchronized
    fun delete(id: String) {
        _macros.value = _macros.value.filter { it.id != id }
        persist()
    }
}
