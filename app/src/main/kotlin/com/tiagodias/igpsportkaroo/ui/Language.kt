package com.tiagodias.igpsportkaroo.ui

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * The app's language, chosen on the app page (the Karoo's own until then). Page texts come from the string
 * resources ([wrap]); the short labels on the fields are built in code, so [text] translates those.
 */
enum class Language(val code: String) {
    EN("en"), PL("pl");

    fun wrap(context: Context): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale(code)) })

    /** [english] in this language: as a whole when known, else word by word ("C1 FLASH", "MODE 33"). */
    fun text(english: String): String =
        if (this == EN) english else POLISH[english] ?: english.split(' ').joinToString(" ") { POLISH[it] ?: it }

    fun timeLeft(time: String): String = if (this == EN) "$time left" else "zostało $time"

    companion object {
        /** Set from the settings when the service or a page starts, and when the rider changes it. */
        @Volatile
        var current: Language = EN

        fun of(code: String?): Language? = entries.firstOrNull { it.code == code }

        fun system(): Language = of(Locale.getDefault().language) ?: EN

        private val POLISH = mapOf(
            "OFF" to "WYŁ.", "SOLID" to "STAŁE", "FLASH" to "BŁYSK", "EFFECT" to "EFEKT",
            "HIGH" to "MOCNE", "MID" to "ŚREDNIE", "LOW" to "SŁABE", "FLASH HI" to "BŁYSK MOCNY", "FLASH LO" to "BŁYSK SŁABY",
            "PULSE" to "PULS", "COMET" to "KOMETA", "WATERFALL" to "WODOSPAD", "PINWHEEL" to "WIATRAK", "ROTATION" to "OBRÓT",
            "LEFT" to "LEWO", "RIGHT" to "PRAWO", "CUSTOM" to "WŁASNY", "BREATH" to "PULS", "MODE" to "TRYB", "DIMMED" to "PRZYG.",
            "HI" to "MOC", "LO" to "SŁ", "FL" to "BŁ", "SOL" to "STA", "FLS" to "BŁY", "EFF" to "EFE",
            "COM" to "KOM", "WTR" to "WOD", "PIN" to "WIA", "ROT" to "OBR", "DIM" to "PRZ",
            "Searching for light…" to "Szukam lampki…",
            "Searching for light… tap to retry" to "Szukam lampki… dotknij, by ponowić",
            "Light off" to "Światło wyłączone", "Connected" to "Połączono",
            "Steady" to "Stałe", "Flash" to "Błysk", "Breath" to "Puls", "Main light" to "Światło główne",
            "Low beam" to "Światło mijania", "High beam" to "Światło drogowe", "Brightness" to "Jasność",
            "Cycle" to "Cykl", "Lighting time" to "Czas świecenia", "Light" to "Światło", "Pattern" to "Wzór",
        )
    }
}
