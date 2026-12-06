// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.analyse

import kotlin.math.max
import kotlin.math.min

/**
 * Auswertung eines Handyfotos – dieselben Farbregeln wie floraspec_kern (PC-FloraSpec), angepasst an
 * freihändige Fotos: kein fester Messbereich, die Pflanze ist die größte grüne Fläche (Bildmitte zählt mehr).
 *
 * Reines Kotlin ohne Android, damit es in Unit-Tests läuft. Pixel als ARGB-IntArray.
 */
object Analyse {
    const val GRUEN_SCHWELLE = 0.06          // Excess-Green (2g-r-b)/(r+g+b), wie floraspec_kern
    const val ZELLE = 4                      // Raster für zusammenhängende Flächen (Pixel je Zelle)

    const val KEIN = 0
    const val PFLANZE = 1
    const val GELB = 2
    const val FLECK = 3

    fun gruen(r: Int, g: Int, b: Int): Boolean {
        val s = r + g + b
        return s > 60 && (2 * g - r - b) > GRUEN_SCHWELLE * s && g > r * 1.1
    }

    /** Gelb wie floraspec_kern: Rot ≈ Grün, kaum Blau, nicht zu dunkel; Erde/Holz/Karton zählen nicht. */
    fun gelb(r: Int, g: Int, b: Int): Boolean {
        val s = r + g + b
        return s > 240 && r * 0.8 < g && g <= r * 1.1 && b < 0.75 * min(r, g) && (r + g - 2 * b) > 0.3 * s
    }

    /** Braune, abgestorbene Stellen (nur innerhalb der Pflanze gezählt – daneben ist es meist Erde). */
    fun braun(r: Int, g: Int, b: Int): Boolean {
        val s = r + g + b
        return s in 120..480 && r > g && g > b && (r - b) > 0.18 * s && g < r * 0.85
    }

    /**
     * @param ausschluss Pixel, die nicht zur Pflanze zählen dürfen (z. B. der markierte Geldschein), oder null
     */
    fun auswerten(px: IntArray, w: Int, h: Int, ausschluss: ((Int, Int) -> Boolean)? = null): Befund {
        require(px.size == w * h)
        val gw = (w + ZELLE - 1) / ZELLE
        val gh = (h + ZELLE - 1) / ZELLE
        val istGruen = BooleanArray(w * h)
        val istGelb = BooleanArray(w * h)
        val gruenZelle = IntArray(gw * gh)
        val gelbZelle = IntArray(gw * gh)
        var hellSumme = 0L
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val c = px[i]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            hellSumme += r + g + b
            if (ausschluss != null && ausschluss(x, y)) continue
            val z = (y / ZELLE) * gw + x / ZELLE
            if (gruen(r, g, b)) { istGruen[i] = true; gruenZelle[z]++ } else if (gelb(r, g, b)) { istGelb[i] = true; gelbZelle[z]++ }
        }
        val mindest = max(1, ZELLE * ZELLE * 8 / 100)          // ≥ 8 % der Zelle (floraspec_kern: > 20/255)
        val grob = BooleanArray(gw * gh) { gruenZelle[it] >= mindest }
        val verbunden = dehnen(grob, gw, gh, 2)                   // Blätter einer Pflanze leicht verbinden
        val (label, groessen) = komponenten(verbunden, gw, gh)

        // Pflanze = größte Fläche; Flächen, die die Bildmitte berühren, zählen dreifach
        val mitte = BooleanArray(groessen.size)
        for (y in gh * 3 / 10 until gh * 7 / 10) for (x in gw * 3 / 10 until gw * 7 / 10) {
            val l = label[y * gw + x]
            if (l > 0) mitte[l - 1] = true
        }
        var beste = 0
        var besteWert = 0.0
        for (k in groessen.indices) {
            val wert = groessen[k] * (if (mitte[k]) 3.0 else 1.0)
            if (wert > besteWert) { besteWert = wert; beste = k + 1 }
        }
        val pflanzeZelle = BooleanArray(gw * gh) { beste > 0 && label[it] == beste && grob[it] }
        val pflanzeBereich = BooleanArray(gw * gh) { beste > 0 && label[it] == beste }

        // Gelb zählt nur, wenn es an der Pflanze hängt (vergilbte Blätter, nicht die Gelbtafel daneben)
        val gelbGrob = BooleanArray(gw * gh) { gelbZelle[it] >= mindest }
        val gelbDrin = fluten(BooleanArray(gw * gh) { pflanzeZelle[it] || gelbGrob[it] }.let { dehnen(it, gw, gh, 1) }, pflanzeZelle, gw, gh)

        // Flecken: braune Pixel in Löchern der Pflanze (von außen nicht erreichbar)
        val koerper = BooleanArray(gw * gh) { pflanzeBereich[it] || (gelbDrin[it] && gelbGrob[it]) }
        val innen = loecher(koerper, gw, gh)
        // Kern = Pflanzenbereich ohne Randzellen (Verbinden-Rand + angeschnittene Zellen: dort liegt Erde, kein Blatt)
        val kern = dehnen(BooleanArray(gw * gh) { !pflanzeBereich[it] }, gw, gh, 3).let { aussen -> BooleanArray(gw * gh) { !aussen[it] } }

