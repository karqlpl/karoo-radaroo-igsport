package com.tiagodias.igpsportkaroo.protocol

/** Everything currently known about the light. Null = not reported yet. */
data class LightState(
    val connected: Boolean = false,
    /** Connected long enough for the light to have answered: what is still unknown now, it doesn't report. */
    val settled: Boolean = false,
    /** The light itself has listed its smart configs; otherwise [smartConfigs] holds only what we wrote. */
    val configsReported: Boolean = false,
    val mode: Int? = null,
    val batteryPercent: Int? = null,
    val remainingMinutes: Int? = null,
    val declaredModes: Map<Int, Boolean> = emptyMap(),
    /** True after we switched the light off: the light itself keeps reporting its remembered mode. */
    val poweredOff: Boolean = false,
    /** [SmartConfig] id to status, in the light's order. */
    val smartConfigs: Map<Int, Int> = emptyMap(),
    /** The 0x6B battery reading ([LightUpdate.auxBatteryPercent]); not shown. */
    val auxBatteryPercent: Int? = null,
    /** Auto light has switched the output off (daylight); the light still reports its mode as before. */
    val outputOff: Boolean = false,
    /** The last steady / flashing mode reported ([isSteady] / [isFlashing]), so SOLID / FLASH go back to it. */
    val lastSteadyMode: Int? = null,
    val lastFlashMode: Int? = null,
    /** The last animated effect reported, so EFFECT goes back to it. */
    val lastEffectMode: Int? = null,
    /** Last read from the light, or what we last wrote. */
    val brakeAlert: BrakeAlert? = null,
    /** Custom slot configs read from the light (sub 3), by mode. */
    val customModes: Map<Int, CustomModeConfig> = emptyMap(),
    /**
     * True while auto light looks like it dimmed itself (inferred from run-time jumps by [AutoDimTracker]).
     * Like [poweredOff], `apply()` must leave this untouched: it is owned and recomputed by the session.
     */
    val autoDimmed: Boolean = false,
    /**
     * True while the app has switched the light's auto sleep ([SmartConfig.AUTO_SLEEP]) off because we switched
     * the light off: asleep, moving it would wake it lit. Resumed when the light is on again. Like [poweredOff],
     * `apply()` must leave this untouched: it is owned by the session (and saved across restarts).
     */
    val autoSleepPaused: Boolean = false,
) {
    /** Modes that can be selected right now (enabled on the light), in the light's order. */
    val enabledModes: List<Int> get() = declaredModes.filterValues { it }.keys.toList()

    val autoLightOn: Boolean get() = smartConfigs[SmartConfig.AUTO_LIGHT] == SmartConfig.ON

    /**
     * The steady levels SOLID cycles: the enabled ones, else the declared ones even though disabled (selecting
     * a disabled mode enables it first), so a light that ships a group disabled still offers it. Once any level
     * of a group is enabled, the disabled ones are left alone.
     */
    val steadyLevels: List<Int> get() = selectable { LightModes.steadyLevels(it, customModes) }

    /** The flash levels FLASH cycles, chosen like [steadyLevels]. */
    val flashLevels: List<Int> get() = selectable { LightModes.flashLevels(it, customModes) }

    /**
     * The steady level SOLID goes to: the last one used while it is still steady, else the light's first. Null if
     * none is known.
     */
    val steadyLevel: Int? get() = lastSteadyMode?.takeIf { isSteady(it) } ?: steadyLevels.firstOrNull()

    /**
     * The flash level FLASH goes to: the last one used while it still blinks, else the light's first. Null if none
     * is known.
     */
    val flashLevel: Int? get() = lastFlashMode?.takeIf { isFlashing(it) } ?: flashLevels.firstOrNull()

    /**
     * The effects EFFECT cycles: every one the light declares, enabled or not (selecting one enables it), and on
     * a light without auto light (an SR mini) always the confirmed ones: its own list can lack them.
     */
    val effectLevels: List<Int>
        get() = LightModes.effectLevels(declaredModes.keys + if (hasAutoLight) emptyList() else LightModes.DEFAULT_EFFECTS)

    /** The effect EFFECT goes to: the last one used, else the first. */
    val effectLevel: Int? get() = lastEffectMode ?: effectLevels.firstOrNull()

    /** True when the light declares auto light; the SR mini doesn't. */
    val hasAutoLight: Boolean get() = SmartConfig.AUTO_LIGHT in smartConfigs

    /**
     * Every mode worth a button of its own: steady, flash, effects, then anything else the light declares.
     * Disabled ones are included (selecting one enables it), except custom slots: those only once enabled. An SR
     * mini's confirmed modes are always there, declared or not.
     */
    val allModes: List<Int>
        get() {
            val declared = declaredModes.filter { (mode, on) -> mode != LightModes.OFF && (on || mode !in CustomMode.SLOTS) }.keys.toList()
            // A slot the light doesn't declare but did send a config for.
            val extraSlots = customModes.keys - declaredModes.keys
            val modes = (declared + extraSlots + if (hasAutoLight) emptyList() else LightModes.SR_MINI).distinct()
            val ranked = LightModes.steadyLevels(modes, customModes) + LightModes.flashLevels(modes, customModes) + LightModes.effectLevels(modes)
            return ranked + (modes - ranked.toSet())
        }

    /** Whether [mode] is steady (SOLID), classifying a custom slot by its known config ([LightModes.isSteady]). */
    fun isSteady(mode: Int?): Boolean = mode != null && LightModes.isSteady(mode, customModes)

    /** Whether [mode] blinks (FLASH), classifying a custom slot by its known config ([LightModes.isFlashing]). */
    fun isFlashing(mode: Int?): Boolean = mode != null && LightModes.isFlashing(mode, customModes)

    fun labelOf(mode: Int): String = LightModes.label(mode, customModes)

    fun shortLabelOf(mode: Int): String = LightModes.shortLabel(mode, customModes)

    private fun selectable(levels: (List<Int>) -> List<Int>): List<Int> =
        levels(enabledModes).ifEmpty { levels(declaredModes.keys.toList()) }

    fun apply(update: LightUpdate): LightState {
        val newMode = update.mode
        // A config without its selected pattern's data says nothing about the slot: it counts as unknown.
        val customs = update.customMode?.let { if (it.known) customModes + (it.mode to it) else customModes - it.mode } ?: customModes
        // A new mode is classified as it arrives. So is the playing slot when its config arrives: it is read
        // after the mode on connect, and a pattern switch brings no mode report.
        val classify = newMode ?: mode?.takeIf { it == update.customMode?.mode }
        return copy(
            mode = newMode ?: mode,
            batteryPercent = update.batteryPercent ?: batteryPercent,
            remainingMinutes = update.remainingMinutes ?: remainingMinutes,
            declaredModes = update.declaredModes ?: declaredModes,
            smartConfigs = update.smartConfigs ?: smartConfigs,
            configsReported = configsReported || update.smartConfigs != null,
            auxBatteryPercent = update.auxBatteryPercent ?: auxBatteryPercent,
            outputOff = update.outputOff ?: outputOff,
            customModes = customs,
            brakeAlert = update.brakeAlert ?: brakeAlert,
            lastSteadyMode = classify?.takeIf { LightModes.isSteady(it, customs) } ?: lastSteadyMode,
            lastFlashMode = classify?.takeIf { LightModes.isFlashing(it, customs) } ?: lastFlashMode,
            lastEffectMode = newMode?.takeIf(LightModes::isEffect) ?: lastEffectMode,
        )
    }
}
