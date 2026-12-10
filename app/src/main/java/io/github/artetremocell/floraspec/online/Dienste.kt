// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.online

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Ein Erkennungsvorschlag – Felder, die ein Dienst nicht liefert, bleiben leer. */
data class Vorschlag(
    val name: String,                      // wissenschaftlicher Name
    val namen: List<String> = emptyList(), // Trivialnamen
    val familie: String? = null,
    val wahrscheinlichkeit: Double,        // 0..1
    val link: String? = null,
    val beschreibung: String? = null,
    val giessen: String? = null,
    val licht: String? = null,
    val boden: String? = null,
    val giftig: String? = null,
)

data class Problem(
    val name: String,
    val wahrscheinlichkeit: Double,
    val beschreibung: String? = null,
    val biologisch: String? = null,
    val chemisch: String? = null,
    val vorbeugung: String? = null,
    val link: String? = null,
)

data class ErkennungErgebnis(val dienst: String, val zeit: Long, val vorschlaege: List<Vorschlag>, val rest: Int? = null) {
    fun alsJson(): String = JSONObject().apply {
        put("dienst", dienst); put("zeit", zeit); put("rest", rest ?: JSONObject.NULL)
        put("vorschlaege", JSONArray().apply {
            vorschlaege.forEach { v ->
                put(JSONObject().apply {
                    put("name", v.name); put("namen", JSONArray(v.namen)); put("familie", v.familie ?: JSONObject.NULL)
                    put("p", v.wahrscheinlichkeit); put("link", v.link ?: JSONObject.NULL)
                    put("beschreibung", v.beschreibung ?: JSONObject.NULL); put("giessen", v.giessen ?: JSONObject.NULL)
                    put("licht", v.licht ?: JSONObject.NULL); put("boden", v.boden ?: JSONObject.NULL)
                    put("giftig", v.giftig ?: JSONObject.NULL)
                })
            }
        })
    }.toString()

    companion object {
        fun ausJson(text: String?): ErkennungErgebnis? = try {
            val o = JSONObject(text ?: return null)
            val l = o.getJSONArray("vorschlaege")
            ErkennungErgebnis(o.getString("dienst"), o.optLong("zeit"), (0 until l.length()).map { i ->
                val v = l.getJSONObject(i)
                Vorschlag(v.getString("name"), v.optJSONArray("namen").texte(), v.t("familie"), v.optDouble("p", 0.0),
                    sichererLink(v.t("link")), v.t("beschreibung"), v.t("giessen"), v.t("licht"), v.t("boden"), v.t("giftig"))
            }, if (o.isNull("rest")) null else o.optInt("rest"))
        } catch (e: Exception) { null }
    }
}

data class GesundheitErgebnis(val dienst: String, val zeit: Long, val gesund: Double?, val probleme: List<Problem>) {
    fun alsJson(): String = JSONObject().apply {
        put("dienst", dienst); put("zeit", zeit); put("gesund", gesund ?: JSONObject.NULL)
        put("probleme", JSONArray().apply {
            probleme.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name); put("p", p.wahrscheinlichkeit); put("beschreibung", p.beschreibung ?: JSONObject.NULL)
                    put("bio", p.biologisch ?: JSONObject.NULL); put("chemie", p.chemisch ?: JSONObject.NULL)
                    put("vorbeugung", p.vorbeugung ?: JSONObject.NULL); put("link", p.link ?: JSONObject.NULL)
                })
            }
        })
    }.toString()

    companion object {
        fun ausJson(text: String?): GesundheitErgebnis? = try {
            val o = JSONObject(text ?: return null)
            val l = o.getJSONArray("probleme")
            GesundheitErgebnis(o.getString("dienst"), o.optLong("zeit"), if (o.isNull("gesund")) null else o.optDouble("gesund"),
                (0 until l.length()).map { i ->
                    val p = l.getJSONObject(i)
                    Problem(p.getString("name"), p.optDouble("p", 0.0), p.t("beschreibung"), p.t("bio"), p.t("chemie"),
                        p.t("vorbeugung"), sichererLink(p.t("link")))
                })
        } catch (e: Exception) { null }
    }
}

