package no.nav.tsm.modules.utenlandsksykmelding

import io.ktor.server.application.*
import io.ktor.server.plugins.di.*
import no.nav.tsm.core.Environment
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.ktor.kafka.producer.KafkaProducer
import no.nav.tsm.ktor.kafka.producer.KafkaRecordProducer
import no.nav.tsm.ktor.kafka.producer.createProducer
import no.nav.tsm.modules.utenlandsksykmelding.service.UtenlandskSykmeldingService

fun Application.configureUtenlandskSykmelding() {
    configureDependencies()
    configureProducer()
}

private fun Application.configureProducer() {
    val environment: Environment by dependencies

    install(KafkaProducer) { clientId = environment.runtime.name }
}

private fun Application.configureDependencies() {

    dependencies {
        provide<KafkaRecordProducer<SykmeldingJournalpost>> {
            this@configureDependencies.createProducer(topic = "tsm.journalposter")
        }
        provide(UtenlandskSykmeldingService::class)
    }
}
