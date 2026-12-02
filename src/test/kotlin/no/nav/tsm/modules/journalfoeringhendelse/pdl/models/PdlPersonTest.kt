package no.nav.tsm.modules.journalfoeringhendelse.pdl.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PdlPersonTest {
    @Test
    fun `finds active ident from requested group regardless of order`() {
        val person =
            PdlPerson(
                foedselsdato = null,
                identer =
                    listOf(
                        PdlIdent("fnr", PdlIdentgruppe.FOLKEREGISTERIDENT, historisk = false),
                        PdlIdent("old-aktor-id", PdlIdentgruppe.AKTORID, historisk = true),
                        PdlIdent("aktor-id", PdlIdentgruppe.AKTORID, historisk = false),
                    ),
            )

        assertEquals("aktor-id", person.findActiveIdent(PdlIdentgruppe.AKTORID))
        assertEquals("fnr", person.findActiveIdent(PdlIdentgruppe.FOLKEREGISTERIDENT))
    }

    @Test
    fun `returns null when requested group is missing or only historical`() {
        val person =
            PdlPerson(
                foedselsdato = null,
                identer = listOf(PdlIdent("old-aktor-id", PdlIdentgruppe.AKTORID, historisk = true)),
            )

        assertNull(person.findActiveIdent(PdlIdentgruppe.AKTORID))
        assertNull(person.findActiveIdent(PdlIdentgruppe.FOLKEREGISTERIDENT))
        assertNull(PdlPerson(null, emptyList()).findActiveIdent(PdlIdentgruppe.AKTORID))
    }
}