/** Fehler mit Grund, den die Oberfläche übersetzt anzeigt. */
class DienstFehler(val grund: Grund, val detail: String? = null) : Exception(detail ?: grund.name) {
    enum class Grund { KEIN_SCHLUESSEL, SCHLUESSEL_FALSCH, LIMIT, NICHT_ERKANNT, NETZ, ANTWORT }
}

interface Dienst {
    val id: String
    val kannGesundheit: Boolean
    fun erkennen(schluessel: String, bilder: List<ByteArray>): ErkennungErgebnis
    fun gesundheit(schluessel: String, bilder: List<ByteArray>): GesundheitErgebnis
}

object Dienste {
    val alle: List<Dienst> = listOf(PlantNet, PlantId)
    fun von(id: String): Dienst = alle.firstOrNull { it.id == id } ?: PlantNet
    fun sprache(): String = if (Locale.getDefault().language == "de") "de" else "en"
}

/** Pl@ntNet (my.plantnet.org) – kostenlos bis 500 Anfragen/Tag, Krankheitserkennung für ausgewählte Arten. */
object PlantNet : Dienst {
    override val id = "plantnet"
    override val kannGesundheit = true
    private const val BASIS = "https://my-api.plantnet.org/v2"

    override fun erkennen(schluessel: String, bilder: List<ByteArray>): ErkennungErgebnis {
        val url = "$BASIS/identify/all?api-key=${enc(schluessel)}&lang=${Dienste.sprache()}&nb-results=5&include-related-images=false"
        val o = multipart(url, bilder.take(5), "images")
        val res = o.optJSONArray("results") ?: JSONArray()
        val liste = (0 until res.length()).map { i ->
            val r = res.getJSONObject(i)
            val sp = r.optJSONObject("species") ?: JSONObject()
            val name = sp.optString("scientificNameWithoutAuthor").ifBlank { sp.optString("scientificName") }
            val powo = r.optJSONObject("powo")?.t("id")
            val gbif = r.optJSONObject("gbif")?.t("id")
            Vorschlag(
                name = name,
                namen = sp.optJSONArray("commonNames").texte(),
                familie = sp.optJSONObject("family")?.t("scientificNameWithoutAuthor"),
                wahrscheinlichkeit = r.optDouble("score", 0.0),
                link = when {
                    powo != null -> "https://powo.science.kew.org/taxon/urn:lsid:ipni.org:names:$powo"
                    gbif != null -> "https://www.gbif.org/species/$gbif"
                    else -> null
                },
            )
        }.filter { it.name.isNotBlank() }
        if (liste.isEmpty()) throw DienstFehler(DienstFehler.Grund.NICHT_ERKANNT)
        return ErkennungErgebnis(id, System.currentTimeMillis(), liste, o.zahl("remainingIdentificationRequests"))
    }

    override fun gesundheit(schluessel: String, bilder: List<ByteArray>): GesundheitErgebnis {
        val url = "$BASIS/diseases/identify?api-key=${enc(schluessel)}&lang=${Dienste.sprache()}&nb-results=5&include-related-images=false"
        // Die Doku nennt das Feld „images“, das Beispiel „image“ – bei 400 mit dem anderen Namen erneut versuchen
        val o = try {
            multipart(url, bilder.take(5), "images")
        } catch (e: DienstFehler) {
            if (e.detail?.startsWith("400") == true) multipart(url, bilder.take(1), "image") else throw e
        }
        val res = o.optJSONArray("results") ?: JSONArray()
        val liste = (0 until res.length()).map { i ->
            val r = res.getJSONObject(i)
            val code = r.optString("name")
            Problem(
                name = r.optString("description").ifBlank { code },
                wahrscheinlichkeit = r.optDouble("score", 0.0),
                link = if (code.isNotBlank()) "https://gd.eppo.int/taxon/$code" else null,
            )
        }
        return GesundheitErgebnis(id, System.currentTimeMillis(), null, liste)
    }

