package no.nav.tsm.modules.journalfoeringhendelse.service

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import no.nav.joarkjournalfoeringhendelser.JournalfoeringHendelseRecord
import no.nav.tsm.modules.journalfoeringhendelse.model.HendelsesType
import no.nav.tsm.modules.journalfoeringhendelse.model.Mottakskanal
import no.nav.tsm.modules.journalfoeringhendelse.model.Tema
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafJournalpostClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Bruker
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata

class JournalfoeringHendelseConsumerServiceTest {
    private val safJournalpostClient = mockk<SafJournalpostClient>()
    private val journalfoeringHendelseConsumerService =
        JournalfoeringHendelseConsumerService(
            safjournalpostClient = safJournalpostClient,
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
    fun `returns the journalpost user ID only for supported types`() {
        val cases =
            listOf(
                Bruker("12345678901", "FNR") to "12345678901",
                Bruker("12345678912345", "AKTOERID") to "12345678912345",
                Bruker("123456789", "ORGNR") to null,
                Bruker(null, "FNR") to null,
                Bruker("", "FNR") to null,
                Bruker("12345678901", null) to null,
            )

        for ((bruker, expectedId) in cases) {
            val journalpostMetadata =
                JournalpostMetadata(
                    bruker = bruker,
                    dokumenter = emptyList(),
                    jpErIkkeJournalfort = false,
                    gjelderUtland = false,
                    datoOpprettet = null,
                    dokumentInfoIdPdf = "",
                    alleDokumenter = emptyList(),
                )
            assertEquals(
                expectedId,
                journalfoeringHendelseConsumerService.hentBrukerId(journalpostMetadata, "123456789"),
            )
        }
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
