// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.analyse.Hinweis
import io.github.artetremocell.floraspec.analyse.Wachstum
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Speicher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BefundScreen(app: AppZustand, pflanzeId: String, besuchId: Long) {
    val version by app.version
    val p = remember(version, pflanzeId) { app.pflanze(pflanzeId) }
    val b = p?.besuche?.firstOrNull { it.id == besuchId }
    if (p == null || b == null) {
        LaunchedEffect(Unit) { app.zurueck() }
        return
    }
    Seite(titel = p.name, app = app) {
        Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(b.id)),
            style = MaterialTheme.typography.labelLarge)
        if (p.beschnittVorher == b.id) BeschnittLaeuftKarte(app, p)
        FotoAnsicht(app, p, b)
        UrteilKarte(b)
        BeschnittKarte(app, p, b)
        Messwerte(b)
        WachstumKarte(p, b)
        OnlineBereich(app, p, b)
        Button(onClick = { app.zurueck() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.fertig)) }
    }
}

@Composable
private fun FotoAnsicht(app: AppZustand, p: Pflanze, b: Besuch) {
    var index by remember(b.id) { mutableIntStateOf(0) }
    var markiert by remember { mutableStateOf(true) }
    val foto = b.fotos.getOrNull(index) ?: return
    val bild by produceState<Bitmap?>(null, foto.datei, markiert) {
        value = withContext(Dispatchers.Default) {
            val datei = app.speicher.datei(p, foto)
            if (markiert) Bilder.auswerten(datei, Speicher.marke(foto))?.let { Bilder.overlay(it) } else Bilder.laden(datei, Bilder.ANALYSE_SEITE)
        }
    }
    val verhaeltnis = bild?.let { it.width.toFloat() / it.height } ?: (3f / 4f)
    Box(Modifier.fillMaxWidth().aspectRatio(verhaeltnis).clip(MaterialTheme.shapes.medium)) {
        bild?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            ?: CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    if (b.fotos.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        b.fotos.forEachIndexed { i, f -> FilterChip(i == index, { index = i }, label = { Text(winkelName(f.winkel)) }) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.auswertung_zeigen), Modifier.weight(1f))
        Switch(markiert, { markiert = it })
    }
    if (markiert) Text(stringResource(R.string.legende), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun UrteilKarte(b: Besuch) {
    val (titel, farbe) = when (b.urteil) {
        0 -> R.string.urteil_gesund to FloraSpecGruen
        1 -> R.string.urteil_leicht to Warnorange
        2 -> R.string.urteil_achtung to Warnrot
        else -> R.string.urteil_keine to MaterialTheme.colorScheme.outline
    }
    Karte {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UrteilPunkt(b.urteil)
            Text(stringResource(titel), style = MaterialTheme.typography.titleLarge, color = farbe, modifier = Modifier.padding(start = 10.dp))
        }
        b.hinweise.mapNotNull { n -> Hinweis.entries.firstOrNull { it.name == n } }.forEach { h ->
            Text("• " + stringResource(hinweisText(h)))
        }
        Text(stringResource(R.string.urteil_vorsicht), style = MaterialTheme.typography.bodySmall)
    }
}

fun hinweisText(h: Hinweis): Int = when (h) {
    Hinweis.WIRKT_GESUND -> R.string.h_wirkt_gesund
    Hinweis.KEINE_PFLANZE -> R.string.h_keine_pflanze
    Hinweis.UNSCHARF -> R.string.h_unscharf
    Hinweis.FOTO_DUNKEL -> R.string.h_foto_dunkel
    Hinweis.FOTO_HELL -> R.string.h_foto_hell
    Hinweis.PFLANZE_KLEIN -> R.string.h_pflanze_klein
    Hinweis.GELB_LEICHT -> R.string.h_gelb_leicht
    Hinweis.GELB_DEUTLICH -> R.string.h_gelb_deutlich
    Hinweis.FLECKEN -> R.string.h_flecken
    Hinweis.BLASS -> R.string.h_blass
    Hinweis.GELBGRUEN -> R.string.h_gelbgruen
    Hinweis.LICHT_WENIG -> R.string.h_licht_wenig
    Hinweis.LICHT_SCHATTIG -> R.string.h_licht_schattig
}

fun zahl(x: Double, stellen: Int = 1): String = String.format(Locale.getDefault(), "%.${stellen}f", x)

@Composable
private fun Messwerte(b: Besuch) {
    Karte {
        Text(stringResource(R.string.messwerte), style = MaterialTheme.typography.titleMedium)
        b.fotos.forEach { f ->
            val wo = if (b.fotos.size > 1) " (" + winkelName(f.winkel) + ")" else ""
            Zeile(stringResource(R.string.blattflaeche) + wo,
                f.cm2?.let { zahl(it, 0) + " cm²" } ?: stringResource(R.string.prozent_bild, zahl(f.anteil)))
        }
        val f0 = b.fotos.first()
        Zeile(stringResource(R.string.gelbe_blaetter), zahl(b.fotos.map { it.gelb }.average()) + " %")
        Zeile(stringResource(R.string.braune_stellen), zahl(b.fotos.map { it.flecken }.average()) + " %")
        Zeile(stringResource(R.string.gruenton), stringResource(gruentonText(f0.farbton, f0.saettigung)))
        Zeile(stringResource(R.string.licht), b.lux?.let { "${it.toInt()} lx · " + stringResource(luxText(it)) } ?: stringResource(R.string.kein_lichtsensor))
        if (b.fotos.all { it.cm2 == null }) Text(stringResource(R.string.ohne_referenz_hinweis), style = MaterialTheme.typography.bodySmall)
    }
}

fun gruentonText(farbton: Double, saettigung: Double): Int = when {
    saettigung < 0.22 -> R.string.ton_blass
    farbton < 72 -> R.string.ton_gelbgruen
    farbton > 150 -> R.string.ton_blaugruen
    saettigung > 0.55 -> R.string.ton_sattgruen
    else -> R.string.ton_gruen
}

fun luxText(lux: Float): Int = when {
    lux < 200f -> R.string.lux_dunkel
    lux < 1000f -> R.string.lux_schatten
    lux < 5000f -> R.string.lux_hell
    lux < 20000f -> R.string.lux_sehr_hell
    else -> R.string.lux_sonne
}

@Composable
private fun WachstumKarte(p: Pflanze, b: Besuch) {
    val davor = p.besuche.filter { it.id < b.id }
    if (davor.isEmpty()) {
        Karte {
            Text(stringResource(R.string.wachstum), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.wachstum_erster))
        }
        return
    }
    val tage = { a: Besuch -> (b.id - a.id) / 86_400_000.0 }
    // Beschnitt-Ausgleich: abgeschnittene Blätter zählen nicht als Schrumpfen
    val vergleich = { a: Besuch -> Wachstum.vergleichen(a.messungen(), b.messungen(), tage(a), p.ausgleich(a.id, b.id)) }
    // Direkt nach dem Schneiden: der Vergleich mit „vorher“ steht in der Beschnitt-Karte
    val zumLetzten = if (b.beschnitt?.vorher == davor.last().id) null else vergleich(davor.last())
    val seitAnfang = if (davor.size > 1) vergleich(davor.first()) else null
    Karte {
        Text(stringResource(R.string.wachstum), style = MaterialTheme.typography.titleMedium)
        if (zumLetzten == null && seitAnfang == null) Text(stringResource(R.string.wachstum_kein_vergleich))
        zumLetzten?.let { VergleichZeilen(stringResource(R.string.seit_letztem_besuch), it) }
        seitAnfang?.let { VergleichZeilen(stringResource(R.string.seit_erstem_besuch), it) }
        if ((zumLetzten?.ausgleich ?: 1.0) > 1.0 || (seitAnfang?.ausgleich ?: 1.0) > 1.0) {
            Text(stringResource(R.string.wachstum_ausgleich), style = MaterialTheme.typography.bodySmall)
        }
        if (zumLetzten?.inCm2 == false || seitAnfang?.inCm2 == false) {
            Text(stringResource(R.string.wachstum_grob), style = MaterialTheme.typography.bodySmall, color = Warnorange)
        }
    }
}

