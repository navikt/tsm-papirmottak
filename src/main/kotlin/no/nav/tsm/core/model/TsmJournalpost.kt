package no.nav.tsm.core.model

import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Dokument

enum class SykmeldingJournalpostType {
    NASJONAL,
    UTENLANDSK,
}

sealed interface SykmeldingJournalpost {
    val type: SykmeldingJournalpostType
    val journalpostId: String
    val dokumenter: List<Dokument>
}

data class Nasjonal(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.NASJONAL,
    override val journalpostId: String,
    override val dokumenter: List<Dokument>,
    val sykmelding: DigitalisertSykmelding,
) : SykmeldingJournalpost

data class Utenlandsk(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.UTENLANDSK,
    override val journalpostId: String,
    override val dokumenter: List<Dokument>,
    val sykmelding: UtenlandskSykmelding,
) : SykmeldingJournalpost
