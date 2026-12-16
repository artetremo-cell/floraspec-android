// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.analyse

/**
 * Beschneiden: Stippvisite vorher und nachher vergleichen – fehlen wirklich Blätter, oder sind welche nur gelb/braun
 * geworden? Wie floraspec_kern/beschnitt.py (urteil), aber ohne Pixelvergleich: Handyfotos sind nie genau
 * deckungsgleich, darum zählen nur die Messwerte.
 */
object Beschnitt {
    const val NICHTS_PROZENT = 5.0      // weniger Rückgang = nichts Messbares (Handyfotos schwanken mehr als die feste Kamera)
    const val BRAUN_ANTEIL = 0.5        // ist so viel des fehlenden Grüns nachher gelb/braun: Verfärbung statt Schnitt
    const val MAX_FAKTOR = 3.0          // mehr als 2/3 auf einmal: eher ein Messfehler, nicht ausgleichen

    enum class Stufe { OK, NICHTS, VERFAERBT, UNSICHER }

    /**
     * rueckgang: Rückgang der Blattfläche in % (aus Wachstum.vergleichen, cm² oder Bildanteil);
     * gruenVorher/Nachher: grüne Fläche in % des Bildes; braunVorher/Nachher: gelbe + braune Fläche in % des Bildes.
     */
    fun urteil(rueckgang: Double, gruenVorher: Double, gruenNachher: Double, braunVorher: Double, braunNachher: Double,
               keinePflanze: Boolean = false): Stufe {
        // Nachher keine Pflanze im Bild oder mehr als 2/3 weg: eher ein misslungenes Foto als ein Schnitt
        if (keinePflanze || rueckgang > (1 - 1 / MAX_FAKTOR) * 100) return Stufe.UNSICHER
        if (rueckgang < NICHTS_PROZENT) return Stufe.NICHTS
        val weniger = gruenVorher - gruenNachher
        if (weniger > 0 && braunNachher - braunVorher >= BRAUN_ANTEIL * weniger) return Stufe.VERFAERBT
        return Stufe.OK
    }

    /** Ausgleich fürs Wachstum: Fläche vorher / nachher, nie unter 1 (dann wurde nichts Messbares abgeschnitten). */
    fun faktor(rueckgang: Double): Double =
        if (rueckgang <= 0.0) 1.0 else (1.0 / (1.0 - rueckgang.coerceAtMost(99.0) / 100.0)).coerceIn(1.0, MAX_FAKTOR)
}
