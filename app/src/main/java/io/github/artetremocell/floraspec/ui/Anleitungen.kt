// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.artetremocell.floraspec.R

/** Eine Anleitung: Titel, Schritte (Titel + Text), Links. Texte liegen in strings.xml (DE + EN). */
data class Anleitung(val thema: String, val titel: Int, val schritte: List<Pair<Int, Int>>, val links: List<Pair<Int, String>> = emptyList())

val ANLEITUNGEN = listOf(
    Anleitung("stippvisite", R.string.a_stipp_titel, listOf(
        R.string.a_stipp_1t to R.string.a_stipp_1, R.string.a_stipp_2t to R.string.a_stipp_2,
        R.string.a_stipp_3t to R.string.a_stipp_3, R.string.a_stipp_4t to R.string.a_stipp_4,
        R.string.a_stipp_5t to R.string.a_stipp_5,
    )),
    Anleitung("geisterbild", R.string.a_geist_titel, listOf(
        R.string.a_geist_1t to R.string.a_geist_1, R.string.a_geist_2t to R.string.a_geist_2,
        R.string.a_geist_3t to R.string.a_geist_3,
    )),
    Anleitung("referenz", R.string.a_ref_titel, listOf(
        R.string.a_ref_1t to R.string.a_ref_1, R.string.a_ref_2t to R.string.a_ref_2,
        R.string.a_ref_3t to R.string.a_ref_3, R.string.a_ref_4t to R.string.a_ref_4,
        R.string.a_ref_5t to R.string.a_ref_5,
    )),
    Anleitung("plantnet", R.string.a_pn_titel, listOf(
        R.string.a_pn_1t to R.string.a_pn_1, R.string.a_pn_2t to R.string.a_pn_2,
        R.string.a_pn_3t to R.string.a_pn_3, R.string.a_pn_4t to R.string.a_pn_4,
    ), listOf(
        R.string.l_pn_konto to "https://my.plantnet.org/signup",
        R.string.l_pn_anmelden to "https://my.plantnet.org/login",
        R.string.l_preise to "https://my.plantnet.org/pricing",
        R.string.l_bedingungen to "https://my.plantnet.org/terms_of_use",
    )),
    Anleitung("plantid", R.string.a_pi_titel, listOf(
        R.string.a_pi_1t to R.string.a_pi_1, R.string.a_pi_2t to R.string.a_pi_2,
        R.string.a_pi_3t to R.string.a_pi_3, R.string.a_pi_4t to R.string.a_pi_4,
    ), listOf(
        R.string.l_pi_konto to "https://admin.kindwise.com/signup",
        R.string.l_pi_info to "https://www.kindwise.com/plant-id",
        R.string.l_preise to "https://www.kindwise.com/pricing",
    )),
    Anleitung("datenschutz", R.string.a_ds_titel, listOf(
        R.string.a_ds_1t to R.string.a_ds_1, R.string.a_ds_2t to R.string.a_ds_2, R.string.a_ds_3t to R.string.a_ds_3,
    )),
)

@Composable
fun AnleitungScreen(app: AppZustand, thema: String) {
    val a = ANLEITUNGEN.firstOrNull { it.thema == thema } ?: ANLEITUNGEN.first()
    val links = LocalUriHandler.current
    LaunchedEffect(thema) { app.einstellungen.alsGesehen(thema) }
    Seite(titel = stringResource(a.titel), app = app) {
        Skizze(thema)
        a.schritte.forEachIndexed { i, (t, text) ->
            Text("${i + 1}. " + stringResource(t), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        }
        if (a.links.isNotEmpty()) {
            HorizontalDivider()
            Text(stringResource(R.string.links), style = MaterialTheme.typography.titleMedium)
            a.links.forEach { (name, url) ->
                TextButton(onClick = { links.openUri(url) }) { Text(stringResource(name) + "  ↗") }
            }
        }
        if (thema == "plantnet" || thema == "plantid") {
            Button(onClick = { app.zurueck(); if (app.oben != Ziel.Einstellungen) app.gehe(Ziel.Einstellungen) }) {
                Text(stringResource(R.string.zu_den_einstellungen))
            }
        }
        Button(onClick = { app.zurueck() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.verstanden)) }
    }
}

