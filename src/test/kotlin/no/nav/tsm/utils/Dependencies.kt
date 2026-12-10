package no.nav.tsm.utils

import io.ktor.server.plugins.di.*
import io.ktor.server.testing.*
import io.mockk.coEvery
import io.mockk.mockk
import java.time.LocalDateTime
import no.nav.tsm.core.Environment
import no.nav.tsm.core.Runtime
import no.nav.tsm.ktor.nais.RuntimeCluster
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafJournalpostClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Bruker
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingService
import no.nav.tsm.modules.utenlandsksykmelding.service.UtenlandskSykmeldingService

fun ApplicationTestBuilder.configureFullIntegrationTests() {
    val mockedSafJournalpostClient = mockk<SafJournalpostClient>()
    val mockedUtenlandskSykmeldingService = mockk<UtenlandskSykmeldingService>()
    val mockedNorskSykmeldingService = mockk<NorskSykmeldingService>()

    application.dependencies {
        provide<Environment> { createIntegrationEnvironment() }
        provide<SafJournalpostClient> { mockedSafJournalpostClient }
        provide<UtenlandskSykmeldingService> { mockedUtenlandskSykmeldingService }
        provide<NorskSykmeldingService> { mockedNorskSykmeldingService }
    }
    coEvery { mockedSafJournalpostClient.getJournalpostMetadata(any()) } answers
        {
            JournalpostMetadata(
                bruker = Bruker("12345678911", "FNR"),
                dokumenter = emptyList(),
                jpErIkkeJournalfort = true,
                gjelderUtland = true,
                datoOpprettet = LocalDateTime.now(),
                dokumentInfoIdPdf = "",
                alleDokumenter = emptyList(),
            )
        }

    coEvery { mockedUtenlandskSykmeldingService.processSykmelding(any(), any()) } answers {}
    coEvery { mockedUtenlandskSykmeldingService.sendToKafka(any()) } answers {}

    coEvery { mockedNorskSykmeldingService.processSykmelding(any(), any()) } answers {}
    coEvery { mockedNorskSykmeldingService.sendToKafka(any()) } answers {}
}

fun createIntegrationEnvironment() =
    Environment(
        runtime = Runtime(env = RuntimeCluster.LOCAL, name = "test-app"),
        safEndpoint = "http://localhost:8818/",
    )
