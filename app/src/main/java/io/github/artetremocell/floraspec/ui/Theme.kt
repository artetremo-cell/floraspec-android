// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R

val FloraSpecGruen = Color(0xFF2F9E4A)
val FloraSpecDunkel = Color(0xFF173F26)
val FloraSpecHell = Color(0xFF8EE06A)
val FloraSpecAkzent = Color(0xFFC6F36B)
val Warnorange = Color(0xFFE08A00)
val Warnrot = Color(0xFFD03A2F)

private val hell = lightColorScheme(
    primary = FloraSpecGruen, onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F2D0), onPrimaryContainer = FloraSpecDunkel,
    secondary = FloraSpecDunkel, onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F4D5), onSecondaryContainer = FloraSpecDunkel,
    tertiary = Color(0xFF5E7D1E),
    background = Color(0xFFF8FBF5), surface = Color(0xFFF8FBF5),
)
private val dunkel = darkColorScheme(
    primary = FloraSpecHell, onPrimary = FloraSpecDunkel,
    primaryContainer = Color(0xFF235C33), onPrimaryContainer = Color(0xFFD5F2D0),
    secondary = FloraSpecAkzent, onSecondary = FloraSpecDunkel,
    secondaryContainer = Color(0xFF2C4A2F), onSecondaryContainer = Color(0xFFE6F4D5),
    tertiary = FloraSpecAkzent,
    background = Color(0xFF0F1A12), surface = Color(0xFF0F1A12),
)

@Composable
fun FloraSpecTheme(inhalt: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dunkel else hell, content = inhalt)
}

/** Grundgerüst jedes Bildschirms: Titelleiste mit Zurück + Inhalt mit Insets (Edge-to-Edge ab Android 15). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Seite(
    titel: String,
    app: AppZustand?,
    aktionen: @Composable () -> Unit = {},
    knopf: @Composable () -> Unit = {},
    scrollen: Boolean = true,
    inhalt: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titel) },
                navigationIcon = {
                    if (app != null && app.stapel.size > 1) {
                        IconButton(onClick = { app.zurueckTaste() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.zurueck))
                        }
                    }
                },
                actions = { Row { aktionen() } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        },
        floatingActionButton = knopf,
    ) { innen: PaddingValues ->
        val m = Modifier.fillMaxSize().padding(innen)
        Column(
            modifier = (if (scrollen) m.verticalScroll(rememberScrollState()) else m).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = inhalt,
        )
    }
}

@Composable
fun Karte(modifier: Modifier = Modifier, farbe: Color? = null, inhalt: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = if (farbe != null) CardDefaults.cardColors(containerColor = farbe) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = inhalt)
    }
}

@Composable
fun Zeile(links: String, rechts: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(links, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Text(rechts, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
