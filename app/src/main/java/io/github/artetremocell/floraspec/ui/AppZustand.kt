// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.ui

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import io.github.artetremocell.floraspec.analyse.Analyse
import io.github.artetremocell.floraspec.analyse.ReferenzMarke
import io.github.artetremocell.floraspec.daten.Besuch
import io.github.artetremocell.floraspec.daten.Einstellungen
import io.github.artetremocell.floraspec.daten.Foto
import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Profil
import io.github.artetremocell.floraspec.daten.Profile
import org.json.JSONObject
import io.github.artetremocell.floraspec.daten.Speicher

/** Wohin die App gerade zeigt. Ein Stapel – „Zurück“ nimmt das oberste weg. */
sealed interface Ziel {
    data object Start : Ziel
    data class PflanzeZeigen(val id: String) : Ziel
    data class Kamera(val pflanzeId: String) : Ziel
    data class Referenz(val pflanzeId: String, val fotoIndex: Int) : Ziel
    data class Befund(val pflanzeId: String, val besuchId: Long) : Ziel
    data object Einstellungen : Ziel
    data class Anleitung(val thema: String) : Ziel
    data object Hilfe : Ziel
    data class ProfilZeigen(val profilId: String) : Ziel
}

/** Eine Stippvisite, die gerade aufgenommen wird (noch nicht gespeichert). */
class Entwurf(val pflanzeId: String, startWinkel: List<String>) {
    val winkel = mutableStateListOf<String>().apply { addAll(startWinkel) }
    val fotos = mutableStateListOf<EntwurfFoto>()
    var lux: Float? = null
    var grossGefragt = false
    fun naechsterWinkel(): String? = winkel.getOrNull(fotos.size)
}

/** markiert = Referenz markiert oder übersprungen (bei Pflanzen ohne Referenz egal). */
data class EntwurfFoto(val datei: String, val winkel: String, val marke: ReferenzMarke? = null, val markiert: Boolean = false)

class AppZustand(private val context: Context) {
    val speicher = Speicher(context.filesDir)
    val einstellungen = Einstellungen(context)
    val stapel = mutableStateListOf<Ziel>(Ziel.Start)
    var entwurf: Entwurf? = null
    /** Zählt hoch, wenn sich gespeicherte Daten ändern – Bildschirme laden dann neu. */
    val version = mutableStateOf(0)

    val oben: Ziel get() = stapel.last()
    fun gehe(z: Ziel) { stapel.add(z) }
    /** Zurück-Taste/-Pfeil: Kamera verwirft die angefangene Stippvisite, Referenz zählt als übersprungen. */
    fun zurueckTaste() {
        when (val z = oben) {
            is Ziel.Kamera -> { entwurf?.let { verwerfen(it) }; zurueck() }
            is Ziel.Referenz -> {
                entwurf?.fotos?.let { f -> f.getOrNull(z.fotoIndex)?.let { f[z.fotoIndex] = it.copy(markiert = true) } }
                zurueck()
            }
            else -> zurueck()
        }
    }

    fun zurueck(): Boolean = if (stapel.size > 1) { stapel.removeAt(stapel.lastIndex); true } else false
    /** Ersetzt das oberste Ziel (z. B. Kamera → Befund, damit „Zurück“ nicht zur Kamera führt). */
    fun ersetze(z: Ziel) { stapel[stapel.lastIndex] = z }
    fun zurueckBis(pred: (Ziel) -> Boolean) {
        while (stapel.size > 1 && !pred(stapel.last())) stapel.removeAt(stapel.lastIndex)
    }
    fun geaendert() { version.value++ }

    fun pflanze(id: String): Pflanze? = speicher.lesen(id)

    private var profilCache: Pair<String, List<Profil>>? = null
    /** Mitgelieferte Pflanzenprofile in der Sprache des Handys, alphabetisch – keine Pflanze vorn. */
    fun profile(): List<Profil> {
        val sprache = Profile.sprache()
        profilCache?.let { (s, l) -> if (s == sprache) return l }
        val liste = (context.assets.list(Profile.ORDNER) ?: emptyArray()).filter { it.endsWith(".json") }.mapNotNull { n ->
            try {
                Profile.ausJson(JSONObject(context.assets.open("${Profile.ORDNER}/$n").bufferedReader().use { it.readText() }), sprache)
            } catch (e: Exception) { null }
        }.sortedBy { it.name.lowercase() }
        profilCache = sprache to liste
        return liste
    }
    fun profil(id: String?): Profil? = id?.let { i -> profile().firstOrNull { it.id == i } }

    /** Erkannten Namen übernehmen; passt er zu einem Profil und ist noch keins gewählt, wird es gleich gesetzt. */
    fun artUebernehmen(p: Pflanze, art: String) {
        val akt = pflanze(p.id) ?: return
        speicher.speichern(akt.copy(art = art, profil = akt.profil ?: Profile.passend(art, profile())?.id))
        geaendert()
    }

    /** Stippvisite starten: gleiche Winkel wie beim letzten Mal, sonst nur „oben“. */
    fun stippvisiteStarten(p: Pflanze) {
        entwurf?.let { verwerfen(it) }
        val letzte = p.besuche.lastOrNull()?.fotos?.map { it.winkel }?.distinct()
        entwurf = Entwurf(p.id, (letzte?.takeIf { it.isNotEmpty() } ?: listOf("oben")))
        gehe(Ziel.Kamera(p.id))
    }

    fun verwerfen(e: Entwurf) {
        val p = pflanze(e.pflanzeId) ?: return
        e.fotos.forEach { java.io.File(speicher.ordner(p.id), it.datei).delete() }
        if (entwurf === e) entwurf = null
    }

    /** Wertet alle Fotos des Entwurfs aus und speichert die Stippvisite. */
    fun entwurfSpeichern(e: Entwurf): Besuch? {
        val p = pflanze(e.pflanzeId) ?: return null
        var haupt: io.github.artetremocell.floraspec.analyse.Befund? = null
        val fotos = e.fotos.mapNotNull { ef ->
            val a = Bilder.auswerten(java.io.File(speicher.ordner(p.id), ef.datei), ef.marke) ?: return@mapNotNull null
            val b = a.befund
            if (haupt == null) haupt = b
            Foto(ef.datei, ef.winkel, b.anteilProzent, a.cm2, b.gelbProzent, b.fleckenProzent, b.farbton, b.saettigung,
                b.helligkeit, b.schaerfe, ef.marke?.alsText())
        }
        val h = haupt ?: return null
        // Einschätzung aus dem ersten (Haupt-)Foto, Gelb/Flecken als Mittel aller Winkel
        val gemittelt = io.github.artetremocell.floraspec.analyse.Befund(
            h.breite, h.hoehe, h.pflanzePixel, h.anteilProzent,
            fotos.map { it.gelb }.average(), fotos.map { it.flecken }.average(),
            h.farbton, h.saettigung, h.helligkeit, h.schaerfe, h.rahmen, ByteArray(0), h.anschlagProzent)
        val hinweise = Analyse.hinweise(gemittelt, e.lux)
        val besuch = Besuch(System.currentTimeMillis(), fotos, e.lux, hinweise.map { it.name }, Analyse.urteil(hinweise))
        speicher.speichern(p.copy(besuche = p.besuche + besuch))
        if (entwurf === e) entwurf = null
        geaendert()
        return besuch
    }
}
