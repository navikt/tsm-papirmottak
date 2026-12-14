package no.nav.tsm.modules.norsksykmelding.ocr.service

import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentInfo
import no.nav.tsm.sykmelding.ocr.Ocr
import no.nav.tsm.sykmelding.ocr.OcrResult
import no.nav.tsm.sykmelding.ocr.ParseSykmeldingOcr

private val logger = logger()

class OcrService {
    private val papirsykmeldingOcr: ParseSykmeldingOcr = ParseSykmeldingOcr(Ocr())

    fun tryToParseSykmeldingOcr(documents: Map<DokumentInfo, ByteArray>): OcrResult {
        val pdfDocuments = documents.entries.filter { it.key.filtype.lowercase() == "pdf" }

        if (pdfDocuments.size != 1) {
            logger.info("Found ${pdfDocuments.size} pdf documents, expected 1. Not parsing OCR.")
            // burde kanskje utvide lib til å ha ein eigen feilkode for dette, sjølv om det teknisk
            // sett ikkje er resultat.
            return OcrResult.Failed(
                "Found ${pdfDocuments.size} pdf documents, expected 1. Not parsing OCR.",
                null,
            )
        }

        val parsed =
            when (val ocrResult = papirsykmeldingOcr.doOcr(pdfDocuments.first().value)) {
                is OcrResult.Parsed -> ocrResult
                OcrResult.NoMatch -> {
                    logger.info("No match found in OCR result.")
                    return OcrResult.NoMatch
                }

                is OcrResult.TooManyPages -> {
                    // correct max? ? førsteside blir vel ekskludert så det skal være 3?
                    // TODO("sjekk dette^")
                    val maxPages = 4
                    logger.info("Too many pages in OCR result: ${ocrResult.pages}")
                    return OcrResult.TooManyPages(ocrResult.pages, maxPages)
                }

                is OcrResult.Failed -> {
                    logger.info("OCR failed with error: ${ocrResult.reason}")
                    return OcrResult.Failed(ocrResult.reason, ocrResult.cause)
                }

                OcrResult.NotYetSupported -> {
                    logger.info("OCR not yet supported for this document.")
                    return OcrResult.NotYetSupported
                }
            }

        return parsed
    }
}
