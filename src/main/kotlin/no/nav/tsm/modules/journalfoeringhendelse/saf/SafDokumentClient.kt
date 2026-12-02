package no.nav.tsm.modules.journalfoeringhendelse.saf

import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentInfo

class SafDokumentClient() {
    suspend fun getDokumentFraSaf(dokumentInfoId: String): String {
        TODO("Not yet implemented")
    }

    suspend fun getDocument(
        journalpostId: String,
        dokumentInfoId: String,
        dokumentVariant: DokumentInfo,
        msgId: String,
    ): ByteArray {
        TODO("Not yet implemented")
    }
}
