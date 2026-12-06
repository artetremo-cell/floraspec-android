package io.github.artetremocell.floraspec

import io.github.artetremocell.floraspec.online.sichererLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Links aus Antworten der Erkennungsdienste: nur https wird geöffnet. */
class LinkTest {
    @Test
    fun nurHttps() {
        assertEquals("https://www.gbif.org/species/1", sichererLink("https://www.gbif.org/species/1"))
        assertNull(sichererLink("intent://x#Intent;scheme=http;end"))
        assertNull(sichererLink("javascript:alert(1)"))
        assertNull(sichererLink("http://example.org"))
        assertNull(sichererLink("file:///data/data/x"))
        assertNull(sichererLink(null))
    }
}
