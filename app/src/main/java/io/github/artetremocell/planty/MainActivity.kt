// Planty – https://github.com/artetremo-cell/planty-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.planty

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.artetremocell.planty.ui.AnleitungScreen
import io.github.artetremocell.planty.ui.AppZustand
import io.github.artetremocell.planty.ui.BefundScreen
import io.github.artetremocell.planty.ui.EinstellungenScreen
import io.github.artetremocell.planty.ui.HilfeScreen
import io.github.artetremocell.planty.ui.KameraScreen
import io.github.artetremocell.planty.ui.PflanzeScreen
import io.github.artetremocell.planty.ui.ProfilScreen
import io.github.artetremocell.planty.ui.PlantyTheme
import io.github.artetremocell.planty.ui.ReferenzScreen
import io.github.artetremocell.planty.ui.StartScreen
import io.github.artetremocell.planty.ui.Ziel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Ab Android 15 zeichnet jede App hinter die Systemleisten – alle Bildschirme berücksichtigen die Insets
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { PlantyTheme { PlantyApp() } }
    }
}

@Composable
fun PlantyApp() {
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
