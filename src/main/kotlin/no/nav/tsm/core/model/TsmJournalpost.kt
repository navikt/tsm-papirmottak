package no.nav.tsm.core.model

import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Dokument

enum class SykmeldingJournalpostType {
    NASJONAL,
    UTENLANDSK,
}

sealed interface SykmeldingJournalpost {
    val type: SykmeldingJournalpostType
    val journalpostId: String
    val sykmelding: DigitalisertSykmelding
    val dokumenter: List<Dokument>
}

data class NasjonalSykmelding(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.NASJONAL,
    override val journalpostId: String,
    override val sykmelding: DigitalisertSykmelding,
    override val dokumenter: List<Dokument>,
) : SykmeldingJournalpost

data class UtenlandskSykmelding(
    override val type: SykmeldingJournalpostType,
    override val journalpostId: String,
    override val sykmelding: DigitalisertSykmelding,
    override val dokumenter: List<Dokument>,
) : SykmeldingJournalpost
