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
class Entwurf(val pflanzeId: String, startWinkel: List<String>, val beschnitt: Int = KEIN_BESCHNITT) {
    val winkel = mutableStateListOf<String>().apply { addAll(startWinkel) }
    val fotos = mutableStateListOf<EntwurfFoto>()
    var lux: Float? = null
    var grossGefragt = false
    fun naechsterWinkel(): String? = winkel.getOrNull(fotos.size)
}

const val KEIN_BESCHNITT = 0
const val BESCHNITT_VORHER = 1          // Stippvisite vor dem Schneiden
const val BESCHNITT_NACHHER = 2         // Stippvisite nach dem Schneiden (wird mit der vorher verglichen)
const val BESCHNITT_LETZTE_MIN = 180    // so frisch darf die letzte Stippvisite sein, um als „vorher“ zu zählen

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
    fun stippvisiteStarten(p: Pflanze, beschnitt: Int = KEIN_BESCHNITT) {
        entwurf?.let { verwerfen(it) }
        val letzte = p.besuche.lastOrNull()?.fotos?.map { it.winkel }?.distinct()
        entwurf = Entwurf(p.id, (letzte?.takeIf { it.isNotEmpty() } ?: listOf("oben")), beschnitt)
        gehe(Ziel.Kamera(p.id))
    }

    /** Beschneiden: Stippvisite vorher – oder die letzte (frische) Stippvisite als vorher nehmen, dann gleich „nachher“. */
    fun beschneidenStarten(p: Pflanze, letzteAlsVorher: Boolean) {
        val letzte = p.besuche.lastOrNull()
        if (letzteAlsVorher && letzte != null) {
            speicher.speichern(p.copy(beschnittVorher = letzte.id)); geaendert()
        } else stippvisiteStarten(p, BESCHNITT_VORHER)
    }

    /** Nach dem Schneiden: Stippvisite nachher (Geisterbild = Foto von vorher). */
    fun beschnittNachher(p: Pflanze) = stippvisiteStarten(p, BESCHNITT_NACHHER)

    fun beschnittAbbrechen(p: Pflanze) {
        pflanze(p.id)?.let { speicher.speichern(it.copy(beschnittVorher = null)) }
        geaendert()
    }

    /** Ohne Knopf geschnitten: Stippvisite `besuchId` gilt als „nach dem Beschneiden“, verglichen mit der davor.
     *  Das Wachstum zwischen beiden zählt dann nicht mit (es steckt im Rückgang). */
    fun beschnittNachtragen(p: Pflanze, besuchId: Long) {
        val akt = pflanze(p.id) ?: return
        val b = akt.besuche.firstOrNull { it.id == besuchId } ?: return
        val vorher = akt.besuche.lastOrNull { it.id < besuchId } ?: return
        val info = beschnittVergleich(vorher, b)?.copy(nachgetragen = true) ?: return
        speicher.speichern(akt.copy(besuche = akt.besuche.map { if (it.id == besuchId) it.copy(beschnitt = info) else it }))
        geaendert()
    }

    fun beschnittEntfernen(p: Pflanze, besuchId: Long) {
        val akt = pflanze(p.id) ?: return
        speicher.speichern(akt.copy(besuche = akt.besuche.map { if (it.id == besuchId) it.copy(beschnitt = null) else it }))
        geaendert()
    }

    /** Vergleich vorher/nachher → BeschnittInfo (null: keine gemeinsamen Winkel). */
    fun beschnittVergleich(vorher: Besuch, nachher: Besuch): io.github.artetremocell.floraspec.daten.BeschnittInfo? {
        val v = io.github.artetremocell.floraspec.analyse.Wachstum.vergleichen(vorher.messungen(), nachher.messungen(), 0.0) ?: return null
        val rueckgang = -v.prozent
        val winkel = nachher.fotos.map { it.winkel }.filter { w -> vorher.fotos.any { it.winkel == w } }.toSet()
        fun mittel(b: Besuch, wert: (Foto) -> Double) = b.fotos.filter { it.winkel in winkel }.map(wert).average()
        // anteil zählt Grün + Gelb; gelb/flecken sind Anteile an der Pflanze → in % des Bildes umrechnen
        val braun = { f: Foto -> f.anteil * (f.gelb + f.flecken) / 100.0 }
        val gruen = { f: Foto -> f.anteil - braun(f) }
        val stufe = io.github.artetremocell.floraspec.analyse.Beschnitt.urteil(
            rueckgang, mittel(vorher, gruen), mittel(nachher, gruen), mittel(vorher, braun), mittel(nachher, braun),
            nachher.hinweise.contains(io.github.artetremocell.floraspec.analyse.Hinweis.KEINE_PFLANZE.name))
        val faktor = if (stufe == io.github.artetremocell.floraspec.analyse.Beschnitt.Stufe.OK)
            io.github.artetremocell.floraspec.analyse.Beschnitt.faktor(rueckgang) else 1.0
        return io.github.artetremocell.floraspec.daten.BeschnittInfo(vorher.id, stufe.name, rueckgang, faktor)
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
        var besuch = Besuch(System.currentTimeMillis(), fotos, e.lux, hinweise.map { it.name }, Analyse.urteil(hinweise))
        var neu = p.copy(besuche = p.besuche + besuch)
        when (e.beschnitt) {
            BESCHNITT_VORHER -> neu = neu.copy(beschnittVorher = besuch.id)
            BESCHNITT_NACHHER -> {
                val vorher = p.besuche.firstOrNull { it.id == p.beschnittVorher } ?: p.besuche.lastOrNull()
                vorher?.let { beschnittVergleich(it, besuch) }?.let { info ->
                    besuch = besuch.copy(beschnitt = info)
                    neu = p.copy(besuche = p.besuche + besuch)
                }
                neu = neu.copy(beschnittVorher = null)
            }
        }
        speicher.speichern(neu)
        if (entwurf === e) entwurf = null
        geaendert()
        return besuch
    }
}
