package no.nav.tsm.modules.journalfoeringhendelse

import io.ktor.server.application.*
import io.ktor.server.plugins.di.*
import kotlin.time.Duration.Companion.seconds
import no.nav.tsm.core.Environment
import no.nav.tsm.ktor.di.dynamicDependencies
import no.nav.tsm.ktor.kafka.consumer.KafkaConsumer
import no.nav.tsm.modules.journalfoeringhendelse.avro.JournalfoeringHendelseAvroTopic
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafJournalpostClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafTokenClient
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingService
import no.nav.tsm.modules.utenlandsksykmelding.service.UtenlandskSykmeldingService

fun Application.configureJournalfoeringHendelse() {

    dynamicDependencies {
        local { provide(SafTokenClient.Local::class) }
        cloud { provide(SafTokenClient.Remote::class) }
    }

    dependencies { provide(SafJournalpostClient::class) }

    val safJournalpostClient: SafJournalpostClient by dependencies
    val utenlandskSykmeldingService: UtenlandskSykmeldingService by dependencies
    val norskSykmeldingService: NorskSykmeldingService by dependencies

    configureConsumer(safJournalpostClient, utenlandskSykmeldingService, norskSykmeldingService)
}

private fun Application.configureConsumer(
    safJournalpostClient: SafJournalpostClient,
    utenlandskSykmeldingService: UtenlandskSykmeldingService,
    norskSykmeldingService: NorskSykmeldingService,
) {

    val env: Environment by dependencies

    val topic =
        JournalfoeringHendelseAvroTopic(
            environment.config.config("kafka.schemaRegistry"),
            safJournalpostClient,
            utenlandskSykmeldingService,
            norskSykmeldingService,
        )

    install(KafkaConsumer) {
        clientId = env.runtime.name
        groupId = "tsm-papirmottak-consumer"
        pollDuration = 10.seconds
        retryDuration = 60.seconds

        topics += topic
    }

    monitor.subscribe(ApplicationStopped) { topic.close() }
}
