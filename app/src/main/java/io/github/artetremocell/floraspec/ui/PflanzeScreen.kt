// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Pflanze
import java.text.DateFormat
import java.util.Date

@Composable
fun PflanzeScreen(app: AppZustand, id: String) {
    val version by app.version
    val p = remember(version, id) { app.pflanze(id) }
    if (p == null) {
        LaunchedEffect(Unit) { app.zurueck() }
        return
    }
    var umbenennen by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    var referenz by remember { mutableStateOf(false) }
    var besuchLoeschen by remember { mutableStateOf<Besuch?>(null) }
    var beschneiden by remember { mutableStateOf(false) }

    Seite(
        titel = p.name,
        app = app,
        aktionen = {
            IconButton(onClick = { umbenennen = true }) { Icon(Icons.Filled.Edit, stringResource(R.string.umbenennen)) }
            IconButton(onClick = { loeschen = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.pflanze_loeschen)) }
        },
    ) {
        p.art?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        Button(onClick = { app.stippvisiteStarten(p) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.neue_stippvisite))
        }
        if (p.beschnittVorher != null) BeschnittLaeuftKarte(app, p)
        else OutlinedButton(onClick = { beschneiden = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.beschneiden))
        }
        Karte {
            Zeile(stringResource(R.string.referenz), referenzName(ReferenzArt.von(p.referenz)))
            TextButton(onClick = { referenz = true }) { Text(stringResource(R.string.aendern)) }
        }
        ProfilKarte(app, p)
        if (p.besuche.size >= 2) VerlaufKarte(p)
        Text(stringResource(R.string.besuche), style = MaterialTheme.typography.titleMedium)
        if (p.besuche.isEmpty()) Text(stringResource(R.string.noch_kein_besuch))
        p.besuche.reversed().forEach { b ->
            Row(
                Modifier.fillMaxWidth().clickable { app.gehe(Ziel.Befund(p.id, b.id)) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UrteilPunkt(b.urteil)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text((if (b.beschnitt != null) "✂️ " else "") +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(b.id)))
                    val f = b.fotos.first()
                    Text(
                        (f.cm2?.let { zahl(it, 0) + " cm²" } ?: stringResource(R.string.prozent_bild, zahl(f.anteil))) +
                            if (b.fotos.size > 1) " · " + stringResource(R.string.n_fotos, b.fotos.size) else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { besuchLoeschen = b }) { Icon(Icons.Filled.Delete, stringResource(R.string.loeschen)) }
            }
            HorizontalDivider()
        }
    }

    if (umbenennen) {
        var name by remember { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { umbenennen = false },
            title = { Text(stringResource(R.string.umbenennen)) },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) { app.speicher.speichern(p.copy(name = name.trim())); app.geaendert() }
                    umbenennen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { umbenennen = false }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
    if (referenz) {
        var wahl by remember { mutableStateOf(ReferenzArt.von(p.referenz)) }
        AlertDialog(
            onDismissRequest = { referenz = false },
            title = { Text(stringResource(R.string.referenz)) },
            text = {
                Column {
                    Text(stringResource(R.string.referenz_aendern_hinweis), style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.height(300.dp)) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { ReferenzAuswahl(wahl) { wahl = it } }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.speicher.speichern(p.copy(referenz = wahl?.schluessel)); app.geaendert(); referenz = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { referenz = false }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
    if (beschneiden) {
        val letzte = p.besuche.lastOrNull()
        val minuten = letzte?.let { ((System.currentTimeMillis() - it.id) / 60_000).toInt() }
        val frisch = minuten != null && minuten <= BESCHNITT_LETZTE_MIN
        AlertDialog(
            onDismissRequest = { beschneiden = false },
            title = { Text(stringResource(R.string.beschneiden)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.beschneiden_text))
                    if (frisch) Text(stringResource(R.string.beschneiden_letzte, minuten!!), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { beschneiden = false; app.beschneidenStarten(p, false) }) {
                        Text(stringResource(R.string.beschneiden_vorher_foto))
                    }
                    if (frisch) TextButton(onClick = { beschneiden = false; app.beschneidenStarten(p, true) }) {
                        Text(stringResource(R.string.beschneiden_letzte_nehmen))
                    }
                    TextButton(onClick = { beschneiden = false }) { Text(stringResource(R.string.abbrechen)) }
                }
            },
        )
    }
    if (loeschen) AlertDialog(
        onDismissRequest = { loeschen = false },
        title = { Text(stringResource(R.string.pflanze_loeschen)) },
        text = { Text(stringResource(R.string.pflanze_loeschen_text, p.name)) },
        confirmButton = {
            TextButton(onClick = { app.speicher.loeschen(p.id); app.geaendert(); loeschen = false; app.zurueck() }) {
                Text(stringResource(R.string.loeschen), color = Warnrot)
            }
        },
        dismissButton = { TextButton(onClick = { loeschen = false }) { Text(stringResource(R.string.abbrechen)) } },
    )
    besuchLoeschen?.let { b ->
        AlertDialog(
            onDismissRequest = { besuchLoeschen = null },
            text = { Text(stringResource(R.string.besuch_loeschen_text)) },
            confirmButton = {
                TextButton(onClick = { app.speicher.besuchLoeschen(p, b.id); app.geaendert(); besuchLoeschen = null }) {
                    Text(stringResource(R.string.loeschen), color = Warnrot)
                }
            },
            dismissButton = { TextButton(onClick = { besuchLoeschen = null }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
}

/** Beschneiden läuft: vorher ist fotografiert, jetzt schneiden und nachher fotografieren. */
@Composable
fun BeschnittLaeuftKarte(app: AppZustand, p: Pflanze) {
    Karte {
        Text(stringResource(R.string.beschnitt_laeuft_titel), style = MaterialTheme.typography.titleMedium, color = Warnorange)
        Text(stringResource(R.string.beschnitt_laeuft_text))
        Button(onClick = { app.beschnittNachher(p) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.beschnitt_nachher_foto))
        }
        TextButton(onClick = { app.beschnittAbbrechen(p) }) { Text(stringResource(R.string.beschnitt_abbrechen)) }
    }
}

/** Blattfläche über die Zeit (Hauptfoto „oben“): cm², wenn alle Besuche eine Referenz haben, sonst % des Bildes. */
@Composable
private fun VerlaufKarte(p: Pflanze) {
    val punkte = p.besuche.mapNotNull { b ->
        val f = b.fotos.firstOrNull { it.winkel == "oben" } ?: b.fotos.first()
        Triple(b.id, f.cm2, f.anteil)
    }
    val geschnitten = p.besuche.filter { it.beschnitt != null }.map { it.id }.toSet()
    val inCm2 = punkte.all { it.second != null }
    val werte = punkte.map { (t, cm, a) -> t to (if (inCm2) cm!! else a) }
    val farbe = MaterialTheme.colorScheme.primary
    val linie = MaterialTheme.colorScheme.outlineVariant
    Karte {
        Text(stringResource(R.string.verlauf) + " – " + if (inCm2) "cm²" else stringResource(R.string.prozent_bild_kurz),
            style = MaterialTheme.typography.titleMedium)
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val t0 = werte.first().first.toDouble()
            val t1 = maxOf(werte.last().first.toDouble(), t0 + 1)
            val maxW = werte.maxOf { it.second } * 1.1
            fun pos(t: Long, w: Double) = Offset(((t - t0) / (t1 - t0) * size.width).toFloat(),
                (size.height - w / maxW * size.height).toFloat())
            drawLine(linie, Offset(0f, size.height), Offset(size.width, size.height), 2f)
            val pfad = Path()
            werte.forEachIndexed { i, (t, w) -> val o = pos(t, w); if (i == 0) pfad.moveTo(o.x, o.y) else pfad.lineTo(o.x, o.y) }
            drawPath(pfad, farbe, style = Stroke(3.dp.toPx()))
            werte.forEach { (t, w) ->
                if (t in geschnitten) {
                    val x = pos(t, w).x
                    drawLine(Warnorange, Offset(x, 0f), Offset(x, size.height), 2f,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                }
                drawCircle(if (t in geschnitten) Warnorange else farbe, 5.dp.toPx(), pos(t, w))
            }
        }
        if (geschnitten.isNotEmpty()) Text(stringResource(R.string.verlauf_beschnitt), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val df = DateFormat.getDateInstance(DateFormat.SHORT)
            Text(df.format(Date(werte.first().first)), style = MaterialTheme.typography.labelSmall)
            Box(Modifier.width(8.dp))
            Text(df.format(Date(werte.last().first)), style = MaterialTheme.typography.labelSmall)
        }
    }
}
