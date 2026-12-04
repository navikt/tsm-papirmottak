package no.nav.tsm.modules.utenlandsksykmelding

import io.ktor.server.application.*
import io.ktor.server.plugins.di.*
import no.nav.tsm.modules.utenlandsksykmelding.service.UtenlandskSykmeldingService

fun Application.configureUtenlandskSykmelding() {
    configureDependencies()
    //     install(KafkaProducer) { clientId = environment.runtime.name }
}

private fun Application.configureDependencies() {

    dependencies {
        /*
        * provide<KafkaRecordProducer<SykmeldingJournalpost>> {
            this@configureDependencies.createProducer(topic = "tsm.journalposter")
        }
        * */
        provide(UtenlandskSykmeldingService::class)
    }
}
