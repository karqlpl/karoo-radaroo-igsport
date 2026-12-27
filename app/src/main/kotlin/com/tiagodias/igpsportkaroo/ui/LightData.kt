package com.tiagodias.igpsportkaroo.ui

import com.tiagodias.igpsportkaroo.protocol.LightState

/** The "Light data" text on the app page: what the light declares, then its last frame of each kind. */
object LightData {
    fun describe(state: LightState, frames: Map<String, String>, received: String = "", log: List<String> = emptyList()): String = buildString {
        log.forEach { appendLine(it) }
        if (log.isNotEmpty()) appendLine()
        appendLine("received: ${received.ifEmpty { "?" }}")
        appendLine("battery: ${state.batteryPercent ?: "?"} %, time left: ${state.remainingMinutes ?: "?"} min")
        appendLine("modes: " + list(state.declaredModes.map { (mode, on) -> "$mode${if (on) "" else " (off)"}" }))
        appendLine("playing: ${state.mode ?: "?"}")
        appendLine("features: " + list(state.smartConfigs.map { (id, status) -> "$id=$status" }))
        appendLine("custom: " + list(state.customModes.keys.map { it.toString() }))
        appendLine("brake: ${state.brakeAlert ?: "?"}")
        frames.forEach { (kind, hex) -> append("\n$kind\n$hex\n") }
    }.trimEnd()

    private fun list(items: List<String>) = items.joinToString(", ").ifEmpty { "none reported" }
}
