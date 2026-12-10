package no.nav.tsm.modules.utenlandsksykmelding.service

import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.core.model.SykmeldingJournalpostType
import no.nav.tsm.core.model.Utenlandsk
import no.nav.tsm.ktor.kafka.producer.KafkaRecordProducer
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentMedTittel
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import java.util.UUID

private val logger = logger()


class UtenlandskSykmeldingService(
    private val tsmJournalposterProducer: KafkaRecordProducer<SykmeldingJournalpost>
) {

    fun processSykmelding(journalpostMetadata: JournalpostMetadata, journalpostId: String) {
        val sykmeldingId = UUID.randomUUID().toString()

        val utenlandskJournalpost = toUtenlandskJournalpost(
            sykmeldingId = sykmeldingId,
            journalpostId = journalpostId,
            dokumenter = journalpostMetadata.dokumenter
        )

        sendToKafka(utenlandskJournalpost)

    }

    private fun toUtenlandskJournalpost(
        sykmeldingId: String,
        journalpostId: String,
        dokumenter: List<DokumentMedTittel>,
    ): Utenlandsk {
        return Utenlandsk(
            type = SykmeldingJournalpostType.UTENLANDSK,
            journalpostId = journalpostId,
            dokumenter = dokumenter,
            sykmeldingId = sykmeldingId,
        )
    }

    fun sendToKafka(utenlandskJournalpost: Utenlandsk) {
        try {
            tsmJournalposterProducer.send(
                utenlandskJournalpost.sykmeldingId,
                utenlandskJournalpost,
            )
            logger.info(
                "Message utenlandskJournalpost sendt to kafka sykmeldingId: ${utenlandskJournalpost.sykmeldingId}, journalpostId: ${utenlandskJournalpost.journalpostId}"
            )
        } catch (ex: Exception) {
            logger.error(
                "Failed to send utenlandskJournalpost to kafka for sykmeldingId: ${utenlandskJournalpost.sykmeldingId}, journalpostId: ${utenlandskJournalpost.journalpostId}"
            )
            throw ex
        }


    }
}
