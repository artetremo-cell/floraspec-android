// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.analyse.KartenSuche
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import io.github.artetremocell.floraspec.analyse.ReferenzMarke
import io.github.artetremocell.floraspec.daten.Speicher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun ReferenzScreen(app: AppZustand, pflanzeId: String, fotoIndex: Int) {
    val e = app.entwurf
    val p = remember(pflanzeId) { app.pflanze(pflanzeId) }
    val ef = e?.fotos?.getOrNull(fotoIndex)
    val art = ReferenzArt.von(p?.referenz)
    if (e == null || p == null || ef == null || art == null) {
        LaunchedEffect(Unit) { app.zurueck() }
        return
    }
    val bild by produceState<Bitmap?>(null, ef.datei) {
        value = withContext(Dispatchers.IO) { Bilder.laden(File(app.speicher.ordner(p.id), ef.datei), Bilder.FOTO_SEITE) }
    }
    val b = bild
    Seite(titel = stringResource(R.string.referenz_markieren), app = app) {
        Text(stringResource(
            when {
                art.rund -> R.string.markieren_muenze
                art == ReferenzArt.KARTE -> R.string.markieren_karte
                else -> R.string.markieren_rechteck
            }, referenzName(art)
        ))
        if (b == null) {
            CircularProgressIndicator()
        } else {
            // Startvorschlag: FloraSpec-Karte automatisch gefunden, sonst Markierung des vorigen Fotos
            // (Referenz liegt meist am selben Platz), sonst mittig
            val gefunden = remember(ef.datei) {
                if (art == ReferenzArt.KARTE) KartenSuche.suchen(Bilder.pixel(b), b.width, b.height) else null
            }
            val start = remember(ef.datei) {
                gefunden ?: e.fotos.getOrNull(fotoIndex - 1)?.marke?.takeIf { it.art == art }
                    ?: p.besuche.lastOrNull()?.fotos?.firstOrNull { it.winkel == ef.winkel }?.let { Speicher.marke(it) }?.takeIf { it.art == art }
                    ?: ReferenzMarke.vorschlag(art, b.width, b.height)
            }
            var marke by remember(ef.datei) { mutableStateOf(start) }
            if (art == ReferenzArt.KARTE) Text(
                stringResource(if (gefunden != null) R.string.karte_gefunden else R.string.karte_nicht_gefunden),
                color = if (gefunden != null) FloraSpecGruen else Warnorange, style = MaterialTheme.typography.titleSmall,
            )
            Markierer(b.asImageBitmap(), marke) { marke = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { app.zurueckTaste() }) { Text(stringResource(R.string.ueberspringen)) }
                Button(onClick = {
                    e.fotos[fotoIndex] = ef.copy(marke = marke, markiert = true)
                    app.zurueck()
                }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.uebernehmen)) }
            }
            TextButton(onClick = { app.gehe(Ziel.Anleitung("referenz")) }) { Text(stringResource(R.string.so_gehts)) }
        }
    }
}

/**
 * Foto mit verschiebbarer Markierung. Rechteck: 4 Ecken einzeln ziehen, innen anfassen = alles verschieben.
 * Münze: Mittelpunkt ziehen = verschieben, Punkt am Rand = Größe. Beim Ziehen zeigt eine Lupe die Stelle vergrößert.
 */
