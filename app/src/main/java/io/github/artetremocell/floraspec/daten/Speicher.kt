// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.daten

import io.github.artetremocell.floraspec.analyse.ReferenzMarke
import io.github.artetremocell.floraspec.analyse.Wachstum
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Ein Foto einer Stippvisite mit seinen Messwerten. */
data class Foto(
    val datei: String,              // Dateiname im Ordner der Pflanze
    val winkel: String,             // oben / vorne / seite
    val anteil: Double,             // Blattfläche in % des Bildes
    val cm2: Double?,               // Blattfläche in cm² (nur mit Referenz)
    val gelb: Double,
    val flecken: Double,
    val farbton: Double,
    val saettigung: Double,
    val helligkeit: Double,
    val schaerfe: Double,
    val marke: String?,             // ReferenzMarke.alsText()
)

data class Besuch(
    val id: Long,                   // = Zeitpunkt in ms
    val fotos: List<Foto>,
    val lux: Float?,
    val hinweise: List<String>,
    val urteil: Int,
    val erkennung: String? = null,  // JSON (ErkennungErgebnis.alsJson)
    val gesundheit: String? = null, // JSON (GesundheitErgebnis.alsJson)
) {
    fun messungen() = fotos.map { Wachstum.Messung(it.winkel, it.cm2, it.anteil) }
}

data class Pflanze(
    val id: String,
    val name: String,
    val erstellt: Long,
    val referenz: String?,          // ReferenzArt.schluessel oder null = ohne Referenz
    val art: String? = null,        // erkannter Name (aus der Online-Erkennung, falls übernommen)
    val besuche: List<Besuch> = emptyList(),
    val profil: String? = null,     // id eines Pflanzenprofils (assets/pflanzenprofile) oder null
)

/** Alles liegt im privaten App-Speicher: filesDir/pflanzen/<id>/pflanze.json + Fotos. Nichts verlässt das Handy. */
class Speicher(private val wurzel: File) {
    private val ordner get() = File(wurzel, "pflanzen").apply { mkdirs() }

    fun ordner(id: String) = File(ordner, id).apply { mkdirs() }
    fun datei(p: Pflanze, f: Foto) = File(ordner(p.id), f.datei)

    fun alle(): List<Pflanze> = ordner.listFiles()?.mapNotNull { lesen(it.name) }
        ?.sortedByDescending { it.besuche.lastOrNull()?.id ?: it.erstellt } ?: emptyList()

    fun lesen(id: String): Pflanze? {
        val f = File(File(ordner, id), "pflanze.json")
        if (!f.exists()) return null
        return try { ausJson(JSONObject(f.readText())) } catch (e: Exception) { null }
    }

    @Synchronized
    fun speichern(p: Pflanze) {
        val ziel = File(ordner(p.id), "pflanze.json")
        val tmp = File(ziel.parentFile, "pflanze.json.tmp")
        tmp.writeText(alsJson(p).toString(1))
        if (!tmp.renameTo(ziel)) { ziel.delete(); tmp.renameTo(ziel) }
    }

    fun loeschen(id: String) {
        File(ordner, id).deleteRecursively()
    }

    fun besuchLoeschen(p: Pflanze, besuchId: Long): Pflanze {
        val b = p.besuche.firstOrNull { it.id == besuchId } ?: return p
        b.fotos.forEach { datei(p, it).delete() }
        val neu = p.copy(besuche = p.besuche.filter { it.id != besuchId })
        speichern(neu)
        return neu
    }

    companion object {
        fun neueId(): String = "p" + System.currentTimeMillis().toString(36) + (100..999).random()

        fun alsJson(p: Pflanze): JSONObject = JSONObject().apply {
            put("version", 1)
            put("id", p.id); put("name", p.name); put("erstellt", p.erstellt)
            put("referenz", p.referenz ?: JSONObject.NULL)
            put("art", p.art ?: JSONObject.NULL)
            put("profil", p.profil ?: JSONObject.NULL)
            put("besuche", JSONArray().apply {
                p.besuche.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("lux", b.lux?.toDouble() ?: JSONObject.NULL)
                        put("hinweise", JSONArray(b.hinweise))
                        put("urteil", b.urteil)
                        put("erkennung", b.erkennung ?: JSONObject.NULL)
                        put("gesundheit", b.gesundheit ?: JSONObject.NULL)
                        put("fotos", JSONArray().apply {
                            b.fotos.forEach { f ->
                                put(JSONObject().apply {
                                    put("datei", f.datei); put("winkel", f.winkel); put("anteil", f.anteil)
                                    put("cm2", f.cm2 ?: JSONObject.NULL); put("gelb", f.gelb); put("flecken", f.flecken)
                                    put("farbton", f.farbton); put("saettigung", f.saettigung)
                                    put("helligkeit", f.helligkeit); put("schaerfe", f.schaerfe)
                                    put("marke", f.marke ?: JSONObject.NULL)
                                })
                            }
                        })
                    })
                }
            })
        }

        private fun JSONObject.textOderNull(k: String): String? = if (isNull(k)) null else optString(k)
        private fun JSONObject.zahlOderNull(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k)

        fun ausJson(o: JSONObject): Pflanze {
            val besuche = o.optJSONArray("besuche") ?: JSONArray()
            return Pflanze(
                id = o.getString("id"),
                name = o.getString("name"),
                erstellt = o.getLong("erstellt"),
                referenz = o.textOderNull("referenz"),
                art = o.textOderNull("art"),
                profil = if (o.has("profil")) o.textOderNull("profil") else null,
                besuche = (0 until besuche.length()).map { i ->
                    val b = besuche.getJSONObject(i)
                    val fotos = b.optJSONArray("fotos") ?: JSONArray()
                    val hinweise = b.optJSONArray("hinweise") ?: JSONArray()
                    Besuch(
                        id = b.getLong("id"),
                        lux = b.zahlOderNull("lux")?.toFloat(),
                        hinweise = (0 until hinweise.length()).map { hinweise.getString(it) },
                        urteil = b.optInt("urteil", 0),
                        erkennung = b.textOderNull("erkennung"),
                        gesundheit = b.textOderNull("gesundheit"),
                        fotos = (0 until fotos.length()).map { j ->
                            val f = fotos.getJSONObject(j)
                            Foto(
                                datei = f.getString("datei"), winkel = f.optString("winkel", "oben"),
                                anteil = f.optDouble("anteil", 0.0), cm2 = f.zahlOderNull("cm2"),
                                gelb = f.optDouble("gelb", 0.0), flecken = f.optDouble("flecken", 0.0),
                                farbton = f.optDouble("farbton", 0.0), saettigung = f.optDouble("saettigung", 0.0),
                                helligkeit = f.optDouble("helligkeit", 0.0), schaerfe = f.optDouble("schaerfe", 0.0),
                                marke = f.textOderNull("marke"),
                            )
                        },
                    )
                }.sortedBy { it.id },
            )
        }

        fun marke(f: Foto) = ReferenzMarke.ausText(f.marke)
    }
}
