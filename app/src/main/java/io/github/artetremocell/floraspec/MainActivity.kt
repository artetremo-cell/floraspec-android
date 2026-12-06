// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.artetremocell.floraspec.ui.AnleitungScreen
import io.github.artetremocell.floraspec.ui.AppZustand
import io.github.artetremocell.floraspec.ui.BefundScreen
import io.github.artetremocell.floraspec.ui.EinstellungenScreen
import io.github.artetremocell.floraspec.ui.HilfeScreen
import io.github.artetremocell.floraspec.ui.KameraScreen
import io.github.artetremocell.floraspec.ui.PflanzeScreen
import io.github.artetremocell.floraspec.ui.ProfilScreen
import io.github.artetremocell.floraspec.ui.FloraSpecTheme
import io.github.artetremocell.floraspec.ui.ReferenzScreen
import io.github.artetremocell.floraspec.ui.StartScreen
import io.github.artetremocell.floraspec.ui.Ziel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Ab Android 15 zeichnet jede App hinter die Systemleisten – alle Bildschirme berücksichtigen die Insets
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { FloraSpecTheme { FloraSpecApp() } }
    }
}

@Composable
fun FloraSpecApp() {
    val context = LocalContext.current
    val app = remember { AppZustand(context.applicationContext) }
    BackHandler(enabled = app.stapel.size > 1) { app.zurueckTaste() }
    when (val z = app.oben) {
        Ziel.Start -> StartScreen(app)
        is Ziel.PflanzeZeigen -> PflanzeScreen(app, z.id)
        is Ziel.Kamera -> KameraScreen(app, z.pflanzeId)
        is Ziel.Referenz -> ReferenzScreen(app, z.pflanzeId, z.fotoIndex)
        is Ziel.Befund -> BefundScreen(app, z.pflanzeId, z.besuchId)
        Ziel.Einstellungen -> EinstellungenScreen(app)
        is Ziel.Anleitung -> AnleitungScreen(app, z.thema)
        Ziel.Hilfe -> HilfeScreen(app)
        is Ziel.ProfilZeigen -> ProfilScreen(app, z.profilId)
    }
}