    private fun multipart(url: String, bilder: List<ByteArray>, feld: String): JSONObject {
        val grenze = "----floraspec" + System.nanoTime()
        val body = ByteArrayOutputStream()
        fun zeile(s: String) = body.write((s + "\r\n").toByteArray(Charsets.UTF_8))
        bilder.forEachIndexed { i, b ->
            zeile("--$grenze")
            zeile("Content-Disposition: form-data; name=\"$feld\"; filename=\"foto$i.jpg\"")
            zeile("Content-Type: image/jpeg")
            zeile("")
            body.write(b)
            zeile("")
            zeile("--$grenze")
            zeile("Content-Disposition: form-data; name=\"organs\"")
            zeile("")
            zeile("auto")
        }
        zeile("--$grenze--")
        return Http.senden(url, "multipart/form-data; boundary=$grenze", body.toByteArray(), emptyMap()) { code, text ->
            when (code) {
                401, 403 -> DienstFehler(DienstFehler.Grund.SCHLUESSEL_FALSCH)
                429 -> DienstFehler(DienstFehler.Grund.LIMIT)
                404 -> DienstFehler(DienstFehler.Grund.NICHT_ERKANNT)
                else -> DienstFehler(DienstFehler.Grund.ANTWORT, "$code ${text.take(200)}")
            }
        }
    }
}

/** plant.id von Kindwise – Probe-Guthaben, danach kostenpflichtig; Erkennung 1, Gesundheitscheck 1 Credit. */
object PlantId : Dienst {
    override val id = "plantid"
    override val kannGesundheit = true
    private const val BASIS = "https://plant.id/api/v3"

    override fun erkennen(schluessel: String, bilder: List<ByteArray>): ErkennungErgebnis {
        val details = "common_names,url,description,taxonomy,best_watering,best_light_condition,best_soil_type,toxicity"
        val o = json("$BASIS/identification?details=$details&language=${Dienste.sprache()}", schluessel, bilder)
        val res = o.optJSONObject("result") ?: throw DienstFehler(DienstFehler.Grund.ANTWORT, "result fehlt")
        val vorschlaege = res.optJSONObject("classification")?.optJSONArray("suggestions") ?: JSONArray()
        val liste = (0 until vorschlaege.length()).map { i ->
            val s = vorschlaege.getJSONObject(i)
            val d = s.optJSONObject("details") ?: JSONObject()
            Vorschlag(
                name = s.optString("name"),
                namen = d.optJSONArray("common_names").texte(),
                familie = d.optJSONObject("taxonomy")?.t("family"),
                wahrscheinlichkeit = s.optDouble("probability", 0.0),
                link = sichererLink(d.t("url")),
                beschreibung = d.wert("description"),
                giessen = d.wert("best_watering"),
                licht = d.wert("best_light_condition"),
                boden = d.wert("best_soil_type"),
                giftig = d.wert("toxicity"),
            )
        }.filter { it.name.isNotBlank() }
        val istPflanze = res.optJSONObject("is_plant")?.optBoolean("binary", true) ?: true
        if (liste.isEmpty() || (!istPflanze && liste.first().wahrscheinlichkeit < 0.2)) throw DienstFehler(DienstFehler.Grund.NICHT_ERKANNT)
        return ErkennungErgebnis(id, System.currentTimeMillis(), liste.take(5))
    }

    override fun gesundheit(schluessel: String, bilder: List<ByteArray>): GesundheitErgebnis {
        val details = "local_name,description,url,treatment,common_names"
        val o = json("$BASIS/health_assessment?details=$details&language=${Dienste.sprache()}", schluessel, bilder)
        val res = o.optJSONObject("result") ?: throw DienstFehler(DienstFehler.Grund.ANTWORT, "result fehlt")
        val gesund = res.optJSONObject("is_healthy")?.optDouble("probability")
        val vorschlaege = res.optJSONObject("disease")?.optJSONArray("suggestions") ?: JSONArray()
        val liste = (0 until vorschlaege.length()).map { i ->
            val s = vorschlaege.getJSONObject(i)
            val d = s.optJSONObject("details") ?: JSONObject()
            val beh = d.optJSONObject("treatment")
            Problem(
                name = d.t("local_name") ?: s.optString("name"),
                wahrscheinlichkeit = s.optDouble("probability", 0.0),
                beschreibung = d.wert("description"),
                biologisch = beh?.wert("biological"),
                chemisch = beh?.wert("chemical"),
                vorbeugung = beh?.wert("prevention"),
                link = sichererLink(d.t("url")),
            )
        }
        return GesundheitErgebnis(id, System.currentTimeMillis(), gesund, liste.take(5))
    }

