package io.github.artetremocell.floraspec

import io.github.artetremocell.floraspec.daten.Pflanze
import io.github.artetremocell.floraspec.daten.Profile
import io.github.artetremocell.floraspec.daten.Speicher
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Alle mitgelieferten Profile (src/main/assets/pflanzenprofile) lassen sich in DE und EN lesen. */
class ProfileTest {
    private val dateien = File("src/main/assets/pflanzenprofile").listFiles { f -> f.name.endsWith(".json") }!!.sorted()
    private fun alle(sprache: String) = dateien.map { Profile.ausJson(JSONObject(it.readText()), sprache) }

    @Test fun alleLesbarUndEindeutig() {
        assertTrue("mindestens 58 Profile", dateien.size >= 58)
        for (sprache in listOf("de", "en")) {
            val l = alle(sprache)
            assertEquals(l.size, l.map { it.id }.toSet().size)
            assertEquals(l.size, l.map { it.name.lowercase() }.toSet().size)
            l.forEach { p ->
                assertEquals(dateien.first { f -> f.nameWithoutExtension == p.id }.nameWithoutExtension, p.id)
                assertTrue(p.id, p.phasen.isNotEmpty() && p.beschreibung.isNotBlank())
                p.phasen.forEach { ph ->
                    assertTrue(p.id + "/" + ph.id, ph.tag.temp.start <= ph.tag.temp.endInclusive && ph.tag.rlf.endInclusive <= 100.0)
                }
            }
        }
        val namen = alle("de").flatMap { p -> p.namen.map { it to p.id } }
        assertEquals("kein Suchname doppelt", namen.size, namen.map { it.first }.toSet().size)
    }

    @Test fun uebersetzung() {
        assertEquals("Basil", alle("en").first { it.id == "basilikum" }.name)
        assertEquals("Basilikum", alle("de").first { it.id == "basilikum" }.name)
        assertEquals("Germination", alle("fr").first { it.id == "basilikum" }.phasen.first().name)
    }

    @Test fun passendZumNamen() {
        val l = alle("de")
        assertEquals("basilikum", Profile.passend("Ocimum basilicum L.", l)?.id)
        assertEquals("tomate", Profile.passend("Tomate", l)?.id)
        assertEquals("wild-dagga", Profile.passend("Leonotis leonurus (L.) R.Br.", l)?.id)
        assertNull(Profile.passend("Quercus robur", l))
        assertNull(Profile.passend(null, l))
    }

    @Test fun profilWirdGespeichert() {
        val p = Pflanze("p1", "Test", 1L, null, art = "Minze", profil = "minze")
        assertEquals("minze", Speicher.ausJson(Speicher.alsJson(p)).profil)
        val alt = Speicher.alsJson(p).apply { remove("profil") }
        assertNull(Speicher.ausJson(alt).profil)
    }
}
