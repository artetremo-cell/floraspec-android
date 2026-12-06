// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.BuildConfig
import io.github.artetremocell.floraspec.R

@Composable
fun EinstellungenScreen(app: AppZustand) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    var dienst by remember { mutableStateOf(app.einstellungen.dienst) }
    var gemerkt by remember { mutableStateOf(app.einstellungen.internetGemerkt) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val ok = try {
                context.contentResolver.openOutputStream(uri)?.use { Referenzkarte.schreiben(context, it) } != null
            } catch (e: Exception) { false }
            Toast.makeText(context, if (ok) R.string.pdf_gespeichert else R.string.pdf_fehler, Toast.LENGTH_LONG).show()
        }
    }

    Seite(titel = stringResource(R.string.einstellungen), app = app) {
        Karte {
            Text(stringResource(R.string.erkennungsdienst), style = MaterialTheme.typography.titleMedium)
            listOf("plantnet" to R.string.dienst_plantnet_kurz, "plantid" to R.string.dienst_plantid_kurz).forEach { (id, kurz) ->
                Row(
                    Modifier.fillMaxWidth().selectable(dienst == id, onClick = { dienst = id; app.einstellungen.dienst = id }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(dienst == id, null)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(dienstName(id), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(kurz), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        SchluesselKarte(app, "plantnet")
        SchluesselKarte(app, "plantid")

        Karte {
            Text(stringResource(R.string.internet), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ohne_nachfrage), Modifier.weight(1f))
                Switch(gemerkt, { gemerkt = it; app.einstellungen.internetGemerkt = it })
            }
            Text(stringResource(R.string.ohne_nachfrage_text), style = MaterialTheme.typography.bodySmall)
        }

        Karte {
            Text(stringResource(R.string.referenzkarte), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.referenzkarte_text), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { pdf.launch("floraspec-referenzkarte.pdf") }) { Text(stringResource(R.string.pdf_speichern)) }
        }

        Karte {
            Text(stringResource(R.string.anleitungen), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { app.gehe(Ziel.Hilfe) }) { Text(stringResource(R.string.alle_anleitungen)) }
            TextButton(onClick = {
                app.einstellungen.anleitungenZuruecksetzen()
                Toast.makeText(context, R.string.anleitungen_zurueckgesetzt, Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.anleitungen_wieder)) }
        }

        Karte {
            Text(stringResource(R.string.ueber), style = MaterialTheme.typography.titleMedium)
            Zeile(stringResource(R.string.version), BuildConfig.VERSION_NAME)
            Text(stringResource(R.string.ueber_text), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { links.openUri("https://github.com/artetremo-cell/floraspec-android") }) { Text("GitHub") }
        }
    }
}

@Composable
private fun SchluesselKarte(app: AppZustand, dienst: String) {
    var vorhanden by remember { mutableStateOf(app.einstellungen.schluessel(dienst) != null) }
    var eingabe by remember { mutableStateOf("") }
    var bearbeiten by remember { mutableStateOf(false) }
    Karte {
        Text(stringResource(R.string.schluessel_fuer, dienstName(dienst)), style = MaterialTheme.typography.titleMedium)
        if (vorhanden && !bearbeiten) {
            Text(stringResource(R.string.schluessel_gespeichert))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { bearbeiten = true }) { Text(stringResource(R.string.aendern)) }
                TextButton(onClick = { app.einstellungen.schluesselSetzen(dienst, null); vorhanden = false }) {
                    Text(stringResource(R.string.entfernen), color = Warnrot)
                }
            }
        } else {
            OutlinedTextField(
                eingabe, { eingabe = it.trim() },
                label = { Text(stringResource(R.string.api_schluessel)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    app.einstellungen.schluesselSetzen(dienst, eingabe); vorhanden = eingabe.isNotBlank(); eingabe = ""; bearbeiten = false
                }, enabled = eingabe.length >= 8) { Text(stringResource(R.string.speichern)) }
                if (bearbeiten) TextButton(onClick = { bearbeiten = false; eingabe = "" }) { Text(stringResource(R.string.abbrechen)) }
            }
        }
        TextButton(onClick = { app.gehe(Ziel.Anleitung(dienst)) }, modifier = Modifier.padding(0.dp)) {
            Text(stringResource(R.string.wie_bekomme_ich, dienstName(dienst)))
        }
    }
}
