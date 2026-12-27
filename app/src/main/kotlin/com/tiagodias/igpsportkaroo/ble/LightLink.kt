package com.tiagodias.igpsportkaroo.ble

import kotlinx.coroutines.flow.Flow

/** A connection to one light. Collecting [connect] opens (and keeps re-opening) the link; cancelling closes it. */
interface LightLink {
    fun connect(address: String): Flow<LinkEvent>

    /** Queues a whole frame; the link splits it into 20-byte writes. False when not connected. */
    fun send(frame: ByteArray): Boolean

    /** Reads the standard Bluetooth battery level, answered by [LinkEvent.Battery]; nothing on a light without it. */
    fun readBattery() = Unit

    /** Asks for larger packets: with the default 20 bytes, Android cuts off any longer notification. */
    fun requestLargerPackets() = Unit

    /** The latest connection events, oldest first, for diagnosis. */
    fun log(): List<String> = emptyList()
}

sealed interface LinkEvent {
    data object Connected : LinkEvent
    data object Disconnected : LinkEvent
    data class Battery(val percent: Int) : LinkEvent
    /** One raw notification from the light: a fragment of a frame, not necessarily a whole one. */
    class Fragment(val bytes: ByteArray) : LinkEvent
}