@Composable
private fun Markierer(bild: ImageBitmap, marke: ReferenzMarke, aendern: (ReferenzMarke) -> Unit) {
    var griff by remember { mutableStateOf(-1) }      // -1 nichts, -2 alles verschieben, sonst Index
    var finger by remember { mutableStateOf<Offset?>(null) }
    var startFinger by remember { mutableStateOf(Offset.Zero) }
    var startMarke by remember { mutableStateOf(marke) }
    val aktuell by androidx.compose.runtime.rememberUpdatedState(marke)
    val farbe = Color(0xFFFF2BD6)          // Magenta: hebt sich von Blättern, Erde und Karte ab

    fun griffe(m: ReferenzMarke, s: Size): List<Offset> = if (m.art.rund) {
        val (x, y) = m.punkte[0]
        listOf(Offset((x * s.width).toFloat(), (y * s.height).toFloat()),
            Offset(((x + m.radius) * s.width).toFloat(), (y * s.height).toFloat()))
    } else m.punkte.map { (x, y) -> Offset((x * s.width).toFloat(), (y * s.height).toFloat()) }

    Box(Modifier.fillMaxWidth().aspectRatio(bild.width.toFloat() / bild.height)) {
        Image(bild, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o ->
                        val s = Size(size.width.toFloat(), size.height.toFloat())
                        val g = griffe(aktuell, s)
                        val naechster = g.indices.minByOrNull { hypot(g[it].x - o.x, g[it].y - o.y) } ?: -1
                        val reichweite = 36.dp.toPx()
                        griff = when {
                            naechster >= 0 && hypot(g[naechster].x - o.x, g[naechster].y - o.y) < reichweite ->
                                if (aktuell.art.rund && naechster == 0) -2 else naechster
                            else -> -2
                        }
                        finger = o
                        startFinger = o
                        startMarke = aktuell
                    },
                    onDragEnd = { griff = -1; finger = null },
                    onDragCancel = { griff = -1; finger = null },
                    onDrag = { change, _ ->
                        change.consume()
                        finger = change.position
                        // absolut ab Startpunkt rechnen: so geht die Anfass-Schwelle nicht verloren, die Ecke folgt dem Finger genau
                        val dx = (change.position.x - startFinger.x) / size.width.toDouble()
                        val dy = (change.position.y - startFinger.y) / size.height.toDouble()
                        val m = startMarke
                        fun k(v: Double) = v.coerceIn(0.0, 1.0)
                        aendern(when {
                            griff == -2 -> m.copy(punkte = m.punkte.map { (x, y) -> k(x + dx) to k(y + dy) })
                            m.art.rund && griff == 1 -> {
                                val (cx, cy) = m.punkte[0]
                                val px = k(cx + m.radius + dx)
                                val py = k(cy + dy)
                                m.copy(radius = hypot(px - cx, (py - cy) * size.height / size.width).coerceIn(0.01, 0.5))
                            }
                            griff >= 0 -> m.copy(punkte = m.punkte.mapIndexed { i, (x, y) -> if (i == griff) k(x + dx) to k(y + dy) else x to y })
                            else -> m
                        })
                    },
                )
            }
        ) {
            val g = griffe(marke, size)
            if (marke.art.rund) {
                drawCircle(farbe, radius = (marke.radius * size.width).toFloat(), center = g[0], style = Stroke(3.dp.toPx()))
                drawCircle(farbe, radius = 4.dp.toPx(), center = g[0])
                drawCircle(Color.White, radius = 9.dp.toPx(), center = g[1])
                drawCircle(farbe, radius = 7.dp.toPx(), center = g[1])
            } else {
                val pfad = Path().apply { moveTo(g[0].x, g[0].y); g.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(pfad, farbe.copy(alpha = 0.18f))
                drawPath(pfad, farbe, style = Stroke(3.dp.toPx()))
                g.forEach {
                    drawCircle(Color.White, radius = 9.dp.toPx(), center = it)
                    drawCircle(farbe, radius = 7.dp.toPx(), center = it)
                }
            }
            // Lupe: 2,5-fach vergrößert, oberhalb des Fingers (sonst verdeckt ihn der Finger)
            val f = finger
            if (f != null && griff != -1) {
                val r = 56.dp.toPx()
                val mitte = Offset(f.x, (f.y - r - 40.dp.toPx()).coerceAtLeast(r))
                val faktor = 2.5f
                val sx = bild.width / size.width
                val sy = bild.height / size.height
                val quelleB = (2 * r / faktor * sx).roundToInt()
                val quelleH = (2 * r / faktor * sy).roundToInt()
                val fokus = if (griff >= 0) g[griff] else f      // die Ecke/der Rand, nicht die Fingerkuppe
                val qx = ((fokus.x * sx) - quelleB / 2).roundToInt().coerceIn(0, bild.width - quelleB)
                val qy = ((fokus.y * sy) - quelleH / 2).roundToInt().coerceIn(0, bild.height - quelleH)
                val kreis = Path().apply { addOval(androidx.compose.ui.geometry.Rect(mitte, r)) }
                clipPath(kreis) {
                    drawImage(bild, IntOffset(qx, qy), IntSize(quelleB, quelleH),
                        IntOffset((mitte.x - r).roundToInt(), (mitte.y - r).roundToInt()), IntSize((2 * r).roundToInt(), (2 * r).roundToInt()))
                    val l = 14.dp.toPx()
                    drawLine(farbe, Offset(mitte.x - l, mitte.y), Offset(mitte.x + l, mitte.y), 2.dp.toPx())
                    drawLine(farbe, Offset(mitte.x, mitte.y - l), Offset(mitte.x, mitte.y + l), 2.dp.toPx())
                }
                drawCircle(Color.White, radius = r, center = mitte, style = Stroke(3.dp.toPx()))
            }
        }
    }
}
