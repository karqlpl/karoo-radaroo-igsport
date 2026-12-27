package com.tiagodias.igpsportkaroo.protocol

/** The light's "smart" switches (sub 4): ids and their status values (as the VS1200S reports and accepts them). */
object SmartConfig {
    const val AUTO_LIGHT = 3
    const val AUTO_SLEEP = 4
    const val SYNC_OFF = 5
    const val TEAM_RIDE = 6
    const val RADAR = 7
    const val LUMEN_VARY = 9
    const val AUTO_LOW = 13
    const val AUTO_LOWBAT = 15
    const val RADAR_WARN = 21

    const val OFF = 0
    const val ON = 1
}
