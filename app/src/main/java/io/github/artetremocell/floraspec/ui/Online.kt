// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.online.DienstFehler
import io.github.artetremocell.floraspec.online.Dienste
import io.github.artetremocell.floraspec.online.ErkennungErgebnis
import io.github.artetremocell.floraspec.online.GesundheitErgebnis
import io.github.artetremocell.floraspec.online.Problem
import io.github.artetremocell.floraspec.online.Vorschlag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun dienstName(id: String) = stringResource(if (id == "plantid") R.string.dienst_plantid else R.string.dienst_plantnet)

private enum class Aufgabe { ERKENNEN, GESUNDHEIT }

/** Knöpfe „Pflanze erkennen“ / „Krankheiten & Schädlinge“ samt Abfrage, Schlüssel-Hinweis und Ergebnissen. */
@Composable
fun OnlineBereich(app: AppZustand, p: Pflanze, b: Besuch) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var frage by remember { mutableStateOf<Aufgabe?>(null) }       // Internet-Abfrage offen
    var keinSchluessel by remember { mutableStateOf(false) }
    var laeuft by remember { mutableStateOf<Aufgabe?>(null) }
    var fehler by remember { mutableStateOf<String?>(null) }
    val dienstId = app.einstellungen.dienst
    val textFehlerNetz = stringResource(R.string.fehler_netz)

    fun starten(a: Aufgabe) {
        val schluessel = app.einstellungen.schluessel(dienstId)
        if (schluessel == null) { keinSchluessel = true; return }
        laeuft = a
        scope.launch {
            try {
                val ergebnis = withContext(Dispatchers.IO) {
                    val bilder = b.fotos.take(5).mapNotNull { Bilder.onlineBytes(app.speicher.datei(p, it)) }
                    val d = Dienste.von(dienstId)
                    if (a == Aufgabe.ERKENNEN) d.erkennen(schluessel, bilder).alsJson() else d.gesundheit(schluessel, bilder).alsJson()
                }
                val aktuell = app.pflanze(p.id) ?: return@launch
                app.speicher.speichern(aktuell.copy(besuche = aktuell.besuche.map {
                    if (it.id != b.id) it else if (a == Aufgabe.ERKENNEN) it.copy(erkennung = ergebnis) else it.copy(gesundheit = ergebnis)
                }))
                app.geaendert()
            } catch (e: DienstFehler) {
                fehler = fehlerText(context, e)
            } catch (e: Exception) {
                fehler = textFehlerNetz + "\n" + e.message
            } finally {
                laeuft = null
            }
        }
    }

    fun anfragen(a: Aufgabe) {
        when {
            app.einstellungen.schluessel(dienstId) == null -> keinSchluessel = true
            app.einstellungen.internetGemerkt -> starten(a)
            else -> frage = a
        }
    }

    Karte {
        Text(stringResource(R.string.online_titel), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.online_text, dienstName(dienstId)), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { anfragen(Aufgabe.ERKENNEN) }, enabled = laeuft == null) { Text(stringResource(R.string.pflanze_erkennen)) }
            if (laeuft == Aufgabe.ERKENNEN) CircularProgressIndicator()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { anfragen(Aufgabe.GESUNDHEIT) }, enabled = laeuft == null) { Text(stringResource(R.string.krankheiten_pruefen)) }
            if (laeuft == Aufgabe.GESUNDHEIT) CircularProgressIndicator()
        }
        TextButton(onClick = { app.gehe(Ziel.Einstellungen) }) { Text(stringResource(R.string.dienst_wechseln)) }
    }

    ErkennungErgebnis.ausJson(b.erkennung)?.let { ErkennungKarte(app, p, it) }
    GesundheitErgebnis.ausJson(b.gesundheit)?.let { GesundheitKarte(it) }

    frage?.let { a ->
        var merken by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { frage = null },
            title = { Text(stringResource(R.string.internet_titel)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.internet_text, dienstName(dienstId), b.fotos.size.coerceAtMost(5)))
                    Row(Modifier.fillMaxWidth().clickable { merken = !merken }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(merken, { merken = it })
                        Text(stringResource(R.string.entscheidung_merken))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (merken) app.einstellungen.internetGemerkt = true
                    frage = null
                    starten(a)
                }) { Text(stringResource(R.string.senden)) }
            },
            dismissButton = { TextButton(onClick = { frage = null }) { Text(stringResource(R.string.lieber_nicht)) } },
        )
    }
    if (keinSchluessel) AlertDialog(
        onDismissRequest = { keinSchluessel = false },
        title = { Text(stringResource(R.string.schluessel_fehlt_titel)) },
        text = { Text(stringResource(R.string.schluessel_fehlt_text, dienstName(dienstId))) },
        confirmButton = {
            TextButton(onClick = { keinSchluessel = false; app.gehe(Ziel.Anleitung(dienstId)) }) { Text(stringResource(R.string.anleitung_zeigen)) }
        },
        dismissButton = {
            TextButton(onClick = { keinSchluessel = false; app.gehe(Ziel.Einstellungen) }) { Text(stringResource(R.string.einstellungen)) }
        },
    )
    fehler?.let {
        AlertDialog(onDismissRequest = { fehler = null }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { fehler = null }) { Text("OK") } })
    }
}

