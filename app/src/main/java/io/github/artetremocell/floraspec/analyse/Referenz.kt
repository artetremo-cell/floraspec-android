// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.analyse

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Gegenstände bekannter Größe, mit denen die App Pixel in cm² umrechnet.
 * rund = Münze (Kreis, Durchmesser breiteMm), sonst Rechteck breiteMm × hoeheMm.
 */
enum class ReferenzArt(val schluessel: String, val breiteMm: Double, val hoeheMm: Double, val rund: Boolean) {
    KARTE("karte", 50.0, 50.0, false),              // FloraSpec-Referenzkarte: schwarzes Quadrat 5 × 5 cm
    BANKKARTE("bankkarte", 85.60, 53.98, false),    // EC-/Kredit-/Ausweiskarte (ISO/IEC 7810 ID-1)
    EURO_1("euro1", 23.25, 23.25, true),
    EURO_2("euro2", 25.75, 25.75, true),
    CENT_50("cent50", 24.25, 24.25, true),
    SCHEIN_5("schein5", 120.0, 62.0, false),
    SCHEIN_10("schein10", 127.0, 67.0, false),
    SCHEIN_20("schein20", 133.0, 72.0, false);

    /** Fläche in cm². */
    val flaecheCm2: Double get() = if (rund) PI * (breiteMm / 20.0) * (breiteMm / 20.0) else breiteMm * hoeheMm / 100.0

    companion object {
        fun von(schluessel: String?): ReferenzArt? = entries.firstOrNull { it.schluessel == schluessel }
    }
}

/**
 * Markierung der Referenz auf dem Foto, Koordinaten als Anteil des Bildes (0..1), damit sie zu jeder
 * Bildgröße passt. Rechteck: 4 Ecken im Umlauf (schräg fotografiert = Viereck). Münze: Mittelpunkt + Radius
 * (Radius als Anteil der Bildbreite).
 */
data class ReferenzMarke(val art: ReferenzArt, val punkte: List<Pair<Double, Double>>, val radius: Double = 0.0) {

    /** Fläche der Markierung in Pixeln eines Bildes w × h. */
    fun flaechePx(w: Int, h: Int): Double = if (art.rund) {
        val r = radius * w
        PI * r * r
    } else {
        var summe = 0.0                               // Gaußsche Trapezformel
        for (i in punkte.indices) {
            val (x1, y1) = punkte[i]
            val (x2, y2) = punkte[(i + 1) % punkte.size]
            summe += x1 * w * (y2 * h) - x2 * w * (y1 * h)
        }
        abs(summe) / 2.0
    }

    /** Pixel je cm² – null, wenn die Markierung zu klein (= vermutlich falsch) ist. */
    fun pixelJeCm2(w: Int, h: Int): Double? {
        val f = flaechePx(w, h)
        return if (f < 100.0) null else f / art.flaecheCm2
    }

    /** Liegt Bildpunkt (x, y) eines w × h-Bildes in der Markierung? (Referenz nicht als Pflanze zählen) */
    fun enthaelt(x: Int, y: Int, w: Int, h: Int): Boolean {
        val px = (x + 0.5) / w
        val py = (y + 0.5) / h
        if (art.rund) {
            val (mx, my) = punkte[0]
            return hypot((px - mx) * w, (py - my) * h) <= radius * w * 1.08   // etwas Rand: Schatten/Glanz
        }
        var drin = false                               // Strahl-Methode
        var j = punkte.size - 1
        for (i in punkte.indices) {
            val (xi, yi) = punkte[i]
            val (xj, yj) = punkte[j]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) drin = !drin
            j = i
        }
        return drin
    }

    fun alsText(): String = buildString {
        append(art.schluessel).append(';').append(radius)
        for ((x, y) in punkte) append(';').append(x).append(',').append(y)
    }

    companion object {
        fun ausText(text: String?): ReferenzMarke? {
            if (text.isNullOrBlank()) return null
            val teile = text.split(';')
            val art = ReferenzArt.von(teile.getOrNull(0)) ?: return null
            val radius = teile.getOrNull(1)?.toDoubleOrNull() ?: return null
            val punkte = teile.drop(2).mapNotNull { p ->
                val xy = p.split(',')
                val x = xy.getOrNull(0)?.toDoubleOrNull()
                val y = xy.getOrNull(1)?.toDoubleOrNull()
                if (x != null && y != null) x to y else null
            }
            if (art.rund && punkte.size != 1) return null
            if (!art.rund && punkte.size != 4) return null
            return ReferenzMarke(art, punkte, radius)
        }

        /** Startvorschlag für die Markierung: mittig, ungefähr passende Größe. */
        fun vorschlag(art: ReferenzArt, bildBreite: Int, bildHoehe: Int): ReferenzMarke {
            if (art.rund) return ReferenzMarke(art, listOf(0.5 to 0.5), 0.08)
            val seitenverhaeltnis = art.hoeheMm / art.breiteMm
            val b = 0.3
            val h = b * seitenverhaeltnis * bildBreite / bildHoehe
            return ReferenzMarke(art, listOf(0.5 - b / 2 to 0.5 - h / 2, 0.5 + b / 2 to 0.5 - h / 2,
                0.5 + b / 2 to 0.5 + h / 2, 0.5 - b / 2 to 0.5 + h / 2))
        }
    }
}
