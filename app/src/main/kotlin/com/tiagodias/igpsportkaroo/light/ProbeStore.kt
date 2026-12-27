package com.tiagodias.igpsportkaroo.light

import android.content.SharedPreferences

/**
 * Requests beyond the ones known to work with every light. Each is first tried alone on a working connection; one
 * that is followed by a disconnect [MAX_STRIKES] times is not tried again, so it can't keep the light offline.
 */
enum class Probe {
    BATTERY, OLD_RUN_TIME, LARGER_PACKETS;

    companion object {
        const val MAX_STRIKES = 2
    }
}

/** How often each [Probe] was followed by a disconnect. A strike is saved before the try, so a crash counts too. */
interface ProbeStore {
    fun strikes(probe: Probe): Int
    fun setStrikes(probe: Probe, count: Int)

    class InMemory : ProbeStore {
        private val counts = mutableMapOf<Probe, Int>()
        override fun strikes(probe: Probe) = counts[probe] ?: 0
        override fun setStrikes(probe: Probe, count: Int) { counts[probe] = count }
    }

    class Saved(private val prefs: SharedPreferences, private val address: String) : ProbeStore {
        private fun key(probe: Probe) = "probe_${probe.name}_$address"
        override fun strikes(probe: Probe) = prefs.getInt(key(probe), 0)
        override fun setStrikes(probe: Probe, count: Int) { prefs.edit().putInt(key(probe), count).commit() }
    }
}
