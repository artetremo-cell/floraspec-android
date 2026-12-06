// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.daten

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Richtwerte einer Phase (Tag oder Nacht): VPD in kPa, Temperatur in °C, relative Luftfeuchte in %. */
data class Richtwerte(val vpd: ClosedFloatingPointRange<Double>, val temp: ClosedFloatingPointRange<Double>,
                      val rlf: ClosedFloatingPointRange<Double>)

data class Phase(val id: String, val name: String, val tag: Richtwerte, val nacht: Richtwerte?,
                 val licht: ClosedFloatingPointRange<Double>?)

/**
 * Pflanzenprofil im selben Format wie FloraSpec am PC (floraspec_profil 2, Ordner pflanzenprofile_eingebaut):
 * deutsche Texte, Übersetzungen unter "uebersetzungen" → Sprachcode.
 */
data class Profil(
    val id: String,
    val name: String,
    val namen: List<String>,
    val beschreibung: String,
    val kaelte: Double?,
    val hitze: Double?,
    val phasen: List<Phase>,
)

object Profile {
    const val ORDNER = "pflanzenprofile"

    /** Liest ein Profil; [sprache] wählt die Übersetzung (fehlt sie: Englisch, sonst Deutsch). */
    fun ausJson(o: JSONObject, sprache: String): Profil {
        val uebers = o.optJSONObject("uebersetzungen")
        val u = if (sprache == "de") null else (uebers?.optJSONObject(sprache) ?: uebers?.optJSONObject("en"))
        val phNamen = u?.optJSONObject("phasen")
        val phasen = o.getJSONArray("phasen")
        return Profil(
            id = o.getString("id"),
            name = u?.optString("name")?.takeIf { it.isNotBlank() } ?: o.getString("name"),
            namen = o.optJSONArray("namen")?.let { a -> (0 until a.length()).map { a.getString(it).lowercase() } } ?: emptyList(),
            beschreibung = u?.optString("beschreibung")?.takeIf { it.isNotBlank() } ?: o.optString("beschreibung"),
            kaelte = zahl(o, "kaelte"),
            hitze = zahl(o, "hitze"),
            phasen = (0 until phasen.length()).map { i ->
                val ph = phasen.getJSONObject(i)
                val id = ph.getString("id")
                Phase(
                    id = id,
                    name = phNamen?.optString(id)?.takeIf { it.isNotBlank() } ?: ph.getString("name"),
                    tag = werte(ph),
                    nacht = ph.optJSONObject("nacht")?.let { werte(it) },
                    licht = ph.optJSONArray("licht")?.let { bereich(it) },
                )
            },
        )
    }

    /** Sprachcode für die Profile: Deutsch, wenn das Handy deutsch ist, sonst Englisch. */
    fun sprache(locale: Locale = Locale.getDefault()) = if (locale.language == "de") "de" else "en"

    /**
     * Passendes Profil zu einem Pflanzennamen (z. B. aus der Online-Erkennung): erst der ganze Name, dann ohne
     * Autorkürzel („Ocimum basilicum L.“ → „ocimum basilicum“), dann nur die Gattung („leonotis“).
     */
    fun passend(art: String?, profile: List<Profil>): Profil? {
        val a = art?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        profile.firstOrNull { a in it.namen || a == it.name.lowercase() }?.let { return it }
        val worte = a.split(Regex("\\s+"))
        if (worte.size >= 2) profile.firstOrNull { "${worte[0]} ${worte[1]}" in it.namen }?.let { return it }
        return profile.firstOrNull { worte[0] in it.namen }
    }

    private fun zahl(o: JSONObject, k: String): Double? = if (!o.has(k) || o.isNull(k)) null else o.optDouble(k)
    private fun bereich(a: JSONArray) = a.getDouble(0)..a.getDouble(1)
    private fun werte(o: JSONObject) =
        Richtwerte(bereich(o.getJSONArray("vpd")), bereich(o.getJSONArray("temp")), bereich(o.getJSONArray("rlf")))
}
