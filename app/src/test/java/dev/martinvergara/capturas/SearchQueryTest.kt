package dev.martinvergara.capturas

import dev.martinvergara.capturas.index.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {
    @Test
    fun wordsBecomePrefixesWithoutAccents() {
        assertEquals("direccion* av*", SearchQuery.match("Dirección  Av."))
    }

    @Test
    fun ftsSyntaxIsNeutralized() {
        // Quotes, operators and stars typed by the user can't break the MATCH expression
        assertEquals("total* or* pago*", SearchQuery.match("\"total\" OR -pago*"))
    }

    @Test
    fun emptyTextHasNoMatch() {
        assertNull(SearchQuery.match("  ¿? "))
    }
}
