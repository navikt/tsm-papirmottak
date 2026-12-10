package no.nav.tsm.modules.norsksykmelding.service

import java.time.LocalDateTime
import java.util.*
import no.nav.tsm.core.model.DigitalisertSykmelding
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentVariantFormat
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.sykmelding.ocr.OcrResult

private val logger = logger()

class NorskSykmeldingService(
    private val ocrService: OcrService,
    private val safDokumentClient: SafDokumentClient,
) {

    suspend fun processSykmelding(journalpostMetadata: JournalpostMetadata, journalpostId: String) {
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

        // pseudo
        val ocrResult = ocrService.tryToParseSykmeldingOcr(dokumenter)

        when (ocrResult) {
            is OcrResult.Parsed -> {

                logger.info("Fetched sykmelder from tsm-behandler with id $sykmeldingId")

                val digitalisertSykmelding = toDigitalisertSykmelding(ocrResult)
                val sykmeldingMedJournalpost =
                    toJournalpost(
                        digitalisertSykmelding,
                        sykmeldingId,
                        datoOpprettet,
                        journalpostId,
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
    }

    private fun toDigitalisertSykmelding(parsed: OcrResult.Parsed): DigitalisertSykmelding {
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
        datoOpprettet: LocalDateTime?,
        journalpostId: String,
    ): SykmeldingJournalpost {
        TODO("map it")
    }
}
