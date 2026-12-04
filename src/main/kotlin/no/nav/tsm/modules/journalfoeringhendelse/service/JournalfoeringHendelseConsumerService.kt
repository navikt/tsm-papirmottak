package no.nav.tsm.modules.journalfoeringhendelse.service

import arrow.core.getOrElse
import no.nav.joarkjournalfoeringhendelser.JournalfoeringHendelseRecord
import no.nav.tsm.ktor.logger
import no.nav.tsm.ktor.teamLogger
import no.nav.tsm.modules.journalfoeringhendelse.model.HendelsesType
import no.nav.tsm.modules.journalfoeringhendelse.model.Mottakskanal
import no.nav.tsm.modules.journalfoeringhendelse.model.Tema
import no.nav.tsm.modules.journalfoeringhendelse.pdl.PdlClient
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafJournalpostClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.BrukerIdType
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.service.NorskSykmeldingService
import no.nav.tsm.modules.utenlandsksykmelding.service.UtenlandskSykmeldingService

class JournalfoeringHendelseConsumerService(
    private val safjournalpostClient: SafJournalpostClient,
    private val pdlClient: PdlClient,
    private val utenlandskSykmeldingService: UtenlandskSykmeldingService,
    private val norskSykmeldingService: NorskSykmeldingService,
) {
    private val logger = logger()
    private val teamlogger = teamLogger()
    private val temaSym = Tema.SYM

    suspend fun handleRecord(record: JournalfoeringHendelseRecord) {

        val journalpostId = record.journalpostId.toString()
        val temaNytt = record.temaNytt.toString()
        val mottaksKanal = record.mottaksKanal.toString()
        val hendelsesType = record.hendelsesType.toString()

        if (isRelevantSykmeldingJournalpost(temaNytt, mottaksKanal, hendelsesType)) {
            logger.info(
                "Received a JournalfoeringHendelseRecord ${record.hendelsesId} and" +
                    " journalpostId: $journalpostId fra mottaksKanal: $mottaksKanal og hendelsesType: $hendelsesType "
            )

            val journalpostMetadata =
                safjournalpostClient.getJournalpostMetadata(journalpostId)
                    ?: throw IllegalStateException(
                        "Unable to find journalpost with id $journalpostId"
                    )

            logger.info(
                "Journalpostid: $journalpostId er gjelderUtland: ${journalpostMetadata.gjelderUtland}"
            )

            if (journalpostMetadata.jpErIkkeJournalfort) {
                val pasient = hentBrukerId(journalpostMetadata, journalpostId)

                teamlogger.info(
                    "Got PDL person ident ${pasient?.identer?.first { !it.historisk && it.gruppe == PdlIdentgruppe.FOLKEREGISTERIDENT }?.ident} for journalpostId: $journalpostId"
                )

                if (journalpostMetadata.gjelderUtland) {
                    utenlandskSykmeldingService.sendToKafka()
                } else {
                    norskSykmeldingService.processSykmelding(
                        journalpostMetadata = journalpostMetadata,
                        journalpostId = journalpostId,
                        pasient = pasient,
                    )
                }
            } else {
                logger.info(
                    "Received a JournalfoeringHendelseRecord has already been Journalført with hendelsesId: ${record.hendelsesId} and journalpostId: ${record.journalpostId}"
                )
            }
        } else {
            logger.debug(
                "Received a JournalfoeringHendelseRecord that we do not want ${record.hendelsesId} and journalpostId: $journalpostId"
            )
        }
    }

    private suspend fun hentBrukerId(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
    ) =
        journalpostMetadata.bruker.let {
            if (it.id.isNullOrEmpty() || it.type.isNullOrEmpty()) {
                logger.info(
                    "Mottatt papirsykmelding der bruker mangler journalpost: $journalpostId"
                )
                null
            } else {
                hentBrukerIdFraJournalpost(journalpostMetadata)?.let { ident ->
                    pdlClient.getPerson(ident).getOrElse { null }
                }
            }
        }

    private fun hentBrukerIdFraJournalpost(journalpost: JournalpostMetadata): String? {
        val bruker = journalpost.bruker
        val brukerId =
            bruker.id
                ?: throw IllegalStateException(
                    "Journalpost missing brukerId; this should not be able to happen"
                )
        return if (
            bruker.type == BrukerIdType.AKTOERID.name || bruker.type == BrukerIdType.FNR.name
        ) {
            brukerId
        } else {
            null
        }
    }

    private fun isRelevantSykmeldingJournalpost(
        tema: String,
        mottaksKanal: String,
        hendelsesType: String,
    ) =
        tema == temaSym.name &&
            Mottakskanal.entries.any { it.name == mottaksKanal } &&
            HendelsesType.entries.any { it.verdi == hendelsesType }
}