    private fun json(url: String, schluessel: String, bilder: List<ByteArray>): JSONObject {
        val body = JSONObject().apply {
            put("images", JSONArray().apply {
                bilder.take(5).forEach { put("data:image/jpeg;base64," + Base64.encodeToString(it, Base64.NO_WRAP)) }
            })
            put("similar_images", false)
        }.toString().toByteArray(Charsets.UTF_8)
        return Http.senden(url, "application/json", body, mapOf("Api-Key" to schluessel)) { code, text ->
            when (code) {
                401 -> DienstFehler(DienstFehler.Grund.SCHLUESSEL_FALSCH)
                429 -> DienstFehler(DienstFehler.Grund.LIMIT)
                else -> DienstFehler(DienstFehler.Grund.ANTWORT, "$code ${text.take(200)}")
            }
        }
    }
}

internal object Http {
    fun senden(url: String, typ: String, body: ByteArray, kopf: Map<String, String>,
               fehler: (Int, String) -> DienstFehler): JSONObject {
        val c = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", typ)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "FloraSpec-Android")
                kopf.forEach { (k, v) -> setRequestProperty(k, v) }
                setFixedLengthStreamingMode(body.size)
                outputStream.use { it.write(body) }
            }
        } catch (e: IOException) {
            throw DienstFehler(DienstFehler.Grund.NETZ, e.message)
        }
        try {
            val code = try { c.responseCode } catch (e: IOException) { throw DienstFehler(DienstFehler.Grund.NETZ, e.message) }
            val strom = if (code in 200..299) c.inputStream else c.errorStream
            val text = strom?.use { begrenztLesen(it) }?.toString(Charsets.UTF_8) ?: ""
            if (code !in 200..299) throw fehler(code, text)
            return try { JSONObject(text) } catch (e: Exception) { throw DienstFehler(DienstFehler.Grund.ANTWORT, text.take(200)) }
        } finally {
            c.disconnect()
        }
    }
}

/** Höchstens [MAX_ANTWORT] Bytes lesen – eine riesige (oder endlose) Antwort darf den Speicher der App nicht füllen. */
internal const val MAX_ANTWORT = 2 * 1024 * 1024

internal fun begrenztLesen(strom: java.io.InputStream, max: Int = MAX_ANTWORT): ByteArray {
    val aus = java.io.ByteArrayOutputStream()
    val puffer = ByteArray(8192)
    while (true) {
        val n = strom.read(puffer)
        if (n < 0) break
        if (aus.size() + n > max) throw DienstFehler(DienstFehler.Grund.ANTWORT, "Antwort zu groß (über ${max / 1024 / 1024} MB)")
        aus.write(puffer, 0, n)
    }
    return aus.toByteArray()
}

internal fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

/** Nur https-Links aus Antworten der Dienste öffnen – kein intent:, javascript:, file: o. Ä. (die Adresse kommt vom Server). */
internal fun sichererLink(s: String?): String? = s?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 2000 }
internal fun JSONObject.t(k: String): String? = if (!has(k) || isNull(k)) null else optString(k).ifBlank { null }
internal fun JSONObject.zahl(k: String): Int? = if (!has(k) || isNull(k)) null else optInt(k)
internal fun JSONArray?.texte(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).ifBlank { null } }

/** Text, Objekt mit „value“ oder Liste von Texten → ein Text. */
internal fun JSONObject.wert(k: String): String? {
    if (!has(k) || isNull(k)) return null
    return when (val v = get(k)) {
        is String -> v.ifBlank { null }
        is JSONObject -> v.t("value")
        is JSONArray -> v.texte().joinToString("\n• ", prefix = "• ").takeIf { v.length() > 0 }
        else -> v.toString()
    }
}