fun fehlerText(context: Context, e: DienstFehler): String = when (e.grund) {
    DienstFehler.Grund.KEIN_SCHLUESSEL -> context.getString(R.string.schluessel_fehlt_titel)
    DienstFehler.Grund.SCHLUESSEL_FALSCH -> context.getString(R.string.fehler_schluessel)
    DienstFehler.Grund.LIMIT -> context.getString(R.string.fehler_limit)
    DienstFehler.Grund.NICHT_ERKANNT -> context.getString(R.string.fehler_nicht_erkannt)
    DienstFehler.Grund.NETZ -> context.getString(R.string.fehler_netz)
    DienstFehler.Grund.ANTWORT -> context.getString(R.string.fehler_antwort) + (e.detail?.let { "\n$it" } ?: "")
}

private fun prozent(p: Double) = "${(p * 100).roundToInt()} %"

@Composable
private fun ErkennungKarte(app: AppZustand, p: Pflanze, e: ErkennungErgebnis) {
    val links = LocalUriHandler.current
    val erster = e.vorschlaege.firstOrNull() ?: return
    var mehr by remember { mutableStateOf(false) }
    Karte {
        Text(stringResource(R.string.erkannt_als), style = MaterialTheme.typography.labelMedium)
        Text(erster.namen.firstOrNull() ?: erster.name, style = MaterialTheme.typography.titleLarge)
        if (erster.namen.isNotEmpty()) Text(erster.name, style = MaterialTheme.typography.bodyMedium)
        Zeile(stringResource(R.string.sicherheit), prozent(erster.wahrscheinlichkeit))
        erster.familie?.let { Zeile(stringResource(R.string.familie), it) }
        if (erster.wahrscheinlichkeit < 0.3) Text(stringResource(R.string.unsicher_hinweis), color = Warnorange,
            style = MaterialTheme.typography.bodySmall)
        Details(erster)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val name = erster.namen.firstOrNull() ?: erster.name
            if (p.art != name) OutlinedButton(onClick = {
                app.artUebernehmen(p, name)
            }) { Text(stringResource(R.string.uebernehmen)) }
            erster.link?.let { l -> TextButton(onClick = { links.openUri(l) }) { Text(stringResource(R.string.mehr_erfahren)) } }
        }
        if (e.vorschlaege.size > 1) {
            TextButton(onClick = { mehr = !mehr }) {
                Text(stringResource(if (mehr) R.string.weniger else R.string.andere_vorschlaege, e.vorschlaege.size - 1))
            }
            if (mehr) e.vorschlaege.drop(1).forEach { v ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.namen.firstOrNull() ?: v.name, fontWeight = FontWeight.Medium)
                        if (v.namen.isNotEmpty()) Text(v.name, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(prozent(v.wahrscheinlichkeit))
                    v.link?.let { l -> TextButton(onClick = { links.openUri(l) }) { Text("↗") } }
                }
            }
        }
        Text(
            stringResource(if (e.dienst == "plantid") R.string.quelle_plantid else R.string.quelle_plantnet) +
                (e.rest?.let { " · " + restText(it) } ?: ""),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun restText(n: Int) = stringResource(R.string.rest_heute, n)

@Composable
private fun Details(v: Vorschlag) {
    var offen by remember { mutableStateOf(false) }
    val teile = listOfNotNull(
        v.beschreibung?.let { R.string.d_beschreibung to it },
        v.giessen?.let { R.string.d_giessen to it },
        v.licht?.let { R.string.d_licht to it },
        v.boden?.let { R.string.d_boden to it },
        v.giftig?.let { R.string.d_giftig to it },
    )
    if (teile.isEmpty()) return
    TextButton(onClick = { offen = !offen }) { Text(stringResource(if (offen) R.string.weniger_infos else R.string.mehr_infos)) }
    if (offen) teile.forEach { (titel, text) ->
        Text(stringResource(titel), style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun GesundheitKarte(g: GesundheitErgebnis) {
    Karte {
        Text(stringResource(R.string.gesundheit_titel), style = MaterialTheme.typography.titleMedium)
        g.gesund?.let { Zeile(stringResource(R.string.wirkt_gesund_zu), prozent(it)) }
        if (g.probleme.isEmpty()) Text(stringResource(R.string.keine_probleme))
        g.probleme.forEach { ProblemZeile(it) }
        Text(stringResource(R.string.gesundheit_hinweis), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(if (g.dienst == "plantid") R.string.quelle_plantid else R.string.quelle_plantnet),
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ProblemZeile(pr: Problem) {
    val links = LocalUriHandler.current
    var offen by remember { mutableStateOf(false) }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().clickable { offen = !offen }, verticalAlignment = Alignment.CenterVertically) {
        Text(pr.name, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(8.dp))
        Text(prozent(pr.wahrscheinlichkeit))
    }
    if (offen) {
        pr.beschreibung?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        pr.vorbeugung?.let { Text(stringResource(R.string.vorbeugung), style = MaterialTheme.typography.titleSmall); Text(it) }
        pr.biologisch?.let { Text(stringResource(R.string.biologisch), style = MaterialTheme.typography.titleSmall); Text(it) }
        pr.chemisch?.let { Text(stringResource(R.string.chemisch), style = MaterialTheme.typography.titleSmall); Text(it) }
        pr.link?.let { l -> TextButton(onClick = { links.openUri(l) }) { Text(stringResource(R.string.mehr_erfahren)) } }
        if (pr.beschreibung == null && pr.link == null) Text(stringResource(R.string.keine_details), style = MaterialTheme.typography.bodySmall)
    }
}
