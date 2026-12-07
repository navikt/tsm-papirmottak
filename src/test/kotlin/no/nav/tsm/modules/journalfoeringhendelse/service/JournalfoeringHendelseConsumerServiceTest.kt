package no.nav.tsm.modules.journalfoeringhendelse.service

import arrow.core.right
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import no.nav.joarkjournalfoeringhendelser.JournalfoeringHendelseRecord
import no.nav.tsm.modules.journalfoeringhendelse.model.HendelsesType
import no.nav.tsm.modules.journalfoeringhendelse.model.Mottakskanal
import no.nav.tsm.modules.journalfoeringhendelse.model.Tema
import no.nav.tsm.modules.journalfoeringhendelse.pdl.PdlClient
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdent
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlPerson
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafJournalpostClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Bruker
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata

class JournalfoeringHendelseConsumerServiceTest {
    private val safJournalpostClient = mockk<SafJournalpostClient>()
    private val pdlClient = mockk<PdlClient>()
    private val journalfoeringHendelseConsumerService =
        JournalfoeringHendelseConsumerService(
            safjournalpostClient = safJournalpostClient,
            pdlClient = pdlClient,
            utenlandskSykmeldingService = mockk(),
            norskSykmeldingService = mockk(),
        )

    @Test
    fun `recognizes all relevant channels and event types`() {
        for (mottakskanal in Mottakskanal.entries) {
            for (hendelsestype in HendelsesType.entries) {
                assertTrue(
                    journalfoeringHendelseConsumerService.isRelevantSykmeldingJournalpost(
                        tema = Tema.SYM.name,
                        mottaksKanal = mottakskanal.name,
                        hendelsesType = hendelsestype.verdi,
                    ),
                    "Expected ${mottakskanal.name} and ${hendelsestype.verdi} to be relevant",
                )
            }
        }
    }

    @Test
    fun `fetches metadata for relevant records`() = runTest {
        coEvery { safJournalpostClient.getJournalpostMetadata("123456789") } returns
            JournalpostMetadata(
                bruker = Bruker(null, null),
                dokumenter = emptyList(),
                jpErIkkeJournalfort = false,
                gjelderUtland = false,
                datoOpprettet = null,
                dokumentInfoIdPdf = "",
                alleDokumenter = emptyList(),
            )

        journalfoeringHendelseConsumerService.handleRecord(record())

        coVerify(exactly = 1) { safJournalpostClient.getJournalpostMetadata("123456789") }
    }

    @Test
    fun `ignores unrecognized channels and event types`() = runTest {
        val recordsNotIntrestedIn =
            listOf(
                record(mottakskanal = "UKJENT"),
                record(mottakskanal = "skan_im"),
                record(mottakskanal = ""),
                record(hendelsestype = "UkjentHendelse"),
                record(hendelsestype = "journalpostmottatt"),
                record(hendelsestype = "MidlertidigJournalfort"),
                record(hendelsestype = ""),
            )

        for (record in recordsNotIntrestedIn) {
            journalfoeringHendelseConsumerService.handleRecord(record)
        }

        coVerify(exactly = 0) { safJournalpostClient.getJournalpostMetadata(any()) }
    }

    @Test
    fun `should ignore other temas`() = runTest {
        for (tema in listOf("PEN", "sym", "")) {
            journalfoeringHendelseConsumerService.handleRecord(record(tema = tema))
        }

        coVerify(exactly = 0) { safJournalpostClient.getJournalpostMetadata(any()) }
    }

    @Test
    fun `should fetch pasientIdent`() = runTest {
        val journalpostId = "123456789"
        val excpetedPasientIdent = "123456767"

        coEvery { pdlClient.getPerson(excpetedPasientIdent) } answers
            {
                PdlPerson(
                        foedselsdato = LocalDate.parse("1990-01-01"),
                        identer =
                            listOf(
                                PdlIdent(
                                    ident = excpetedPasientIdent,
                                    gruppe = PdlIdentgruppe.FOLKEREGISTERIDENT,
                                    historisk = false,
                                ),
                                PdlIdent(
                                    ident = "12345678912345",
                                    gruppe = PdlIdentgruppe.AKTORID,
                                    historisk = false,
                                ),
                            ),
                    )
                    .right()
            }

        coEvery { safJournalpostClient.getJournalpostMetadata(journalpostId) } returns
            JournalpostMetadata(
                bruker = Bruker(excpetedPasientIdent, "FNR"),
                dokumenter = emptyList(),
                jpErIkkeJournalfort = false,
                gjelderUtland = false,
                datoOpprettet = null,
                dokumentInfoIdPdf = "",
                alleDokumenter = emptyList(),
            )

        val journalpostMetadata =
            safJournalpostClient.getJournalpostMetadata(journalpostId)
                ?: throw IllegalStateException("Unable to find journalpost with id $journalpostId")

        val pasient =
            journalfoeringHendelseConsumerService.hentBrukerId(journalpostMetadata, journalpostId)
        val pasientIdentFolkeregistert =
            pasient
                ?.identer
                ?.first { !it.historisk && it.gruppe == PdlIdentgruppe.FOLKEREGISTERIDENT }
                ?.ident

        assertEquals(excpetedPasientIdent, pasientIdentFolkeregistert)
    }

    private fun record(
        mottakskanal: String = Mottakskanal.SKAN_IM.name,
        hendelsestype: String = HendelsesType.JOURNALPOST_MOTTATT.verdi,
        tema: String = Tema.SYM.name,
    ): JournalfoeringHendelseRecord =
        JournalfoeringHendelseRecord.newBuilder()
            .setHendelsesId("test-event")
            .setVersjon(1)
            .setHendelsesType(hendelsestype)
            .setJournalpostId(123456789L)
            .setJournalpostStatus("MOTTATT")
            .setTemaGammelt("")
            .setTemaNytt(tema)
            .setMottaksKanal(mottakskanal)
            .setKanalReferanseId("test-reference")
            .setBehandlingstema("")
            .build()
}