@Composable
fun HilfeScreen(app: AppZustand) {
    Seite(titel = stringResource(R.string.hilfe), app = app) {
        ANLEITUNGEN.forEach { a ->
            Row(Modifier.fillMaxWidth().clickable { app.gehe(Ziel.Anleitung(a.thema)) }.padding(vertical = 12.dp)) {
                Text(stringResource(a.titel), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()
        }
    }
}

/** Kleine Zeichnungen zu den Anleitungen. */
@Composable
private fun Skizze(thema: String) {
    val gruen = FloraSpecGruen
    val hell = FloraSpecHell
    val rand = MaterialTheme.colorScheme.onSurface
    if (thema !in setOf("stippvisite", "geisterbild", "referenz")) return
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val m = Offset(size.width / 2, size.height / 2)
        when (thema) {
            "geisterbild" -> {
                pflanze(m + Offset(-18f, 6f), 0.9f, hell.copy(alpha = 0.45f))
                pflanze(m, 1f, gruen)
                rahmen(rand)
            }
            "referenz" -> {
                pflanze(m + Offset(-size.width * 0.12f, 0f), 1f, gruen)
                val k = 46.dp.toPx()
                val kx = m.x + size.width * 0.14f
                drawRect(Color.Black, Offset(kx, m.y - k / 2), Size(k, k))
                drawRect(Color.White, Offset(kx + k / 5, m.y - k / 2 + k / 5), Size(k * 3 / 5, k * 3 / 5))
                drawRect(Color.Black, Offset(kx + 2 * k / 5, m.y - k / 2 + 2 * k / 5), Size(k / 5, k / 5))
                drawCircle(Color(0xFFC9A227), 14.dp.toPx(), Offset(kx + k + 30.dp.toPx(), m.y + 10.dp.toPx()))
                rahmen(rand)
            }
            else -> {
                val b = 70.dp.toPx(); val h = 130.dp.toPx()
                drawRoundRect(rand, Offset(m.x - b / 2, m.y - h / 2), Size(b, h), androidx.compose.ui.geometry.CornerRadius(12f), style = Stroke(4f))
                pflanze(m, 0.7f, gruen)
            }
        }
    }
}

private fun DrawScope.rahmen(farbe: Color) {
    val b = size.height * 0.95f * 4 / 3
    drawRect(farbe, Offset(size.width / 2 - b / 2, size.height * 0.025f), Size(b, size.height * 0.95f), style = Stroke(3f))
}

private fun DrawScope.pflanze(mitte: Offset, s: Float, farbe: Color) {
    val r = 48.dp.toPx() * s
    for (winkel in listOf(-60f, 0f, 60f, 180f, 120f, 240f)) {
        val rad = Math.toRadians(winkel.toDouble())
        val spitze = mitte + Offset((kotlin.math.cos(rad) * r).toFloat(), (kotlin.math.sin(rad) * r).toFloat())
        val quer = Offset((-kotlin.math.sin(rad) * r * 0.3).toFloat(), (kotlin.math.cos(rad) * r * 0.3).toFloat())
        val p = Path().apply {
            moveTo(mitte.x, mitte.y)
            quadraticTo((mitte.x + spitze.x) / 2 + quer.x, (mitte.y + spitze.y) / 2 + quer.y, spitze.x, spitze.y)
            quadraticTo((mitte.x + spitze.x) / 2 - quer.x, (mitte.y + spitze.y) / 2 - quer.y, mitte.x, mitte.y)
        }
        drawPath(p, farbe)
    }
}
