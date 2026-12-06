// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Speicher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StartScreen(app: AppZustand) {
    val version by app.version
    val pflanzen = remember(version) { app.speicher.alle() }
    var neu by rememberSaveable { mutableStateOf(false) }
    var willkommen by remember { mutableStateOf(!app.einstellungen.gesehen("willkommen")) }

    Seite(
        titel = stringResource(R.string.stippvisite),
        app = app,
        aktionen = {
            IconButton(onClick = { app.gehe(Ziel.Hilfe) }) { Icon(Icons.Filled.Info, stringResource(R.string.hilfe)) }
            IconButton(onClick = { app.gehe(Ziel.Einstellungen) }) { Icon(Icons.Filled.Settings, stringResource(R.string.einstellungen)) }
        },
        knopf = {
            ExtendedFloatingActionButton(
                onClick = { neu = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.neue_pflanze)) },
            )
        },
    ) {
        if (willkommen || pflanzen.isEmpty()) {
            Karte(farbe = MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(R.string.willkommen_titel), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.willkommen_text))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { app.gehe(Ziel.Anleitung("stippvisite")) }) { Text(stringResource(R.string.so_gehts)) }
                    if (pflanzen.isNotEmpty()) TextButton(onClick = {
                        app.einstellungen.alsGesehen("willkommen"); willkommen = false
                    }) { Text(stringResource(R.string.ausblenden)) }
                }
            }
        }
        pflanzen.forEach { p -> PflanzenKarte(app, p) }
        Spacer(Modifier.height(88.dp))           // Platz für den schwebenden Knopf
    }

    if (neu) NeuePflanzeDialog(app, onFertig = { p ->
        neu = false
        if (p != null) {
            app.geaendert()
            app.gehe(Ziel.PflanzeZeigen(p.id))
            app.stippvisiteStarten(p)
        }
    })
}

@Composable
private fun PflanzenKarte(app: AppZustand, p: Pflanze) {
    val letzte = p.besuche.lastOrNull()
    val bild by produceState<Bitmap?>(null, p.id, letzte?.id) {
        value = withContext(Dispatchers.IO) {
            letzte?.fotos?.firstOrNull()?.let { Bilder.laden(app.speicher.datei(p, it), 240) }
        }
    }
    Karte(Modifier.clickable { app.gehe(Ziel.PflanzeZeigen(p.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer)) {
                bild?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                p.art?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(
                    if (letzte == null) stringResource(R.string.noch_kein_besuch)
                    else stringResource(R.string.letzter_besuch, DateUtils.getRelativeTimeSpanString(letzte.id).toString()),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            letzte?.let { UrteilPunkt(it.urteil) }
        }
    }
}

@Composable
fun UrteilPunkt(urteil: Int) {
    val farbe = when (urteil) {
        0 -> FloraSpecGruen
        1 -> Warnorange
        2 -> Warnrot
        else -> MaterialTheme.colorScheme.outline
    }
    Box(Modifier.size(14.dp).clip(CircleShape).background(farbe))
}

@Composable
fun referenzName(art: ReferenzArt?): String = stringResource(
    when (art) {
        null -> R.string.ref_ohne
        ReferenzArt.KARTE -> R.string.ref_karte
        ReferenzArt.BANKKARTE -> R.string.ref_bankkarte
        ReferenzArt.EURO_1 -> R.string.ref_euro1
        ReferenzArt.EURO_2 -> R.string.ref_euro2
        ReferenzArt.CENT_50 -> R.string.ref_cent50
        ReferenzArt.SCHEIN_5 -> R.string.ref_schein5
        ReferenzArt.SCHEIN_10 -> R.string.ref_schein10
        ReferenzArt.SCHEIN_20 -> R.string.ref_schein20
    }
)

/** Auswahl der Referenz (auch später in der Pflanzenansicht änderbar). */
@Composable
fun ReferenzAuswahl(gewaehlt: ReferenzArt?, onWahl: (ReferenzArt?) -> Unit) {
    Column {
        (listOf<ReferenzArt?>(null) + ReferenzArt.entries).forEach { art ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = art == gewaehlt, onClick = { onWahl(art) }).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = art == gewaehlt, onClick = null)
                Spacer(Modifier.width(8.dp))
                Text(referenzName(art))
            }
        }
    }
}

@Composable
private fun NeuePflanzeDialog(app: AppZustand, onFertig: (Pflanze?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var ref by rememberSaveable { mutableStateOf<String?>(null) }
    val standardName = stringResource(R.string.standard_name)
    AlertDialog(
        onDismissRequest = { onFertig(null) },
        title = { Text(stringResource(R.string.neue_pflanze)) },
        text = {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.name_der_pflanze)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.referenz_frage), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.referenz_kurz), style = MaterialTheme.typography.bodySmall)
                Box(Modifier.height(220.dp)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { ReferenzAuswahl(ReferenzArt.von(ref)) { ref = it?.schluessel } }
                }
                TextButton(onClick = { app.gehe(Ziel.Anleitung("referenz")) }) { Text(stringResource(R.string.was_ist_referenz)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = Pflanze(Speicher.neueId(), name.trim().ifBlank { standardName }, System.currentTimeMillis(), ref)
                app.speicher.speichern(p)
                onFertig(p)
            }) { Text(stringResource(R.string.los)) }
        },
        dismissButton = { TextButton(onClick = { onFertig(null) }) { Text(stringResource(R.string.abbrechen)) } },
    )
}
