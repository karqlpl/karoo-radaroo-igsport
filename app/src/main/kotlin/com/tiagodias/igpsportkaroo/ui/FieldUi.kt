package com.tiagodias.igpsportkaroo.ui

import com.tiagodias.igpsportkaroo.protocol.LightModes
import com.tiagodias.igpsportkaroo.protocol.LightState

/**
 * Pure view model of the ride fields: SOLID / FLASH / EFFECT / OFF (AUTO instead of EFFECT on a light that has
 * auto light but no effects, both when it has both) + a battery/run-time footer, one button per mode ([modes]), plus the compact field's one-cell status ([statusShort]) and each button's short texts.
 */
data class FieldUi(val buttons: List<Button>, val footer: String, val connected: Boolean, val statusShort: String, val modes: List<ModeButton>, val language: Language = Language.EN) {
    enum class Kind { SOLID, FLASH, EFFECT, AUTO, OFF }

    /** One mode's own button on the all-modes field. [label] may hold a line break; [shortLabel] is one line. */
    data class ModeButton(val mode: Int, val label: String, val shortLabel: String, val active: Boolean)

    /** [label] over [detail] on the regular fields; [shortLabel] + [shortDetail] on the compact one. */
    data class Button(
        val kind: Kind,
        val label: String,
        val detail: String,
        val active: Boolean,
        val available: Boolean,
        val shortLabel: String,
        val shortDetail: String,
    ) {
        /** "SOL HI" when that fits in [maxChars], else just the short label. */
        fun compactText(maxChars: Int): String {
            val full = if (shortDetail.isEmpty()) shortLabel else "$shortLabel $shortDetail"
            return if (full.length <= maxChars) full else shortLabel
        }
    }

    /** While the light is not connected, tapping the footer forces an immediate reconnect. */
    val reconnectable: Boolean get() = !connected

    /** The app page's status line: the active button ("SOLID · HIGH", "AUTO · HIGH", "OFF") or the search state. */
    val headline: String
        get() {
            if (!connected) return language.text("Searching for light…")
            val active = buttons.firstOrNull { it.active } ?: return language.text("Connected")
            return if (active.detail.isEmpty()) active.label else "${active.label} · ${active.detail}"
        }

