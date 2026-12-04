package no.nav.tsm.modules.utenlandsksykmelding.service

class UtenlandskSykmeldingService {
    /* class UtenlandskSykmeldingService(
    *     private val tsmJournalposterProducer: KafkaRecordProducer<SykmeldingJournalpost>){
    *
    * }

    * */

    fun mapTosykmeldingJournalpost() {}

    fun sendToKafka() {
        // TODO do this last
        /*
        fun sendToKafka(sykmeldingJournalpost: SykmeldingJournalpost) {
        try {
            tsmJournalposterProducer.send(
                sykmeldingJournalpost.sykmeldingId,
                sykmeldingJournalpost,
            )
            logger.info(
                "Message sykmeldingJournalpost sendt to kafka sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}"
            )
        } catch (ex: Exception) {
            logger.error(
                "Failed to send message to kafka for sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}
            )
            throw ex
        }

        }
          */

    }
}
