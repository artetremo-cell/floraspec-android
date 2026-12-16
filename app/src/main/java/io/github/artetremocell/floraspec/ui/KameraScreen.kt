// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import io.github.artetremocell.floraspec.R
import io.github.artetremocell.floraspec.analyse.ReferenzArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

const val GROSS_AB_PROZENT = 35.0       // ab diesem Bildanteil bittet FloraSpec um weitere Winkel

@Composable
fun winkelName(w: String): String = stringResource(
    when (w) {
        "vorne" -> R.string.winkel_vorne
        "seite" -> R.string.winkel_seite
        else -> R.string.winkel_oben
    }
)

@Composable
fun KameraScreen(app: AppZustand, pflanzeId: String) {
    val context = LocalContext.current
    val e = app.entwurf
    val p = remember(pflanzeId) { app.pflanze(pflanzeId) }
    if (e == null || p == null) {
        LaunchedEffect(Unit) { app.zurueck() }
        return
    }
    var erlaubt by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt = it }
    LaunchedEffect(Unit) { if (!erlaubt) anfrage.launch(Manifest.permission.CAMERA) }

    val scope = rememberCoroutineScope()
    var beschaeftigt by remember { mutableStateOf(false) }
    var grossFrage by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf<String?>(null) }
    val referenz = ReferenzArt.von(p.referenz)
    val winkel = e.naechsterWinkel()

    val textFehlerAuswertung = stringResource(R.string.fehler_auswertung)
    val textFehlerFoto = stringResource(R.string.fehler_foto)

    fun speichern() {
        beschaeftigt = true
        scope.launch {
            val b = withContext(Dispatchers.Default) { app.entwurfSpeichern(e) }
            beschaeftigt = false
            if (b != null) app.ersetze(Ziel.Befund(p.id, b.id)) else fehler = textFehlerAuswertung
        }
    }

    // Nach jedem Foto (und ggf. Referenz-Markierung) hierher zurück: große Pflanze? alles fotografiert?
    LaunchedEffect(e.fotos.size, e.fotos.lastOrNull()?.markiert) {
        if (e.fotos.isEmpty()) return@LaunchedEffect
        if (referenz != null && !e.fotos.last().markiert) {
            // Referenz noch nicht markiert → Markierungsbildschirm (kommt nach dem Markieren zurück)
            app.gehe(Ziel.Referenz(p.id, e.fotos.lastIndex))
            return@LaunchedEffect
        }
        if (e.fotos.size == 1 && e.winkel.size == 1 && !e.grossGefragt) {
            e.grossGefragt = true
            val erste = e.fotos.first()
            val anteil = withContext(Dispatchers.Default) {
                Bilder.auswerten(File(app.speicher.ordner(p.id), erste.datei), erste.marke)?.befund?.anteilProzent ?: 0.0
            }
            if (anteil >= GROSS_AB_PROZENT) { grossFrage = true; return@LaunchedEffect }
        }
        if (e.naechsterWinkel() == null) speichern()
    }

    val lux = rememberLichtsensor(context)
    // Alternativ: vorhandenes Foto aus der Galerie (dann ohne Lichtmessung – das Licht von damals kennt FloraSpec nicht)
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val w = e.naechsterWinkel()
        if (uri == null || w == null) return@rememberLauncherForActivityResult
        beschaeftigt = true
        scope.launch {
            val ziel = File(app.speicher.ordner(p.id), "f_${System.currentTimeMillis()}_$w.jpg")
            val ok = withContext(Dispatchers.IO) {
                try {
                    val roh = File(context.cacheDir, "galerie_${System.currentTimeMillis()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { ein -> roh.outputStream().use { ein.copyTo(it) } } ?: error("leer")
                    Bilder.normalisieren(roh, ziel); true
                } catch (ex: Exception) { false }
            }
            beschaeftigt = false
            if (ok) e.fotos.add(EntwurfFoto(ziel.name, w)) else fehler = textFehlerFoto
        }
    }
    val besitzer = LocalLifecycleOwner.current
    val steuerung = remember {
        LifecycleCameraController(context).apply { setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE) }
    }
    // Auslöser erst freigeben, wenn CameraX fertig ist (manche Handys brauchen dafür ein paar Sekunden)
    var kameraBereit by remember { mutableStateOf(false) }
    DisposableEffect(erlaubt) {
        if (erlaubt) {
            steuerung.bindToLifecycle(besitzer)
            steuerung.initializationFuture.addListener({ kameraBereit = true }, ContextCompat.getMainExecutor(context))
        }
        onDispose { steuerung.unbind() }
    }

    // Geisterbild: Foto des gleichen Winkels vom letzten Besuch
    val geistFoto = p.besuche.lastOrNull()?.fotos?.firstOrNull { it.winkel == winkel }
    val geist by produceState<Bitmap?>(null, geistFoto?.datei) {
        value = geistFoto?.let { withContext(Dispatchers.IO) { Bilder.laden(app.speicher.datei(p, it), 1000) } }
    }
    var geistAn by remember { mutableStateOf(true) }

    Seite(titel = p.name, app = app, scrollen = false) {
        if (e.beschnitt != KEIN_BESCHNITT) Text(
            stringResource(if (e.beschnitt == BESCHNITT_VORHER) R.string.kamera_beschnitt_vorher else R.string.kamera_beschnitt_nachher),
            style = MaterialTheme.typography.titleSmall, color = Warnorange,
        )
        if (winkel != null) {
            Text(
                stringResource(R.string.foto_x_von_y, e.fotos.size + 1, e.winkel.size, winkelName(winkel)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(when (winkel) {
                "vorne" -> R.string.tipp_vorne
                "seite" -> R.string.tipp_seite
                else -> R.string.tipp_oben
            }), style = MaterialTheme.typography.bodySmall)
        }
        if (referenz != null) Text(stringResource(R.string.referenz_ins_bild),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)

        // Vorschau füllt den Platz, der übrig ist – immer 3:4 wie das Foto, damit das Geisterbild genau passt
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(3f / 4f, matchHeightConstraintsFirst = true).clip(MaterialTheme.shapes.medium).background(Color.Black)) {
            if (erlaubt) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).apply { controller = steuerung; scaleType = PreviewView.ScaleType.FILL_CENTER } },
                    modifier = Modifier.fillMaxSize(),
                )
                if (geistAn) geist?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize().alpha(0.38f), contentScale = ContentScale.Crop)
                }
            } else {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.kamera_erlauben), color = Color.White)
                    Button(onClick = { anfrage.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.erlauben)) }
                }
            }
            if (beschaeftigt) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        }

        if (geist != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.geisterbild), Modifier.weight(1f))
            Switch(geistAn, { geistAn = it })
            TextButton(onClick = { app.gehe(Ziel.Anleitung("geisterbild")) }) { Text("?") }
        } else if (p.besuche.isEmpty()) {
            Text(stringResource(R.string.geist_erster_besuch), style = MaterialTheme.typography.bodySmall)
        }
        lux?.let { Text(stringResource(R.string.licht_jetzt, it.toInt()), style = MaterialTheme.typography.bodySmall) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { galerie.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !beschaeftigt && winkel != null,
            ) { Text(stringResource(R.string.aus_galerie)) }
            if (e.fotos.isNotEmpty() && winkel != null) {
                OutlinedButton(onClick = { speichern() }, enabled = !beschaeftigt) { Text(stringResource(R.string.fertig_ohne_rest)) }
            }
            FilledIconButton(
                onClick = {
                    beschaeftigt = true
                    e.lux = lux
                    ausloesen(context, steuerung, File(app.speicher.ordner(p.id), "f_${System.currentTimeMillis()}_$winkel.jpg")) { datei, f ->
                        beschaeftigt = false
                        if (datei != null && winkel != null) e.fotos.add(EntwurfFoto(datei.name, winkel)) else fehler = f
                    }
                },
                enabled = erlaubt && kameraBereit && !beschaeftigt && winkel != null,
                modifier = Modifier.size(76.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) { Text("●", style = MaterialTheme.typography.headlineLarge) }
        }
    }

    if (grossFrage) AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.gross_titel)) },
        text = { Text(stringResource(R.string.gross_text)) },
        confirmButton = {
            TextButton(onClick = {
                grossFrage = false
                e.winkel.add("vorne"); e.winkel.add("seite")
            }) { Text(stringResource(R.string.ja_weitere)) }
        },
        dismissButton = { TextButton(onClick = { grossFrage = false; speichern() }) { Text(stringResource(R.string.nein_reicht)) } },
    )
    fehler?.let {
        AlertDialog(onDismissRequest = { fehler = null }, confirmButton = { TextButton(onClick = { fehler = null }) { Text("OK") } },
            text = { Text(it) })
    }
}

