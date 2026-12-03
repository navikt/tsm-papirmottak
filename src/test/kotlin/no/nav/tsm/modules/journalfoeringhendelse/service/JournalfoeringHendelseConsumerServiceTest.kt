package no.nav.tsm.modules.journalfoeringhendelse.service

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlin.test.Test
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
            pdlClient = mockk(),
            utenlandskSykmeldingService = mockk(),
            norskSykmeldingService = mockk(),
        )

    @Test
    fun `fetches metadata for all relevant channels and event types`() = runTest {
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

        for (mottakskanal in Mottakskanal.entries) {
            for (hendelsestype in HendelsesType.entries) {
                journalfoeringHendelseConsumerService.handleRecord(
                    record(mottakskanal.name, hendelsestype.verdi)
                )
            }
        }
        val getJournalpostMetadataCalls = Mottakskanal.entries.size * HendelsesType.entries.size

        coVerify(exactly = getJournalpostMetadataCalls) {
            safJournalpostClient.getJournalpostMetadata("123456789")
        }
    }

    @Test
    fun `ignores unrecognized channels and event types`() = runTest {
        val records =
            listOf(
                record(mottakskanal = "UKJENT"),
                record(mottakskanal = "skan_im"),
                record(mottakskanal = ""),
                record(hendelsestype = "UkjentHendelse"),
                record(hendelsestype = "journalpostmottatt"),
                record(hendelsestype = "MidlertidigJournalfort"),
                record(hendelsestype = ""),
            )

        for (record in records) {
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