        val maske = ByteArray(w * h)
        var nPflanze = 0
        var nGelb = 0
        var nFleck = 0
        var hueSumme = 0.0
        var satSumme = 0.0
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val z = (y / ZELLE) * gw + x / ZELLE
            val c = px[i]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            when {
                istGruen[i] && pflanzeBereich[z] -> {
                    maske[i] = PFLANZE.toByte(); nPflanze++
                    val (hue, sat) = farbton(r, g, b)
                    hueSumme += hue; satSumme += sat
                }
                istGelb[i] && gelbDrin[z] -> { maske[i] = GELB.toByte(); nGelb++ }
                (innen[z] || kern[z]) && !istGruen[i] && braun(r, g, b) &&
                    (ausschluss == null || !ausschluss(x, y)) -> { maske[i] = FLECK.toByte(); nFleck++ }
                else -> continue
            }
            if (x < minX) minX = x; if (y < minY) minY = y
            if (x > maxX) maxX = x; if (y > maxY) maxY = y
        }
        val gesamt = nPflanze + nGelb + nFleck
        return Befund(
            breite = w, hoehe = h,
            pflanzePixel = nPflanze + nGelb,                      // Blattfläche: grüne + gelbe Blätter
            anteilProzent = (nPflanze + nGelb) * 100.0 / (w * h),
            gelbProzent = if (gesamt > 0) nGelb * 100.0 / gesamt else 0.0,
            fleckenProzent = if (gesamt > 0) nFleck * 100.0 / gesamt else 0.0,
            farbton = if (nPflanze > 0) hueSumme / nPflanze else 0.0,
            saettigung = if (nPflanze > 0) satSumme / nPflanze else 0.0,
            helligkeit = hellSumme / (3.0 * w * h),
            schaerfe = schaerfe(px, w, h),
            rahmen = if (maxX >= 0) intArrayOf(minX, minY, maxX, maxY) else null,
            maske = maske,
        )
    }

    /** Farbton (Grad) und Sättigung (0..1) im HSV-Modell. */
    fun farbton(r: Int, g: Int, b: Int): Pair<Double, Double> {
        val mx = max(r, max(g, b)).toDouble()
        val mn = min(r, min(g, b)).toDouble()
        val d = mx - mn
        if (d == 0.0) return 0.0 to 0.0
        val hue = when (mx) {
            r.toDouble() -> 60.0 * (((g - b) / d) % 6.0)
            g.toDouble() -> 60.0 * ((b - r) / d + 2.0)
            else -> 60.0 * ((r - g) / d + 4.0)
        }.let { if (it < 0) it + 360.0 else it }
        return hue to (if (mx > 0) d / mx else 0.0)
    }

    /** Bildschärfe: Varianz des Laplace-Filters auf Graustufen (jedes 2. Pixel, reicht völlig). */
    fun schaerfe(px: IntArray, w: Int, h: Int): Double {
        if (w < 3 || h < 3) return 0.0
        fun grau(x: Int, y: Int): Int {
            val c = px[y * w + x]
            return (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10
        }
        var summe = 0.0
        var quadrate = 0.0
        var n = 0
        var y = 1
        while (y < h - 1) {
            var x = 1
            while (x < w - 1) {
                val l = (4 * grau(x, y) - grau(x - 1, y) - grau(x + 1, y) - grau(x, y - 1) - grau(x, y + 1)).toDouble()
                summe += l; quadrate += l * l; n++
                x += 2
            }
            y += 2
        }
        val mittel = summe / n
        return quadrate / n - mittel * mittel
    }

    fun dehnen(m: BooleanArray, w: Int, h: Int, radius: Int): BooleanArray {
        // erst waagerecht, dann senkrecht (quadratischer Max-Filter wie Pillow MaxFilter(2r+1))
        val a = BooleanArray(m.size)
        for (y in 0 until h) for (x in 0 until w) {
            if (!m[y * w + x]) continue
            for (xx in max(0, x - radius)..min(w - 1, x + radius)) a[y * w + xx] = true
        }
        val b = BooleanArray(m.size)
        for (y in 0 until h) for (x in 0 until w) {
            if (!a[y * w + x]) continue
            for (yy in max(0, y - radius)..min(h - 1, y + radius)) b[yy * w + x] = true
        }
        return b
    }

    /** 4er-Nachbarschaft → (Label je Zelle ab 1, Größe je Label). */
    fun komponenten(m: BooleanArray, w: Int, h: Int): Pair<IntArray, IntArray> {
        val label = IntArray(m.size)
        val groessen = ArrayList<Int>()
        val stapel = IntArray(m.size)
        for (start in m.indices) {
            if (!m[start] || label[start] != 0) continue
            val nr = groessen.size + 1
            var oben = 0
            stapel[oben++] = start
            label[start] = nr
            var n = 0
            while (oben > 0) {
                val i = stapel[--oben]
                n++
                val x = i % w
                val y = i / w
                if (x > 0 && m[i - 1] && label[i - 1] == 0) { label[i - 1] = nr; stapel[oben++] = i - 1 }
                if (x < w - 1 && m[i + 1] && label[i + 1] == 0) { label[i + 1] = nr; stapel[oben++] = i + 1 }
                if (y > 0 && m[i - w] && label[i - w] == 0) { label[i - w] = nr; stapel[oben++] = i - w }
                if (y < h - 1 && m[i + w] && label[i + w] == 0) { label[i + w] = nr; stapel[oben++] = i + w }
            }
            groessen.add(n)
        }
        return label to groessen.toIntArray()
    }

    /** Alle Zellen von erlaubt, die von einer Saat-Zelle aus erreichbar sind. */
    fun fluten(erlaubt: BooleanArray, saat: BooleanArray, w: Int, h: Int): BooleanArray {
        val drin = BooleanArray(erlaubt.size)
        val stapel = IntArray(erlaubt.size)
        var oben = 0
        for (i in saat.indices) if (saat[i] && erlaubt[i]) { drin[i] = true; stapel[oben++] = i }
        while (oben > 0) {
            val i = stapel[--oben]
            val x = i % w
            val y = i / w
            for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1,
                if (y > 0) i - w else -1, if (y < h - 1) i + w else -1)) {
                if (j >= 0 && erlaubt[j] && !drin[j]) { drin[j] = true; stapel[oben++] = j }
            }
        }
        return drin
    }

    /** Zellen, die nicht zum Körper gehören und vom Bildrand aus nicht erreichbar sind. */
    fun loecher(koerper: BooleanArray, w: Int, h: Int): BooleanArray {
        val frei = BooleanArray(koerper.size) { !koerper[it] }
        val rand = BooleanArray(koerper.size)
        for (x in 0 until w) { rand[x] = true; rand[(h - 1) * w + x] = true }
        for (y in 0 until h) { rand[y * w] = true; rand[y * w + w - 1] = true }
        val aussen = fluten(frei, rand, w, h)
        return BooleanArray(koerper.size) { frei[it] && !aussen[it] }
    }

    /** Einschätzung aus den Messwerten – bewusst vorsichtig formuliert („wirkt“, „Verdacht“). */
    fun hinweise(b: Befund, lux: Float?): List<Hinweis> {
        val liste = ArrayList<Hinweis>()
        if (b.anteilProzent < 1.0) {
            liste += Hinweis.KEINE_PFLANZE
            return liste
        }
        if (b.schaerfe < 25.0) liste += Hinweis.UNSCHARF
        if (b.helligkeit < 45.0) liste += Hinweis.FOTO_DUNKEL
        if (b.anteilProzent < 4.0) liste += Hinweis.PFLANZE_KLEIN
        when {
            b.gelbProzent >= 10.0 -> liste += Hinweis.GELB_DEUTLICH
            b.gelbProzent >= 3.0 -> liste += Hinweis.GELB_LEICHT
        }
        if (b.fleckenProzent >= 4.0) liste += Hinweis.FLECKEN
        if (b.saettigung in 0.0..0.22) liste += Hinweis.BLASS
        else if (b.farbton in 1.0..72.0) liste += Hinweis.GELBGRUEN
        if (lux != null) {
            when {
                lux < 200f -> liste += Hinweis.LICHT_WENIG
                lux < 1000f -> liste += Hinweis.LICHT_SCHATTIG
            }
        }
        if (liste.none { it.ernst >= 1 }) liste.add(0, Hinweis.WIRKT_GESUND)
        return liste
    }

    /** Gesamturteil 0 = wirkt gesund, 1 = kleine Auffälligkeiten, 2 = braucht Aufmerksamkeit, -1 = keine Pflanze. */
    fun urteil(h: List<Hinweis>): Int = when {
        Hinweis.KEINE_PFLANZE in h -> -1
        h.any { it.ernst >= 2 } -> 2
        h.any { it.ernst == 1 } -> 1
        else -> 0
    }
}

/** ernst: 0 = Info, 1 = leichte Auffälligkeit, 2 = deutliche Auffälligkeit; Fototipps zählen als Info. */
enum class Hinweis(val ernst: Int) {
    WIRKT_GESUND(0), KEINE_PFLANZE(0), UNSCHARF(0), FOTO_DUNKEL(0), PFLANZE_KLEIN(0),
    GELB_LEICHT(1), GELB_DEUTLICH(2), FLECKEN(2), BLASS(1), GELBGRUEN(1),
    LICHT_WENIG(1), LICHT_SCHATTIG(0),
}

class Befund(
    val breite: Int,
    val hoehe: Int,
    val pflanzePixel: Int,
    val anteilProzent: Double,
    val gelbProzent: Double,
    val fleckenProzent: Double,
    val farbton: Double,
    val saettigung: Double,
    val helligkeit: Double,
    val schaerfe: Double,
    val rahmen: IntArray?,
    val maske: ByteArray,
)
