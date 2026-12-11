package no.nav.tsm.modules.norsksykmelding.service

import io.mockk.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import no.nav.tsm.core.model.DigitalisertSykmeldingAktivitet
import no.nav.tsm.core.model.Nasjonal
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.ktor.kafka.producer.KafkaRecordProducer
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.norsksykmelding.mapper.NorskSykemledingMapper
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.arkivDokument
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.digitalisertSykmelding
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.journalpostId
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.journalpostMetadata
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.ocrSykmelding
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.originalDokument
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.parsed
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.sykmeldingId
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingTestData.unsuccessfulResults
import no.nav.tsm.sykmelding.model.CheckboxState
import no.nav.tsm.sykmelding.model.OcrParserAktivitet
import no.nav.tsm.sykmelding.model.OcrValue

class NorskSykmeldingServiceTest {
    private val ocrService = mockk<OcrService>()
    private val safDokumentClient = mockk<SafDokumentClient>()
    private val tsmJournalpostProducer = mockk<KafkaRecordProducer<SykmeldingJournalpost>>()
    private val published = mutableListOf<SykmeldingJournalpost>()
    private val norskSykemledingMapper = NorskSykemledingMapper()
    private val service =
        NorskSykmeldingService(
            ocrService,
            safDokumentClient,
            tsmJournalpostProducer,
            norskSykemledingMapper,
        )

    init {
        every { tsmJournalpostProducer.send(any(), capture(published)) } returns mockk()
    }

    @Test
    fun `maps parsed OCR data to the expected digitalisert sykmelding`() {
        val actual = norskSykemledingMapper.toDigitalisertSykmelding(parsed)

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
                sykmelder = digitalisertSykmelding.sykmelder?.copy(behandletDato = null),
            )

        assertEquals(expected, norskSykemledingMapper.toDigitalisertSykmelding(partial))
    }

    @Test
    fun `publishes a national journalpost for a parsed sykmelding`() = runTest {
        service.handleOCRParsingResult(parsed, sykmeldingId, journalpostId, journalpostMetadata)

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
        verify(exactly = 1) { tsmJournalpostProducer.send(sykmeldingId, published.single()) }
    }

    @Test
    fun `publishes once without sykmelding for each unsuccessful OCR result`() = runTest {
        val expected =
            Nasjonal(
                journalpostId = journalpostId,
                dokumenter = journalpostMetadata.dokumenter,
                sykmeldingId = sykmeldingId,
                sykmelding = null,
            )

        for (result in unsuccessfulResults) {
            clearMocks(tsmJournalpostProducer, answers = false)

            service.handleOCRParsingResult(result, sykmeldingId, journalpostId, journalpostMetadata)

            verify(exactly = 1) { tsmJournalpostProducer.send(sykmeldingId, expected) }
            verify(exactly = 1) { tsmJournalpostProducer.send(any(), any()) }
        }
    }

    @Test
    fun `publishes the parsed sykmelding even when OCR has no readable HPR number`() = runTest {
        val expected =
            Nasjonal(
                journalpostId = journalpostId,
                dokumenter = journalpostMetadata.dokumenter,
                sykmeldingId = sykmeldingId,
                sykmelding =
                    digitalisertSykmelding.copy(
                        sykmelder = digitalisertSykmelding.sykmelder?.copy(hpr = null)
                    ),
            )

        for (hprValue in listOf(null, OcrValue.Unreadable("???", "Not an HPR number"))) {
            clearMocks(tsmJournalpostProducer, answers = false)
            val withoutHpr =
                parsed.copy(
                    sykmelding =
                        ocrSykmelding.copy(behandler = ocrSykmelding.behandler.copy(hpr = hprValue))
                )

            service.handleOCRParsingResult(
                withoutHpr,
                sykmeldingId,
                journalpostId,
                journalpostMetadata,
            )

            verify(exactly = 1) { tsmJournalpostProducer.send(sykmeldingId, expected) }
            verify(exactly = 1) { tsmJournalpostProducer.send(any(), any()) }
        }
    }

    @Test
    fun `propagates Kafka publishing failures`() {
        val failure = IllegalStateException("Kafka is unavailable")
        every { tsmJournalpostProducer.send(any(), any()) } throws failure

        val thrown =
            assertFailsWith<IllegalStateException> {
                service.handleOCRParsingResult(
                    parsed,
                    sykmeldingId,
                    journalpostId,
                    journalpostMetadata,
                )
            }

        assertSame(failure, thrown)
        verify(exactly = 1) {
            tsmJournalpostProducer.send(
                sykmeldingId,
                Nasjonal(
                    journalpostId = journalpostId,
                    dokumenter = journalpostMetadata.dokumenter,
                    sykmeldingId = sykmeldingId,
                    sykmelding = digitalisertSykmelding,
                ),
            )
        }
        verify(exactly = 1) { tsmJournalpostProducer.send(any(), any()) }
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

        service.processSykmelding(journalpostMetadata, journalpostId)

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
        verify(exactly = 1) { tsmJournalpostProducer.send(message.sykmeldingId, message) }
        coVerify(exactly = 2) { safDokumentClient.getDocument(any(), any(), any(), any(), any()) }
        verify(exactly = 1) {
            ocrService.tryToParseSykmeldingOcr(mapOf(arkivDokument to pdf, originalDokument to xml))
        }
    }
}
