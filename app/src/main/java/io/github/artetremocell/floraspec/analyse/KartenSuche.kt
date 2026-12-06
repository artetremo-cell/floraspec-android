// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.analyse

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Findet die FloraSpec-Referenzkarte im Foto: schwarzer Rahmen (5 × 5 cm, 1 cm breit), darin weißes Feld,
 * in der Mitte ein schwarzes Quadrat (1 × 1 cm). Liefert die 4 äußeren Ecken als Vorschlag für die Markierung
 * (der Nutzer bestätigt sie) – oder null, wenn nichts Passendes zu sehen ist.
 */
object KartenSuche {

    fun suchen(px: IntArray, w: Int, h: Int): ReferenzMarke? {
        val grau = IntArray(w * h) { i ->
            val c = px[i]
            (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10
        }
        // Schwellen relativ zur Bildhelligkeit: gedrucktes Schwarz ist deutlich dunkler als Erde im selben Licht
        val sortiert = grau.copyOf().also { it.sort() }
        val median = sortiert[sortiert.size / 2]
        val dunkelBis = minOf(70, maxOf(25, median * 45 / 100))
        val dunkel = BooleanArray(w * h) { grau[it] <= dunkelBis }

        val label = IntArray(w * h)
        val stapel = IntArray(w * h)
        var nr = 0
        var beste: ReferenzMarke? = null
        var besteGuete = 0.0
        val mindestPixel = maxOf(200, w * h / 4000)
        for (start in 0 until w * h) {
            if (!dunkel[start] || label[start] != 0) continue
            nr++
            var oben = 0
            stapel[oben++] = start
            label[start] = nr
            var n = 0
            var sx = 0L; var sy = 0L
            var minX = w; var minY = h; var maxX = 0; var maxY = 0
            // für die Ecken: Extrempunkte entlang der Diagonalen und Achsen
            val extrem = IntArray(8) { start }
            while (oben > 0) {
                val i = stapel[--oben]
                val x = i % w; val y = i / w
                n++; sx += x; sy += y
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1,
                    if (y > 0) i - w else -1, if (y < h - 1) i + w else -1)) {
                    if (j >= 0 && dunkel[j] && label[j] == 0) { label[j] = nr; stapel[oben++] = j }
                }
            }
            if (n < mindestPixel) continue
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (bw < 20 || bh < 20 || bw > w * 0.8 || bh > h * 0.8) continue
            val seiten = bw.toDouble() / bh
            if (seiten < 0.4 || seiten > 2.5) continue
            val fuellung = n.toDouble() / (bw * bh)
            if (fuellung < 0.25 || fuellung > 0.9) continue

            val ecken = ecken(label, nr, w, minX, minY, maxX, maxY) ?: continue
            val guete = musterGuete(grau, dunkel, label, nr, w, h, ecken, dunkelBis)
            if (guete > besteGuete) {
                besteGuete = guete
                beste = ReferenzMarke(ReferenzArt.KARTE, ecken.map { (x, y) -> (x + 0.5) / w to (y + 0.5) / h })
            }
        }
        return if (besteGuete >= 0.75) beste else null
    }

    /** 4 Ecken eines Vierecks: weitester Punkt, dann der weiteste davon, dann die beiden weitesten von der Diagonale. */
    private fun ecken(label: IntArray, nr: Int, w: Int, x0: Int, y0: Int, x1: Int, y1: Int): List<Pair<Int, Int>>? {
        val punkte = ArrayList<Pair<Int, Int>>()
        // nur Randpixel genügen (schneller): erster/letzter Pixel je Zeile und Spalte
        for (y in y0..y1) {
            var a = -1; var b = -1
            for (x in x0..x1) if (label[y * w + x] == nr) { if (a < 0) a = x; b = x }
            if (a >= 0) { punkte += a to y; punkte += b to y }
        }
        if (punkte.size < 8) return null
        val cx = punkte.sumOf { it.first }.toDouble() / punkte.size
        val cy = punkte.sumOf { it.second }.toDouble() / punkte.size
        val p1 = punkte.maxBy { hypot(it.first - cx, it.second - cy) }
        val p3 = punkte.maxBy { hypot((it.first - p1.first).toDouble(), (it.second - p1.second).toDouble()) }
        fun seite(p: Pair<Int, Int>) =
            ((p3.first - p1.first).toDouble() * (p.second - p1.second) - (p3.second - p1.second).toDouble() * (p.first - p1.first))
        val p2 = punkte.maxBy { seite(it) }
        val p4 = punkte.minBy { seite(it) }
        if (seite(p2) <= 0 || seite(p4) >= 0) return null
        // im Uhrzeigersinn ordnen (um den Mittelpunkt)
        return listOf(p1, p2, p3, p4).sortedBy { kotlin.math.atan2(it.second - cy, it.first - cx) }
    }

    /**
     * Prüft das Kartenmuster über die Ecken (perspektivisch grob über bilineare Interpolation):
     * Rahmen dunkel, Ring innen hell, Mitte dunkel. 1.0 = alles passt.
     */
    private fun musterGuete(grau: IntArray, dunkel: BooleanArray, label: IntArray, nr: Int, w: Int, h: Int,
                            e: List<Pair<Int, Int>>, dunkelBis: Int): Double {
        fun punkt(u: Double, v: Double): Int? {
            // u, v in 0..1 über das Viereck e0-e1-e2-e3
            val x = (1 - u) * (1 - v) * e[0].first + u * (1 - v) * e[1].first + u * v * e[2].first + (1 - u) * v * e[3].first
            val y = (1 - u) * (1 - v) * e[0].second + u * (1 - v) * e[1].second + u * v * e[2].second + (1 - u) * v * e[3].second
            val xi = x.toInt(); val yi = y.toInt()
            return if (xi in 0 until w && yi in 0 until h) yi * w + xi else null
        }
        var ok = 0
        var gesamt = 0
        // Rahmen: 0,1 (in Kartenmaß: 0..1 cm von 5) → dunkel und zur Komponente gehörig
        for (t in listOf(0.2, 0.5, 0.8)) for ((u, v) in listOf(0.1 to t, 0.9 to t, t to 0.1, t to 0.9)) {
            val i = punkt(u, v) ?: return 0.0
            gesamt++; if (label[i] == nr) ok++
        }
        // weißer Ring: 0,3 (zwischen 1 und 2 cm) → hell
        val hellAb = dunkelBis + 50
        for ((u, v) in listOf(0.3 to 0.3, 0.7 to 0.3, 0.3 to 0.7, 0.7 to 0.7, 0.5 to 0.3, 0.5 to 0.7, 0.3 to 0.5, 0.7 to 0.5)) {
            val i = punkt(u, v) ?: return 0.0
            gesamt++; if (grau[i] >= hellAb) ok++
        }
        // Mitte dunkel, aber eigenes Teil (nicht mit dem Rahmen verbunden)
        val m = punkt(0.5, 0.5) ?: return 0.0
        gesamt += 2
        if (dunkel[m]) ok++
        if (label[m] != nr) ok++
        // Seiten etwa gleich lang (Quadrat, leicht schräg erlaubt)
        val s = (0..3).map { hypot((e[it].first - e[(it + 1) % 4].first).toDouble(), (e[it].second - e[(it + 1) % 4].second).toDouble()) }
        val verhaeltnis = s.min() / s.max()
        gesamt++; if (verhaeltnis > 0.55) ok++
        return ok.toDouble() / gesamt * (if (abs(verhaeltnis) < 0.3) 0.5 else 1.0)
    }
}
