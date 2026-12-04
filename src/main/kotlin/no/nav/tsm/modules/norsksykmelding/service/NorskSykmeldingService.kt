package no.nav.tsm.modules.norsksykmelding.service

import arrow.core.getOrElse
import java.time.LocalDateTime
import java.util.*
import no.nav.tsm.core.model.DigitalisertSykmelding
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlPerson
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.findActiveIdent
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentVariantFormat
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.model.Sykmelder
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.service.TsmBehandlerService
import no.nav.tsm.sykmelding.ocr.OcrResult

private val logger = logger()

class NorskSykmeldingService(
    private val ocrService: OcrService,
    private val safDokumentClient: SafDokumentClient,
    private val tsmBehandlerService: TsmBehandlerService,
) {

    suspend fun processSykmelding(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
        pasient: PdlPerson?,
    ) {
        val sykmeldingId = UUID.randomUUID().toString()
        val datoOpprettet = journalpostMetadata.datoOpprettet
        val dokumenter =
            journalpostMetadata.alleDokumenter
                .filter {
                    it.variantFormat == DokumentVariantFormat.ARKIV ||
                        it.variantFormat == DokumentVariantFormat.ORIGINAL
                }
                .associateWith {
                    safDokumentClient.getDocument(
                        journalpostId,
                        it.dokumentInfoId,
                        it.filtype,
                        it.variantFormat.name,
                        sykmeldingId,
                    )
                }

        val aktorId = pasient?.findActiveIdent(PdlIdentgruppe.AKTORID)
        val ident = pasient?.findActiveIdent(PdlIdentgruppe.FOLKEREGISTERIDENT)

        if (aktorId != null && ident != null) {
            // pseudo
            val ocrResult = ocrService.tryToParseSykmeldingOcr(dokumenter)

            when (ocrResult) {
                is OcrResult.Parsed -> {
                    val sykmelder =
                        tsmBehandlerService
                            .byHpr(ocrResult.sykmelding.behandler.hpr.toString())
                            .getOrElse { error ->
                                throw IllegalStateException(
                                    "Tsmbehandler failed to fetch sykmelder: $error"
                                )
                            }

                    logger.info("Fetched sykmelder from tsm-behandler with id $sykmeldingId")

                    val digitalisertSykmelding =
                        toDigitalisertSykmelding(ocrResult, pasient, sykmelder)
                    val sykmeldingMedJournalpost =
                        toJournalpost(
                            digitalisertSykmelding,
                            sykmeldingId,
                            pasient,
                            datoOpprettet,
                            journalpostId,
                            aktorId,
                            ident,
                        )
                    sendToKafka(sykmeldingMedJournalpost)
                }

                is OcrResult.Failed -> {
                    TODO("fix")
                    return
                }
                is OcrResult.NotYetSupported -> {
                    TODO("fix")
                    return
                }

                is OcrResult.NoMatch -> {
                    TODO("fix")
                    return
                }
                is OcrResult.TooManyPages -> {
                    TODO("fix")
                    return
                }
            }
        } else {
            TODO("skal vi opprette fordelingsoppgave?????? nei")
            return
        }
    }

    private fun toDigitalisertSykmelding(
        parsed: OcrResult.Parsed,
        pasient: PdlPerson,
        sykmelder: Sykmelder,
    ): DigitalisertSykmelding {
        TODO("map it  ")
    }

    fun sendToKafka(sykmeldingParseResult: SykmeldingJournalpost?) {
        logger.info("Made it to sendToKafka")
        // TODO implemented this last
        TODO("Not yet implemented")
    }

    private fun toJournalpost(
        digitalisertSykmelding: DigitalisertSykmelding,
        sykmeldingId: String,
        pasient: PdlPerson,
        datoOpprettet: LocalDateTime?,
        journalpostId: String,
        aktorId: String,
        fnr: String,
    ): SykmeldingJournalpost {
        TODO("map it")
    }
}
