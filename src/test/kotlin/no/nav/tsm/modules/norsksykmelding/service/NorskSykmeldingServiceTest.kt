package no.nav.tsm.modules.norsksykmelding.service

import io.mockk.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import no.nav.tsm.core.model.DigitalisertSykmeldingAktivitet
import no.nav.tsm.core.model.Nasjonal
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.arkivDokument
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.digitalisertSykmelding
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.journalpostId
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.journalpostMetadata
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.ocrSykmelding
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.originalDokument
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.parsed
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.pasient
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.sykmeldingId
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.unsuccessfulResults
import no.nav.tsm.sykmelding.model.CheckboxState
import no.nav.tsm.sykmelding.model.OcrParserAktivitet
import no.nav.tsm.sykmelding.model.OcrValue

class NorskSykmeldingServiceTest {
    private val ocrService = mockk<OcrService>()
    private val safDokumentClient = mockk<SafDokumentClient>()
    private val published = mutableListOf<SykmeldingJournalpost>()
    private val service = spyk(NorskSykmeldingService(ocrService, safDokumentClient))

    init {
        every { service.sendToKafka(capture(published)) } just Runs
    }

    @Test
    fun `maps parsed OCR data to the expected digitalisert sykmelding`() {
        val actual = service.toDigitalisertSykmelding(parsed, pasient)

        assertEquals(digitalisertSykmelding, actual)
    }

    @Test
    fun `preserves missing unreadable and uncertain values in a partial sykmelding`() {
        val unreadable = OcrValue.Unreadable("???", "Unreadable test field")
        val partial =
            parsed.copy(
                sykmelding =
                    ocrSykmelding.copy(
                        syketilfelletStartDato = unreadable,
                        arbeidsgiver =
                            ocrSykmelding.arbeidsgiver.copy(stillingsprosent = unreadable),
                        medisinskVurdering =
                            ocrSykmelding.medisinskVurdering.copy(
                                yrkesskade = CheckboxState.UNCERTAIN,
                                yrkesskadeDato = unreadable,
                            ),
                        aktivitet =
                            listOf(
                                OcrParserAktivitet.Gradert(
                                    fom = null,
                                    tom = unreadable,
                                    grad = unreadable,
                                    reisetilskudd = CheckboxState.UNCERTAIN,
                                )
                            ),
                        prognose =
                            ocrSykmelding.prognose.copy(
                                arbeidsforEtterPeriode = CheckboxState.UNCERTAIN
                            ),
                        bistandNav =
                            ocrSykmelding.bistandNav.copy(
                                bistandUmiddelbart = CheckboxState.UNCERTAIN
                            ),
                        tilbakedatering =
                            ocrSykmelding.tilbakedatering.copy(kontaktDato = unreadable),
                        behandler = ocrSykmelding.behandler.copy(behandletDato = unreadable),
                    )
            )
        val expected =
            digitalisertSykmelding.copy(
                syketilfelletStartDato = null,
                arbeidsgiver = digitalisertSykmelding.arbeidsgiver?.copy(stillingsprosent = null),
                medisinskVurdering =
                    digitalisertSykmelding.medisinskVurdering?.copy(
                        yrkesskade = null,
                        yrkesskadeDato = null,
                    ),
                aktivitet = listOf(DigitalisertSykmeldingAktivitet.Gradert(null, null, null, null)),
                prognose = digitalisertSykmelding.prognose?.copy(arbeidsforEtterPeriode = null),
                bistandNav = digitalisertSykmelding.bistandNav?.copy(bistandUmiddelbart = null),
                tilbakedatering = digitalisertSykmelding.tilbakedatering?.copy(kontaktDato = null),
                behandler = digitalisertSykmelding.behandler?.copy(behandletDato = null),
            )

        assertEquals(expected, service.toDigitalisertSykmelding(partial, pasient))
    }

    @Test
    fun `publishes a national journalpost for a parsed sykmelding`() = runTest {
        service.handleParsingResult(
            parsed,
            pasient,
            sykmeldingId,
            journalpostId,
            journalpostMetadata,
        )

        assertEquals<List<SykmeldingJournalpost>>(
            listOf(
                Nasjonal(
                    journalpostId = journalpostId,
                    dokumenter = journalpostMetadata.dokumenter,
                    sykmeldingId = sykmeldingId,
                    sykmelding = digitalisertSykmelding,
                )
            ),
            published,
        )
    }

