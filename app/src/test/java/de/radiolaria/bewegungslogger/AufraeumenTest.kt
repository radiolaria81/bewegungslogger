package de.radiolaria.bewegungslogger

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AufraeumenTest {
    private val heute = LocalDate.of(2026, 12, 26)
    private fun alt(n: String) = Aufraeumen.istAlt(n, heute)

    @Test
    fun grenzeVierzehnTage() {
        assertTrue(alt("bewegung_2026-12-11_23+0100.jsonl"))
        assertFalse(alt("bewegung_2026-12-12_00+0100.jsonl"))   // genau 14 Tage: bleibt
        assertFalse(alt("bewegung_2026-12-26_01+0100.jsonl"))
    }

    @Test
    fun alleEigenenNamen() {
        assertTrue(alt("bewegung_2026-10-20_08+0200_teil-0815.jsonl"))
        assertTrue(alt("bewegung_2026-10-20_08+0200_teil-0815-2.jsonl"))
        assertTrue(alt("bewegung_2026-10-20_08+0200_teil-081530.jsonl"))
        assertTrue(alt("baro_roh_2026-10-22_1108.csv"))
    }

    @Test
    fun fremdeDateienBleiben() {
        assertFalse(alt("notizen_2020-01-01.jsonl"))
        assertFalse(alt("bewegung_2020-01-01.jsonl"))
        assertFalse(alt("bewegung_2020-01-01_08+0100.jsonl.bak"))
        assertFalse(alt("kopie bewegung_2020-01-01_08+0100.jsonl"))
        assertFalse(alt("bewegung_2020-13-45_08+0100.jsonl"))
        assertFalse(alt("foto.jpg"))
    }
}
