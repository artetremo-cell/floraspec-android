// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import io.github.artetremocell.floraspec.analyse.Analyse
import io.github.artetremocell.floraspec.analyse.Befund
import io.github.artetremocell.floraspec.analyse.ReferenzMarke
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object Bilder {
    const val FOTO_SEITE = 1600          // gespeicherte Fotos (lange Seite)
    const val ANALYSE_SEITE = 1000       // Auswertung
    const val ONLINE_SEITE = 1280        // an Erkennungsdienste (Pl@ntNet will ≥ 800 px)

    /** Kamerafoto → aufrecht gedreht, verkleinert, als JPEG ohne EXIF (also auch ohne Standort) gespeichert. */
    fun normalisieren(quelle: File, ziel: File) {
        val drehung = try {
            ExifInterface(quelle.absolutePath).rotationDegrees
        } catch (e: Exception) { 0 }
        val bild = laden(quelle, FOTO_SEITE) ?: error("Foto nicht lesbar")
        val gedreht = if (drehung != 0) {
            Bitmap.createBitmap(bild, 0, 0, bild.width, bild.height, Matrix().apply { postRotate(drehung.toFloat()) }, true)
        } else bild
        ziel.outputStream().use { gedreht.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        quelle.delete()
    }

    /** Lädt ein Bild, lange Seite höchstens maxSeite. */
    fun laden(datei: File, maxSeite: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(datei.absolutePath, o)
        if (o.outWidth <= 0) return null
        var stichprobe = 1
        while (max(o.outWidth, o.outHeight) / (stichprobe * 2) >= maxSeite) stichprobe *= 2
        val b = BitmapFactory.decodeFile(datei.absolutePath, BitmapFactory.Options().apply { inSampleSize = stichprobe }) ?: return null
        val lang = max(b.width, b.height)
        if (lang <= maxSeite) return b
        val f = maxSeite.toFloat() / lang
        return Bitmap.createScaledBitmap(b, (b.width * f).roundToInt(), (b.height * f).roundToInt(), true)
    }

    fun pixel(b: Bitmap): IntArray = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    class Auswertung(val befund: Befund, val bild: Bitmap, val cm2: Double?)

    fun auswerten(datei: File, marke: ReferenzMarke?): Auswertung? {
        val b = laden(datei, ANALYSE_SEITE) ?: return null
        val w = b.width
        val h = b.height
        val befund = Analyse.auswerten(pixel(b), w, h, marke?.let { m -> { x: Int, y: Int -> m.enthaelt(x, y, w, h) } })
        val cm2 = marke?.pixelJeCm2(w, h)?.let { befund.pflanzePixel / it }
        return Auswertung(befund, b, cm2)
    }

    /** Foto mit eingefärbter Blattfläche (grün), gelben Blättern (orange) und braunen Stellen (rot). */
    fun overlay(a: Auswertung): Bitmap {
        val px = pixel(a.bild)
        val m = a.befund.maske
        for (i in px.indices) {
            val farbe = when (m[i].toInt()) {
                Analyse.PFLANZE -> 0x00E676
                Analyse.GELB -> 0xFF8C00
                Analyse.FLECK -> 0xFF1744
                else -> continue
            }
            val c = px[i]
            val r = (((c shr 16) and 255) * 45 + ((farbe shr 16) and 255) * 55) / 100
            val g = (((c shr 8) and 255) * 45 + ((farbe shr 8) and 255) * 55) / 100
            val bl = ((c and 255) * 45 + (farbe and 255) * 55) / 100
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return Bitmap.createBitmap(px, a.bild.width, a.bild.height, Bitmap.Config.ARGB_8888)
    }

    fun onlineBytes(datei: File): ByteArray? {
        val b = laden(datei, ONLINE_SEITE) ?: return null
        return ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it); it.toByteArray() }
    }
}
