package no.nav.tsm.modules.norsksykmelding

import io.ktor.server.application.*
import io.ktor.server.plugins.di.*
import no.nav.tsm.ktor.di.dynamicDependencies
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingService
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.TsmBehandlerClient
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.TsmBehandlerTokenClient
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.service.TsmBehandlerService

fun Application.configureNorskSykmelding() {
    configureDependencies()
}

private fun Application.configureDependencies() {
    dependencies {
        provide(OcrService::class)
        provide(SafDokumentClient::class)
        provide(NorskSykmeldingService::class)
        provide(TsmBehandlerService::class)
        provide(TsmBehandlerClient::class)
    }

    dynamicDependencies {
        local { provide(TsmBehandlerTokenClient.Local::class) }
        cloud { provide(TsmBehandlerTokenClient.Remote::class) }
    }
}