    @Test
    fun `calls sendToKafka once without sykmelding for each unsuccessful OCR result`() = runTest {
        every { service.sendToKafka(any()) } just Runs
        val expected =
            Nasjonal(
                journalpostId = journalpostId,
                dokumenter = journalpostMetadata.dokumenter,
                sykmeldingId = sykmeldingId,
                sykmelding = null,
            )

        for (result in unsuccessfulResults) {
            clearMocks(service, answers = false)

            service.handleParsingResult(
                result,
                pasient,
                sykmeldingId,
                journalpostId,
                journalpostMetadata,
            )

            verify(exactly = 1) { service.sendToKafka(expected) }
            verify(exactly = 1) { service.sendToKafka(any()) }
        }
    }

    @Test
    fun `publishes the parsed sykmelding even when OCR has no readable HPR number`() = runTest {
        every { service.sendToKafka(any()) } just Runs
        val expected =
            Nasjonal(
                journalpostId = journalpostId,
                dokumenter = journalpostMetadata.dokumenter,
                sykmeldingId = sykmeldingId,
                sykmelding =
                    digitalisertSykmelding.copy(
                        behandler = digitalisertSykmelding.behandler?.copy(hpr = null)
                    ),
            )

        for (hprValue in listOf(null, OcrValue.Unreadable("???", "Not an HPR number"))) {
            clearMocks(service, answers = false)
            val withoutHpr =
                parsed.copy(
                    sykmelding =
                        ocrSykmelding.copy(behandler = ocrSykmelding.behandler.copy(hpr = hprValue))
                )

            service.handleParsingResult(
                withoutHpr,
                pasient,
                sykmeldingId,
                journalpostId,
                journalpostMetadata,
            )

            verify(exactly = 1) { service.sendToKafka(expected) }
            verify(exactly = 1) { service.sendToKafka(any()) }
        }
    }

    @Test
    fun `processes archive and original documents and publishes the mapped sykmelding`() = runTest {
        val pdf = "test-pdf".toByteArray()
        val xml = "<test/>".toByteArray()
        val documentRequestIds = mutableListOf<String>()
        coEvery {
            safDokumentClient.getDocument(
                journalpostId,
                arkivDokument.dokumentInfoId,
                "pdf",
                "ARKIV",
                capture(documentRequestIds),
            )
        } returns pdf
        coEvery {
            safDokumentClient.getDocument(
                journalpostId,
                originalDokument.dokumentInfoId,
                "xml",
                "ORIGINAL",
                capture(documentRequestIds),
            )
        } returns xml
        every {
            ocrService.tryToParseSykmeldingOcr(mapOf(arkivDokument to pdf, originalDokument to xml))
        } returns parsed

        service.processSykmelding(journalpostMetadata, journalpostId, pasient)

        val message = assertIs<Nasjonal>(published.single())
        assertEquals(
            Nasjonal(
                journalpostId = journalpostId,
                dokumenter = journalpostMetadata.dokumenter,
                sykmeldingId = message.sykmeldingId,
                sykmelding = digitalisertSykmelding,
            ),
            message,
        )
        assertEquals(listOf(message.sykmeldingId, message.sykmeldingId), documentRequestIds)
        coVerify(exactly = 2) { safDokumentClient.getDocument(any(), any(), any(), any(), any()) }
        verify(exactly = 1) {
            ocrService.tryToParseSykmeldingOcr(mapOf(arkivDokument to pdf, originalDokument to xml))
        }
    }

    @Test
    fun `publishes without sykmelding and skips OCR when active patient identifiers are missing`() =
        runTest {
            coEvery { safDokumentClient.getDocument(any(), any(), any(), any(), any()) } returns
                byteArrayOf(1)
            val patients =
                listOf(null, pasient.copy(identer = emptyList())) +
                    listOf(PdlIdentgruppe.AKTORID, PdlIdentgruppe.FOLKEREGISTERIDENT).map { group ->
                        pasient.copy(
                            identer =
                                pasient.identer.map {
                                    if (it.gruppe == group) it.copy(historisk = true) else it
                                }
                        )
                    }

            for (patient in patients) {
                service.processSykmelding(journalpostMetadata, journalpostId, patient)
            }

            assertEquals(patients.size, published.size)
            published.forEach { message ->
                val nasjonal = assertIs<Nasjonal>(message)
                assertEquals(journalpostId, nasjonal.journalpostId)
                assertEquals(journalpostMetadata.dokumenter, nasjonal.dokumenter)
                assertNull(nasjonal.sykmelding)
            }
            verify(exactly = 0) { ocrService.tryToParseSykmeldingOcr(any()) }
        }
}