/** Ergebnis des Beschnitts – oder (ab der zweiten Stippvisite) „Beschnitt nachtragen“. */
@Composable
private fun BeschnittKarte(app: AppZustand, p: Pflanze, b: Besuch) {
    val info = b.beschnitt
    var nachtragen by remember { mutableStateOf(false) }
    if (info == null) {
        if (p.besuche.any { it.id < b.id } && p.beschnittVorher != b.id) {
            androidx.compose.material3.TextButton(onClick = { nachtragen = true }) { Text(stringResource(R.string.beschnitt_nachtragen)) }
        }
        if (nachtragen) androidx.compose.material3.AlertDialog(
            onDismissRequest = { nachtragen = false },
            title = { Text(stringResource(R.string.beschnitt_nachtragen)) },
            text = { Text(stringResource(R.string.beschnitt_nachtragen_text)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { nachtragen = false; app.beschnittNachtragen(p, b.id) }) { Text("OK") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { nachtragen = false }) { Text(stringResource(R.string.abbrechen)) }
            },
        )
        return
    }
    val (text, farbe) = when (info.stufe) {
        "NICHTS" -> R.string.beschnitt_nichts to Warnorange
        "VERFAERBT" -> R.string.beschnitt_verfaerbt to Warnorange
        "UNSICHER" -> R.string.beschnitt_unsicher to Warnrot
        else -> R.string.beschnitt_ok to FloraSpecGruen
    }
    Karte {
        Text(stringResource(R.string.beschnitt_titel) + if (info.nachgetragen) " · " + stringResource(R.string.beschnitt_nachgetragen) else "",
            style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text, zahl(info.rueckgang)), color = farbe)
        if (info.faktor > 1.0) Text(stringResource(R.string.beschnitt_faktor, zahl(info.faktor, 2)), style = MaterialTheme.typography.bodySmall)
        if (info.nachgetragen) Text(stringResource(R.string.beschnitt_nachgetragen_hinweis), style = MaterialTheme.typography.bodySmall)
        androidx.compose.material3.TextButton(onClick = { app.beschnittEntfernen(p, b.id) }) { Text(stringResource(R.string.beschnitt_entfernen)) }
    }
}

@Composable
private fun VergleichZeilen(titel: String, v: Wachstum.Vergleich) {
    val tage = if (v.tage >= 1) stringResource(R.string.vor_tagen, v.tage.toInt()) else stringResource(R.string.heute)
    Text("$titel ($tage)", style = MaterialTheme.typography.titleSmall)
    val vorzeichen = if (v.prozent >= 0) "+" else ""
    Zeile(stringResource(R.string.blattflaeche), "$vorzeichen${zahl(v.prozent)} %" +
        if (v.inCm2) "  (${zahl(v.vorherWert, 0)} → ${zahl(v.jetztWert, 0)} cm²)" else "")
    v.proTag?.let { Zeile(stringResource(R.string.pro_tag), (if (it >= 0) "+" else "") + zahl(it, 2) + " %") }
}
