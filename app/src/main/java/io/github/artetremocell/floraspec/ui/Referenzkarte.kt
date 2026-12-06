// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.content.Context
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import io.github.artetremocell.floraspec.R
import java.io.OutputStream

/** A4-PDF mit zwei Referenzkarten (schwarzes Quadrat 5 × 5 cm) und einem 10-cm-Prüflineal für den Druck. */
object Referenzkarte {
    private const val CM = 72f / 2.54f          // PDF-Punkte je Zentimeter

    fun schreiben(context: Context, ziel: OutputStream) {
        val doc = PdfDocument()
        val seite = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = seite.canvas
        val schwarz = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val weiss = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 10f }
        val titel = Paint(text).apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD }
        val schnitt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY; style = Paint.Style.STROKE; strokeWidth = 0.7f; pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        val strich = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 1f }

        c.drawText(context.getString(R.string.pdf_titel), 2 * CM, 2 * CM, titel)
        var y = 2.6f * CM
        context.getString(R.string.pdf_anleitung).split('\n').forEach { zeile ->
            c.drawText(zeile, 2 * CM, y, text); y += 14f
        }

        // Prüflineal 10 cm
        y += 0.6f * CM
        val x0 = 2 * CM
        c.drawLine(x0, y, x0 + 10 * CM, y, strich)
        for (i in 0..10) {
            val x = x0 + i * CM
            c.drawLine(x, y, x, y - (if (i % 5 == 0) 0.5f else 0.3f) * CM, strich)
            if (i % 5 == 0) c.drawText("$i", x - 3f, y + 12f, text)
        }
        c.drawText(context.getString(R.string.pdf_lineal), x0 + 10.6f * CM, y, text)

        // Zwei Karten (9 × 7 cm) zum Ausschneiden
        val oben = y + 1.5f * CM
        for (k in 0..1) {
            val ky = oben + k * 8f * CM
            val kx = 2 * CM
            c.drawRoundRect(RectF(kx, ky, kx + 9 * CM, ky + 7 * CM), 8f, 8f, schnitt)
            val qx = kx + 0.8f * CM
            val qy = ky + 1f * CM
            c.drawRect(qx, qy, qx + 5 * CM, qy + 5 * CM, schwarz)                  // Referenz: genau 5 × 5 cm
            c.drawRect(qx + CM, qy + CM, qx + 4 * CM, qy + 4 * CM, weiss)          // Muster innen, nur zur Orientierung
            c.drawRect(qx + 2 * CM, qy + 2 * CM, qx + 3 * CM, qy + 3 * CM, schwarz)
            c.drawText("FloraSpec", qx + 5.4f * CM, qy + 0.5f * CM, titel)
            c.drawText(context.getString(R.string.pdf_karte1), qx + 5.4f * CM, qy + 1.2f * CM, text)
            c.drawText(context.getString(R.string.pdf_karte2), qx + 5.4f * CM, qy + 1.7f * CM, text)
            c.drawText(context.getString(R.string.pdf_karte3), qx + 5.4f * CM, qy + 2.2f * CM, text)
            c.drawText("5 × 5 cm", qx + 5.4f * CM, qy + 4.8f * CM, titel)
        }
        c.drawText(context.getString(R.string.pdf_schnitt), 2 * CM, oben + 16f * CM, text)
        doc.finishPage(seite)
        doc.writeTo(ziel)
        doc.close()
    }
}
