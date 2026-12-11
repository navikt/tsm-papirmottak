package no.nav.tsm.modules.norsksykmelding.service

import java.util.*
import no.nav.tsm.core.model.*
import no.nav.tsm.ktor.kafka.producer.KafkaRecordProducer
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentInfo
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentVariantFormat
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.mapper.NorskSykemledingMapper
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.sykmelding.ocr.OcrResult

val logger = logger()

class NorskSykmeldingService(
    private val ocrService: OcrService,
    private val safDokumentClient: SafDokumentClient,
    private val tsmJournalposterProducer: KafkaRecordProducer<SykmeldingJournalpost>,
    private val norskSykemledingMapper: NorskSykemledingMapper,
) {

    suspend fun processSykmelding(journalpostMetadata: JournalpostMetadata, journalpostId: String) {
        val sykmeldingId = UUID.randomUUID().toString()
        val dokumenter = hentDokumenter(journalpostMetadata, journalpostId, sykmeldingId)

        val ocrResult = ocrService.tryToParseSykmeldingOcr(dokumenter)

        handleOCRParsingResult(
            ocrResult = ocrResult,
            sykmeldingId = sykmeldingId,
            journalpostId = journalpostId,
            journalpostMetadata = journalpostMetadata,
        )
    }

    private suspend fun hentDokumenter(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
        sykmeldingId: String,
    ): Map<DokumentInfo, ByteArray> {
        return journalpostMetadata.alleDokumenter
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
    }

    internal fun handleOCRParsingResult(
        ocrResult: OcrResult,
        sykmeldingId: String,
        journalpostId: String,
        journalpostMetadata: JournalpostMetadata,
    ) {
        when (ocrResult) {
            is OcrResult.Parsed -> {
                val digitalisertSykmelding =
                    norskSykemledingMapper.toDigitalisertSykmelding(ocrResult)
                val sykmeldingMedJournalpost =
                    norskSykemledingMapper.toJournalpost(
                        digitalisertSykmelding = digitalisertSykmelding,
                        sykmeldingId = sykmeldingId,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                    )
                logger.info("Successfully parsed OCR result for sykmelding with id $sykmeldingId")
                sendToKafka(sykmeldingMedJournalpost)
            }

            is OcrResult.Failed -> {
                logger.info(
                    "OCR parsing failed for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.NotYetSupported -> {
                logger.info(
                    "OCR parsing not yet supported for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.NoMatch -> {
                logger.info(
                    "OCR parsing resulted in no match for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.TooManyPages -> {
                logger.info(
                    "OCR parsing resulted in too many pages for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }
        }
    }

    fun sendToKafka(sykmeldingJournalpost: SykmeldingJournalpost) {
        try {
            tsmJournalposterProducer.send(sykmeldingJournalpost.sykmeldingId, sykmeldingJournalpost)
            logger.info(
                "Message sykmeldingJournalpost of type ${sykmeldingJournalpost.type} sent to kafka sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}"
            )
        } catch (ex: Exception) {
            logger.error(
                "Failed to send sykmeldingJournalpost of type ${sykmeldingJournalpost.type} to kafka for sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}"
            )
            throw ex
        }
    }
}
