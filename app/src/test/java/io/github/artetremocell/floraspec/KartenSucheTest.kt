package io.github.artetremocell.floraspec

import io.github.artetremocell.floraspec.analyse.KartenSuche
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class KartenSucheTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Erde mit Körnung, grüne Pflanze, Karte (Seite k px, um winkel gedreht) mit Mittelpunkt (mx, my). */
    private fun bild(w: Int, h: Int, mx: Double, my: Double, k: Double, winkel: Double, mitKarte: Boolean = true): IntArray {
        val r = Random(4)
        val px = IntArray(w * h) { val v = r.nextInt(-15, 15); rgb(95 + v, 72 + v, 52 + v) }
        for (i in 0 until 400) {                 // Perlite-Krümel und dunkle Schatten
            val x = r.nextInt(w); val y = r.nextInt(h); val hell = r.nextBoolean()
            for (dy in -2..2) for (dx in -2..2) if (x + dx in 0 until w && y + dy in 0 until h)
                px[(y + dy) * w + x + dx] = if (hell) rgb(230, 230, 225) else rgb(30, 25, 20)
        }
        for (y in 0 until h) for (x in 0 until w) {
            if (kotlin.math.hypot(x - w * 0.35, y - h * 0.45) < 70) px[y * w + x] = rgb(70, 160, 60)
            if (!mitKarte) continue
            // in Kartenkoordinaten drehen
            val dx = x - mx; val dy = y - my
            val u = (dx * cos(-winkel) - dy * sin(-winkel)) / k + 0.5
            val v = (dx * sin(-winkel) + dy * cos(-winkel)) / k + 0.5
            if (u < -0.06 || u > 1.06 || v < -0.06 || v > 1.06) continue
            val rand = u < 0 || u > 1 || v < 0 || v > 1
            val schwarz = !rand && (u < 0.2 || u > 0.8 || v < 0.2 || v > 0.8 || (u in 0.4..0.6 && v in 0.4..0.6))
            px[y * w + x] = if (schwarz) rgb(25, 25, 28) else rgb(225, 225, 220)
        }
        return px
    }

    @Test
    fun findetKarteGerade() {
        val w = 800; val h = 600
        val m = KartenSuche.suchen(bild(w, h, 600.0, 420.0, 100.0, 0.0), w, h)
        assertNotNull(m)
        assertEquals(ReferenzArt.KARTE, m!!.art)
        assertEquals(100.0 * 100.0, m.flaechePx(w, h), 100.0 * 100.0 * 0.06)
    }

    @Test
    fun findetKarteSchraeg() {
        val w = 800; val h = 600
        val m = KartenSuche.suchen(bild(w, h, 560.0, 380.0, 120.0, 0.5), w, h)
        assertNotNull(m)
        assertEquals(120.0 * 120.0, m!!.flaechePx(w, h), 120.0 * 120.0 * 0.06)
    }

    @Test
    fun ohneKarteNichts() {
        val w = 800; val h = 600
        assertNull(KartenSuche.suchen(bild(w, h, 0.0, 0.0, 1.0, 0.0, mitKarte = false), w, h))
    }
}
