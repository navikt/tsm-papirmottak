package no.nav.tsm.modules.norsksykmelding

import io.ktor.server.application.*
import io.ktor.server.plugins.di.*
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.norsksykmelding.mapper.NorskSykemledingMapper
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingService

fun Application.configureNorskSykmelding() {
    configureDependencies()
}

private fun Application.configureDependencies() {
    dependencies {
        provide<OcrService> { OcrService() }
        provide(SafDokumentClient::class)
        provide(NorskSykmeldingService::class)
        provide(NorskSykemledingMapper::class)
    }
}
