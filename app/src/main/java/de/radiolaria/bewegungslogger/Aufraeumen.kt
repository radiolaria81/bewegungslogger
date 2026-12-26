package de.radiolaria.bewegungslogger

import java.time.LocalDate

/**
 * Entscheidet, welche exportierten Dateien im Zielordner alt genug zum Löschen sind.
 * Nur Dateien mit genau den Namen, die diese App selbst vergibt; das Alter kommt aus dem Datum im Namen.
 * Reines Kotlin, keine Android-Abhängigkeit.
 */
object Aufraeumen {
    const val AUFBEWAHREN_TAGE = 14L

    private val EIGENE = Regex(
        """(?:bewegung_(\d{4}-\d{2}-\d{2})_\d{2}[+-]\d{4}(?:_teil-\d{4,6}(?:-\d+)?)?\.jsonl|baro_roh_(\d{4}-\d{2}-\d{2})_\d{4}\.csv)"""
    )

    /** true, wenn die Datei von dieser App stammt und älter als [AUFBEWAHREN_TAGE] Tage ist. */
    fun istAlt(name: String, heute: LocalDate): Boolean {
        val m = EIGENE.matchEntire(name) ?: return false
        val datum = runCatching { LocalDate.parse(m.groupValues[1].ifEmpty { m.groupValues[2] }) }.getOrNull() ?: return false
        return datum.isBefore(heute.minusDays(AUFBEWAHREN_TAGE))
    }
}
