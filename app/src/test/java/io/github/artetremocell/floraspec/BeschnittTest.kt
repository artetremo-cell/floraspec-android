// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec

import io.github.artetremocell.floraspec.analyse.Beschnitt
import io.github.artetremocell.floraspec.analyse.Wachstum
import io.github.artetremocell.floraspec.daten.BeschnittInfo
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Speicher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BeschnittTest {
    @Test fun urteil() {
        assertEquals(Beschnitt.Stufe.OK, Beschnitt.urteil(30.0, 20.0, 14.0, 0.5, 0.5))
        assertEquals(Beschnitt.Stufe.NICHTS, Beschnitt.urteil(3.0, 20.0, 19.4, 0.5, 0.5))
        assertEquals(Beschnitt.Stufe.VERFAERBT, Beschnitt.urteil(20.0, 20.0, 16.0, 0.5, 3.0))
        assertEquals(Beschnitt.Stufe.UNSICHER, Beschnitt.urteil(98.5, 21.0, 0.3, 0.2, 0.0))
        assertEquals(Beschnitt.Stufe.UNSICHER, Beschnitt.urteil(30.0, 20.0, 14.0, 0.5, 0.5, keinePflanze = true))
    }

    @Test fun faktor() {
        assertEquals(1.0, Beschnitt.faktor(-5.0), 1e-9)
        assertEquals(1.25, Beschnitt.faktor(20.0), 1e-9)
        assertEquals(Beschnitt.MAX_FAKTOR, Beschnitt.faktor(90.0), 1e-9)
    }

    @Test fun wachstumMitAusgleich() {
        val v = Wachstum.vergleichen(listOf(Wachstum.Messung("oben", null, 20.0)), listOf(Wachstum.Messung("oben", null, 16.5)), 2.0, 1.25)!!
        assertEquals(3.125, v.prozent, 1e-9)          // 16,5 × 1,25 = 20,625 → +3,125 % statt −17,5 %
        assertEquals(1.25, v.ausgleich, 1e-9)
    }

    @Test fun speichernUndAusgleich() {
        val b1 = Besuch(1000, emptyList(), null, emptyList(), 0)
        val b2 = Besuch(2000, emptyList(), null, emptyList(), 0, beschnitt = BeschnittInfo(1000, "OK", 20.0, 1.25))
        val b3 = Besuch(3000, emptyList(), null, emptyList(), 0, beschnitt = BeschnittInfo(2000, "OK", 20.0, 1.25, true))
        val p = Pflanze("p1", "Test", 0, null, besuche = listOf(b1, b2, b3), beschnittVorher = 3000)
        val zurueck = Speicher.ausJson(Speicher.alsJson(p))
        assertEquals(p, zurueck)
        assertEquals(1.5625, zurueck.ausgleich(1000, 3000), 1e-9)
        assertEquals(1.25, zurueck.ausgleich(2000, 3000), 1e-9)
        assertEquals(1.0, zurueck.ausgleich(3000, 3000), 1e-9)
        // ältere Daten ohne die neuen Felder
        val alt = Speicher.alsJson(p.copy(beschnittVorher = null)).apply { remove("beschnitt_vorher") }
        assertNull(Speicher.ausJson(alt).beschnittVorher)
    }

    @Test fun loeschenBehaeltAusgleich() {
        val b1 = Besuch(1000, emptyList(), null, emptyList(), 0)
        val b2 = Besuch(2000, emptyList(), null, emptyList(), 0, beschnitt = BeschnittInfo(1000, "OK", 20.0, 1.25))
        val b3 = Besuch(3000, emptyList(), null, emptyList(), 0)
        val b4 = b3.copy(beschnitt = BeschnittInfo(2000, "OK", 50.0, 2.0))
        val p = Pflanze("p1", "Test", 0, null, besuche = listOf(b1, b2, b3))
        assertEquals(1.25, p.ohneBesuch(2000).ausgleich(1000, 3000), 1e-9)
        assertEquals(2.5, p.copy(besuche = listOf(b1, b2, b4)).ohneBesuch(2000).ausgleich(1000, 3000), 1e-9)
        // kein Foto danach: „nachher“ fehlt wieder
        assertEquals(1000L, p.copy(besuche = listOf(b1, b2)).ohneBesuch(2000).beschnittVorher)
        assertNull(p.copy(besuche = listOf(b2)).ohneBesuch(2000).beschnittVorher)
        assertEquals(listOf(b2, b3), p.ohneBesuch(1000).besuche)
    }
}
