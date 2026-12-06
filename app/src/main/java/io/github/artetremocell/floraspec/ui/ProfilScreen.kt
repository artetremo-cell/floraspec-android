// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Profil
import io.github.artetremocell.floraspec.daten.Profile
import io.github.artetremocell.floraspec.daten.Richtwerte

private fun von(r: ClosedFloatingPointRange<Double>, stellen: Int = 0, einheit: String = ""): String {
    val s = maxOf(stellen, if (r.start % 1.0 != 0.0 || r.endInclusive % 1.0 != 0.0) 1 else 0)
    return "${zahl(r.start, s)}–${zahl(r.endInclusive, s)}$einheit"
}

/** Karte auf der Pflanzenseite: gewähltes Profil, Vorschlag aus dem erkannten Namen, Auswahl. */
@Composable
fun ProfilKarte(app: AppZustand, p: Pflanze) {
    val profil = app.profil(p.profil)
    val vorschlag = if (profil == null) Profile.passend(p.art, app.profile()) else null
    var waehlen by remember { mutableStateOf(false) }
    Karte {
        Text(stringResource(R.string.profil), style = MaterialTheme.typography.labelMedium)
        Text(profil?.name ?: stringResource(R.string.kein_profil), style = MaterialTheme.typography.titleMedium)
        vorschlag?.let { v ->
            Text(stringResource(R.string.profil_vorschlag, v.name), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vorschlag?.let { v ->
                OutlinedButton(onClick = { app.speicher.speichern(p.copy(profil = v.id)); app.geaendert() }) {
                    Text(stringResource(R.string.uebernehmen))
                }
            }
            profil?.let { OutlinedButton(onClick = { app.gehe(Ziel.ProfilZeigen(it.id)) }) { Text(stringResource(R.string.profil_ansehen)) } }
            TextButton(onClick = { waehlen = true }) {
                Text(stringResource(if (profil == null) R.string.profil_waehlen else R.string.aendern))
            }
        }
    }
    if (waehlen) ProfilAuswahl(app.profile(), p.profil, onFertig = { waehlen = false }) { id ->
        app.speicher.speichern(p.copy(profil = id)); app.geaendert()
    }
}

@Composable
private fun ProfilAuswahl(profile: List<Profil>, aktuell: String?, onFertig: () -> Unit, onWahl: (String?) -> Unit) {
    var suche by remember { mutableStateOf("") }
    val q = suche.trim().lowercase()
    // Treffer im angezeigten Namen zuerst, dann über die weiteren Namen (z. B. botanisch oder englisch)
    val treffer = if (q.isEmpty()) profile else
        profile.filter { q in it.name.lowercase() } + profile.filter { pr -> q !in pr.name.lowercase() && pr.namen.any { q in it } }
    AlertDialog(
        onDismissRequest = onFertig,
        title = { Text(stringResource(R.string.profil_waehlen)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(suche, { suche = it.take(40) }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.profil_suchen)) }, modifier = Modifier.fillMaxWidth())
                Box(Modifier.height(340.dp)) {
                    LazyColumn {
                        if (q.isEmpty() && aktuell != null) item {
                            Text(stringResource(R.string.profil_keins), Modifier.fillMaxWidth()
                                .clickable { onWahl(null); onFertig() }.padding(vertical = 12.dp),
                                color = MaterialTheme.colorScheme.error)
                            HorizontalDivider()
                        }
                        if (treffer.isEmpty()) item {
                            Text(stringResource(R.string.profil_nichts_gefunden), style = MaterialTheme.typography.bodySmall)
                        }
                        items(treffer, key = { it.id }) { pr ->
                            Text(pr.name, Modifier.fillMaxWidth().clickable { onWahl(pr.id); onFertig() }.padding(vertical = 12.dp),
                                fontWeight = if (pr.id == aktuell) FontWeight.Bold else FontWeight.Normal,
                                color = if (pr.id == aktuell) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onFertig) { Text(stringResource(R.string.abbrechen)) } },
    )
}

/** Ein Profil mit allen Phasen und Richtwerten. */
@Composable
fun ProfilScreen(app: AppZustand, profilId: String) {
    val pr = remember(profilId) { app.profil(profilId) }
    if (pr == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { app.zurueck() }
        return
    }
    Seite(titel = pr.name, app = app) {
        Text(pr.beschreibung, style = MaterialTheme.typography.bodyMedium)
        if (pr.kaelte != null || pr.hitze != null) Karte {
            Zeile(stringResource(R.string.profil_grenzen),
                "${pr.kaelte?.let { zahl(it, 0) + " °C" } ?: "–"} / ${pr.hitze?.let { zahl(it, 0) + " °C" } ?: "–"}")
        }
        pr.phasen.forEach { ph ->
            Karte {
                Text(ph.name, style = MaterialTheme.typography.titleMedium)
                Werte(stringResource(R.string.profil_tag), ph.tag)
                ph.nacht?.let { Werte(stringResource(R.string.profil_nacht), it) }
                ph.licht?.let { Zeile("💡 " + stringResource(R.string.profil_licht), stringResource(R.string.profil_stunden, von(it))) }
            }
        }
        Text(stringResource(R.string.profil_vpd_info), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.profil_hinweis), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Werte(titel: String, w: Richtwerte) {
    Text((if (titel == stringResource(R.string.profil_nacht)) "🌙 " else "☀️ ") + titel,
        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
    Zeile(stringResource(R.string.profil_temp), von(w.temp, einheit = " °C"))
    Zeile(stringResource(R.string.profil_rlf), von(w.rlf, einheit = " %"))
    Zeile(stringResource(R.string.profil_vpd), von(w.vpd, 2, " kPa"))
}
