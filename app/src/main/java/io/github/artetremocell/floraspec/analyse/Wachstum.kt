// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.analyse

import kotlin.math.pow

/**
 * Wachstum der Blattfläche zwischen zwei Stippvisiten.
 *
 * Mit Referenz in beiden Besuchen: echte cm² (Abstand egal). Ohne: Anteil der Pflanze am Bild – stimmt nur,
 * wenn aus gleichem Abstand fotografiert wurde (dafür gibt es das Geisterbild), daher „grob“.
 * Bei mehreren Winkeln zählen nur Winkel, die in beiden Besuchen fotografiert wurden.
 */
object Wachstum {

    /** Messwert eines Fotos: Winkel + Blattfläche in cm² (oder null) + Anteil am Bild in %. */
    data class Messung(val winkel: String, val cm2: Double?, val anteil: Double)

    data class Vergleich(
        val vorherWert: Double,
        val jetztWert: Double,
        val inCm2: Boolean,
        val prozent: Double,        // Veränderung gesamt in %
        val proTag: Double?,        // Ø je Tag in % (Zinseszins), null bei < 1 Tag Abstand
        val tage: Double,
        val winkel: Int,            // wie viele Winkel verglichen wurden
        val ausgleich: Double = 1.0, // Beschnitt-Ausgleich, mit dem jetztWert multipliziert wurde
    )

    /** ausgleich: Produkt der Beschnitt-Faktoren dazwischen – das Wachstum rechnet, als wäre nichts abgeschnitten
     *  worden (der Beschnitt zählt nicht als Schrumpfen). jetztWert enthält den Ausgleich. */
    fun vergleichen(vorher: List<Messung>, jetzt: List<Messung>, tage: Double, ausgleich: Double = 1.0): Vergleich? {
        val gemeinsam = jetzt.map { it.winkel }.filter { w -> vorher.any { it.winkel == w } }.distinct()
        if (gemeinsam.isEmpty()) return null
        fun mittel(l: List<Messung>, cm: Boolean) = gemeinsam.map { w ->
            l.filter { it.winkel == w }.map { if (cm) it.cm2!! else it.anteil }.average()
        }.average()
        val cm = gemeinsam.all { w -> vorher.any { it.winkel == w && it.cm2 != null } && jetzt.any { it.winkel == w && it.cm2 != null } }
        val a = mittel(vorher.filter { !cm || it.cm2 != null }, cm)
        val b = mittel(jetzt.filter { !cm || it.cm2 != null }, cm) * ausgleich
        if (a <= 0.0) return null
        val q = b / a
        return Vergleich(a, b, cm, (q - 1) * 100, if (tage >= 1.0) (q.pow(1.0 / tage) - 1) * 100 else null, tage, gemeinsam.size, ausgleich)
    }
}