private fun ausloesen(context: Context, steuerung: LifecycleCameraController, ziel: File, fertigRoh: (File?, String?) -> Unit) {
    // nur die erste Rückmeldung zählt; meldet sich die Kamera nicht, gibt die Zeitgrenze den Auslöser wieder frei
    val erledigt = java.util.concurrent.atomic.AtomicBoolean(false)
    val fertig: (File?, String?) -> Unit = { d, f -> if (erledigt.compareAndSet(false, true)) fertigRoh(d, f) }
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
        { fertig(null, context.getString(R.string.kamera_haengt)) }, 20_000)
    val roh = File(context.cacheDir, "roh_${System.currentTimeMillis()}.jpg")
    if (steuerung.cameraInfo == null) {   // Kamera (noch) nicht verfügbar – nicht abstürzen
        fertig(null, context.getString(R.string.kamera_nicht_bereit)); return
    }
    try { steuerung.takePicture(
        ImageCapture.OutputFileOptions.Builder(roh).build(),
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                if (erledigt.get()) { roh.delete(); return }
                Thread {
                    val ok = try { Bilder.normalisieren(roh, ziel); true } catch (e: Exception) { false }
                    ContextCompat.getMainExecutor(context).execute {
                        if (ok) fertig(ziel, null) else fertig(null, context.getString(R.string.fehler_foto))
                    }
                }.start()
            }

            override fun onError(exception: ImageCaptureException) {
                roh.delete()
                fertig(null, context.getString(R.string.fehler_foto) + "\n" + exception.message)
            }
        },
    ) } catch (e: IllegalStateException) {
        fertig(null, context.getString(R.string.kamera_nicht_bereit))
    }
}

/** Lichtsensor des Handys in Lux (null, wenn keiner eingebaut ist). */
@Composable
fun rememberLichtsensor(context: Context): Float? {
    var wert by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        val hoerer = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { wert = event.values[0] }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(hoerer, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(hoerer) }
    }
    return wert
}
