package io.github.artetremocell.floraspec

import io.github.artetremocell.floraspec.analyse.Analyse
import io.github.artetremocell.floraspec.analyse.Hinweis
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import io.github.artetremocell.floraspec.analyse.ReferenzMarke
import io.github.artetremocell.floraspec.analyse.Wachstum
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Foto
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Speicher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot

class AnalyseTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private val erde = rgb(110, 80, 55)
    private val blatt = rgb(60, 150, 50)
    private val gelb = rgb(210, 200, 60)
    private val braun = rgb(140, 95, 50)

    /** Bild mit Erde, grünem Kreis (Pflanze) in der Mitte, optional gelbem Fleck am Rand und braunem Fleck innen. */
    private fun bild(w: Int, h: Int, radius: Double, mitGelb: Boolean = false, mitBraun: Boolean = false): IntArray {
        val px = IntArray(w * h) { erde }
        for (y in 0 until h) for (x in 0 until w) {
            val d = hypot(x - w / 2.0, y - h / 2.0)
            if (d < radius) px[y * w + x] = blatt
            if (mitGelb && d < radius && x > w / 2 + radius * 0.6) px[y * w + x] = gelb
            if (mitBraun && hypot(x - w / 2.0, y - h / 2.0 + radius * 0.4) < radius * 0.15) px[y * w + x] = braun
        }
        return px
    }

    @Test
    fun gruenerKreisWirdGemessen() {
        val w = 400; val h = 300; val r = 80.0
        val b = Analyse.auswerten(bild(w, h, r), w, h)
        val soll = PI * r * r
        assertEquals(soll, b.pflanzePixel.toDouble(), soll * 0.03)
        assertEquals(0.0, b.gelbProzent, 0.01)
        assertEquals(listOf(Hinweis.WIRKT_GESUND), Analyse.hinweise(b, 3000f).filter { it.ernst > 0 || it == Hinweis.WIRKT_GESUND })
    }

    @Test
    fun gelbUndBraunWerdenErkannt() {
        val w = 400; val h = 300
        val b = Analyse.auswerten(bild(w, h, 90.0, mitGelb = true, mitBraun = true), w, h)
        assertTrue("gelb ${b.gelbProzent}", b.gelbProzent > 5)
        assertTrue("flecken ${b.fleckenProzent}", b.fleckenProzent > 1)
        val h1 = Analyse.hinweise(b, null)
        assertTrue(h1.toString(), Hinweis.GELB_DEUTLICH in h1 || Hinweis.GELB_LEICHT in h1)
    }

    @Test
    fun klebebandBlasseHaelfteGlanzlicht() {
        val w = 800; val h = 600
        val px = IntArray(w * h) { erde }
        for (y in 0 until h) for (x in 0 until w) {
            val d = hypot(x - 400.0, y - 300.0)
            if (d < 100) px[y * w + x] = blatt
            if (d < 100 && x >= 400) px[y * w + x] = rgb(180, 186, 170)      // blasse Hälfte (nur schwach grün)
            if (hypot(x - 360.0, y - 300.0) < 6) px[y * w + x] = rgb(245, 245, 240)  // Glanzlicht, umschlossen
            if (x in 519..544 && y in 300..590) px[y * w + x] = rgb(170, 230, 60)  // Klebeband, ~20 px neben dem Blatt
        }
        val b = Analyse.auswerten(px, w, h)
        val m = { x: Int, y: Int -> b.maske[y * w + x].toInt() }
        assertEquals("Klebeband", Analyse.KEIN, m(530, 500))
        assertEquals("blasse Hälfte", Analyse.PFLANZE, m(480, 300))
        assertEquals("Glanzlicht", Analyse.PFLANZE, m(360, 300))
        assertEquals("Erde", Analyse.KEIN, m(400, 450))
        assertEquals(PI * 100 * 100, b.pflanzePixel.toDouble(), PI * 100 * 100 * 0.03)
    }

    @Test
    fun ueberbelichtetGibtHinweis() {
        val w = 400; val h = 300
        val px = IntArray(w * h) { erde }
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - 200.0, y - 150.0) < 80) px[y * w + x] = rgb(200, 255, 120)
        val b = Analyse.auswerten(px, w, h)
        assertTrue("anschlag ${b.anschlagProzent}", b.anschlagProzent > 90)
        assertTrue(Hinweis.FOTO_HELL in Analyse.hinweise(b, 3000f))
        assertTrue(Hinweis.FOTO_HELL !in Analyse.hinweise(Analyse.auswerten(bild(w, h, 80.0), w, h), 3000f))
    }

    @Test
    fun erdeAmRandIstKeinFleck() {
        val w = 400; val h = 300
        val b = Analyse.auswerten(bild(w, h, 60.0), w, h)
        assertEquals(0.0, b.fleckenProzent, 0.01)
    }

    @Test
    fun keinePflanze() {
        val w = 200; val h = 150
        val b = Analyse.auswerten(IntArray(w * h) { erde }, w, h)
        assertEquals(-1, Analyse.urteil(Analyse.hinweise(b, null)))
    }

    @Test
    fun referenzZaehltNichtAlsPflanze() {
        val w = 400; val h = 300
        val px = bild(w, h, 50.0)
        // grünlicher „5-Euro-Schein“ rechts oben
        for (y in 20 until 80) for (x in 300 until 390) px[y * w + x] = rgb(110, 150, 90)
        val m = ReferenzMarke(ReferenzArt.SCHEIN_5, listOf(300.0 / w to 20.0 / h, 390.0 / w to 20.0 / h, 390.0 / w to 80.0 / h, 300.0 / w to 80.0 / h))
        val ohne = Analyse.auswerten(px, w, h)
        val mit = Analyse.auswerten(px, w, h) { x, y -> m.enthaelt(x, y, w, h) }
        assertEquals(PI * 50 * 50, mit.pflanzePixel.toDouble(), 300.0)
        assertTrue(ohne.pflanzePixel >= mit.pflanzePixel)
        // 90 × 60 px = 1,20 dm × 0,62 dm → px je cm²
        assertEquals(90.0 * 60.0 / 74.4, m.pixelJeCm2(w, h)!!, 0.5)
    }

    @Test
    fun muenzeFlaeche() {
        val m = ReferenzMarke(ReferenzArt.EURO_1, listOf(0.5 to 0.5), 0.05)
        val w = 1000; val h = 750
        assertEquals(PI * 50 * 50, m.flaechePx(w, h), 0.01)
        assertTrue(m.enthaelt(500, 375, w, h))
        assertTrue(!m.enthaelt(600, 375, w, h))
        assertEquals(PI * 1.1625 * 1.1625, ReferenzArt.EURO_1.flaecheCm2, 1e-9)
        val wieder = ReferenzMarke.ausText(m.alsText())
        assertEquals(m, wieder)
    }

    @Test
    fun wachstumMitUndOhneCm2() {
        val vorher = listOf(Wachstum.Messung("oben", 100.0, 10.0))
        val jetzt = listOf(Wachstum.Messung("oben", 121.0, 30.0))
        val v = Wachstum.vergleichen(vorher, jetzt, 2.0)!!
        assertTrue(v.inCm2)
        assertEquals(21.0, v.prozent, 1e-9)
        assertEquals(10.0, v.proTag!!, 1e-6)
        val grob = Wachstum.vergleichen(listOf(Wachstum.Messung("oben", null, 10.0)), jetzt, 2.0)!!
        assertTrue(!grob.inCm2)
        assertEquals(200.0, grob.prozent, 1e-9)
        assertNull(Wachstum.vergleichen(vorher, listOf(Wachstum.Messung("seite", 1.0, 1.0)), 1.0))
    }

    @Test
    fun speicherJsonHinUndZurueck() {
        val f = Foto("a.jpg", "oben", 12.5, null, 1.0, 0.5, 100.0, 0.4, 120.0, 300.0, null)
        val p = Pflanze("p1", "Monstera", 1L, "karte", "Monstera deliciosa",
            listOf(Besuch(5L, listOf(f, f.copy(winkel = "vorne", cm2 = 33.0)), 1234f, listOf("WIRKT_GESUND"), 0, "{\"x\":1}", null)))
        val zurueck = Speicher.ausJson(Speicher.alsJson(p))
        assertEquals(p, zurueck)
        assertNotNull(zurueck.besuche.first().fotos[1].cm2)
    }
}
