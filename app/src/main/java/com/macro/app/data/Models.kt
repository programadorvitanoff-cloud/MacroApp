package com.macro.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class StepType { TAP, LONG_PRESS, SWIPE }

/** waitMs = 0 -> usa la espera por defecto de la macro. */
data class Step(
    val type: StepType,
    val x: Int,
    val y: Int,
    val endX: Int = -1,
    val endY: Int = -1,
    val durMs: Long = 50L,
    val waitMs: Long = 0L
)

/** repeat = 0 -> infinito. */
data class Macro(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<Step>,
    val repeat: Int = 0,
    val defaultWaitMs: Long = 800L
)

fun Step.toJson(): JSONObject = JSONObject()
    .put("t", type.name).put("x", x).put("y", y)
    .put("ex", endX).put("ey", endY).put("d", durMs).put("w", waitMs)

fun JSONObject.toStep(): Step = Step(
    StepType.valueOf(getString("t")), getInt("x"), getInt("y"),
    getInt("ex"), getInt("ey"), getLong("d"), getLong("w")
)

fun Macro.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("rep", repeat).put("dw", defaultWaitMs)
    .put("steps", JSONArray(steps.map { it.toJson() }))

fun JSONObject.toMacro(): Macro {
    val arr = getJSONArray("steps")
    return Macro(
        getString("id"), getString("name"),
        (0 until arr.length()).map { arr.getJSONObject(it).toStep() },
        getInt("rep"), getLong("dw")
    )
}
