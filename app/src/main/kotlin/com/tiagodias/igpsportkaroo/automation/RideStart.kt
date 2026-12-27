package com.tiagodias.igpsportkaroo.automation

import com.tiagodias.igpsportkaroo.protocol.LightModes

/** What the light does when a ride starts. Stored as "none", "auto" or "mode:<n>" ([encode] / [decode]). */
sealed interface RideStart {
    data object None : RideStart
    data object Auto : RideStart
    data class Mode(val mode: Int) : RideStart

    fun encode(): String = when (this) {
        None -> NONE
        Auto -> AUTO
        is Mode -> MODE_PREFIX + mode
    }

    companion object {
        private const val NONE = "none"
        private const val AUTO = "auto"
        private const val MODE_PREFIX = "mode:"

        /** Anything unrecognised (including OFF or a non-positive mode) is [None]. */
        fun decode(value: String?): RideStart = when {
            value == AUTO -> Auto
            value != null && value.startsWith(MODE_PREFIX) ->
                value.removePrefix(MODE_PREFIX).toIntOrNull()?.takeIf { it > 0 }?.let(::Mode) ?: None
            else -> None
        }

        /** The app page's options: don't change, AUTO if the light [hasAuto], then [modes]' steady, flash and effect levels. */
        fun choices(modes: List<Int>, hasAuto: Boolean = true): List<RideStart> =
            listOfNotNull(None, if (hasAuto) Auto else null) +
                (LightModes.steadyLevels(modes) + LightModes.flashLevels(modes) + LightModes.effectLevels(modes)).map(::Mode)
    }
}