    companion object {
        fun from(state: LightState, language: Language = Language.EN): FieldUi {
            val effects = !state.hasAutoLight || LightModes.effectLevels(state.declaredModes.keys.toList()).isNotEmpty()
            val buttons = listOfNotNull(
                solid(state),
                flash(state),
                if (effects) effect(state) else null,
                if (state.hasAutoLight) auto(state) else null,
                off(state),
            ).map { it.translated(language) }
            val battery = state.batteryPercent?.let { "$it%" }
            val footer = when {
                !state.connected -> language.text("Searching for light… tap to retry")
                state.poweredOff -> listOfNotNull(language.text("Light off"), battery).joinToString(SEPARATOR)
                else -> listOfNotNull(battery, state.remainingMinutes?.let { language.timeLeft(formatMinutes(it)) })
                    .joinToString(SEPARATOR).ifEmpty { language.text("Connected") }
            }
            // Compact status cell: battery while connected (the OFF button already shows "off"), a retry glyph otherwise.
            val statusShort = if (state.connected) battery ?: "--" else "↻"
            return FieldUi(buttons, footer, state.connected, statusShort, modes(state, language), language)
        }

        /** OFF comes last; at most [MAX_MODES] modes, so the grid always has room for it. */
        private fun modes(state: LightState, language: Language): List<ModeButton> =
            state.allModes.take(MAX_MODES).map { mode ->
                ModeButton(mode, twoLines(language.text(state.labelOf(mode))), language.text(state.shortLabelOf(mode)), manual(state) && state.mode == mode)
            } + ModeButton(LightModes.OFF, language.text("OFF"), language.text("OFF"), state.connected && state.poweredOff)

        /** "FLASH HI" on two lines, and WATERFALL split, so the text can be large on a narrow button. */
        private fun twoLines(label: String): String =
            when (label) {
                "WATERFALL" -> "WATER\nFALL"
                "WODOSPAD" -> "WODO-\nSPAD"
                else -> label.replaceFirst(' ', '\n')
            }

        private fun Button.translated(language: Language) = copy(
            label = language.text(label),
            detail = language.text(detail),
            shortLabel = language.text(shortLabel),
            shortDetail = language.text(shortDetail),
        )

        private const val MAX_MODES = 14

        fun formatMinutes(minutes: Int): String =
            if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

        private const val SEPARATOR = "  ·  "

        /** On, and in a manual mode: the light keeps reporting its remembered mode while off or on auto. */
        private fun manual(state: LightState) = state.connected && !state.poweredOff && !state.autoLightOn

        /**
         * Available when the light declares a level of the group, enabled or not ([LightState.steadyLevels]).
         * Unknown declared modes count as available: the tap then uses whatever is known by then.
         */
        private fun hasLevels(state: LightState, levels: (LightState) -> List<Int>) =
            state.declaredModes.isEmpty() || levels(state).isNotEmpty()

        private fun solid(state: LightState): Button {
            val level = state.steadyLevel
            return Button(
                kind = Kind.SOLID,
                label = "SOLID",
                detail = level?.let(state::labelOf).orEmpty(),
                active = manual(state) && state.isSteady(state.mode),
                available = hasLevels(state) { it.steadyLevels },
                shortLabel = "SOL",
                shortDetail = level?.let(state::shortLabelOf).orEmpty(),
            )
        }

        private fun flash(state: LightState): Button {
            val level = state.flashLevel?.let(state::shortLabelOf)
            return Button(
                kind = Kind.FLASH,
                label = "FLASH",
                detail = level.orEmpty(),
                active = manual(state) && state.isFlashing(state.mode),
                available = hasLevels(state) { it.flashLevels },
                shortLabel = "FLS",
                shortDetail = level?.removePrefix("FL ").orEmpty(),
            )
        }

        private fun effect(state: LightState): Button {
            val level = state.effectLevel
            return Button(
                kind = Kind.EFFECT,
                label = "EFFECT",
                detail = level?.let(state::labelOf).orEmpty(),
                active = manual(state) && state.mode?.let(LightModes::isEffect) == true,
                available = level != null,
                shortLabel = "EFF",
                shortDetail = level?.let(state::shortLabelOf).orEmpty(),
            )
        }

        /**
         * AUTO shows the mode auto light is running ("HIGH", "HI" compact) — nothing else but, when the light
         * looks like it dimmed itself, a "DIMMED" / "DIM" suffix ([LightState.autoDimmed], inferred from run-time
         * jumps). On-device testing found the light never reliably reports when it switches itself off in
         * daylight, so that isn't shown here. Blank while auto is off: its reports would be stale.
         */
        private fun auto(state: LightState): Button {
            val on = state.autoLightOn
            val mode = state.mode
            val label = mode?.let(state::labelOf)
            val shortLabel = mode?.let(state::shortLabelOf)
            return Button(
                kind = Kind.AUTO,
                label = "AUTO",
                detail = if (on) label?.let { if (state.autoDimmed) "$it DIMMED" else it }.orEmpty() else "",
                active = state.connected && !state.poweredOff && state.autoLightOn,
                available = state.hasAutoLight,
                shortLabel = "AUTO",
                shortDetail = if (on) shortLabel?.let { if (state.autoDimmed) "$it DIM" else it }.orEmpty() else "",
            )
        }

        private fun off(state: LightState) = Button(
            kind = Kind.OFF,
            label = "OFF",
            detail = "",
            active = state.connected && state.poweredOff,
            available = true,
            shortLabel = "OFF",
            shortDetail = "",
        )
    }
}
