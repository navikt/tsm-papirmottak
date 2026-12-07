package no.nav.tsm.core.model

import no.nav.tsm.modules.journalfoeringhendelse.saf.models.Dokument
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentMedTittel

enum class SykmeldingJournalpostType {
    NASJONAL,
    UTENLANDSK,
    UKJENT
}

sealed interface SykmeldingJournalpost {
    val type: SykmeldingJournalpostType
    val journalpostId: String
    val dokumenter: List<DokumentMedTittel>
    val sykmeldingId: String
}

data class Nasjonal(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.NASJONAL,
    override val journalpostId: String,
    override val dokumenter: List<DokumentMedTittel>,
    override val sykmeldingId: String,
    val sykmelding: DigitalisertSykmelding,
) : SykmeldingJournalpost

data class Utenlandsk(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.UTENLANDSK,
    override val journalpostId: String,
    override val dokumenter: List<DokumentMedTittel>,
    override val sykmeldingId: String,
) : SykmeldingJournalpost

data class Ukjent(
    override val type: SykmeldingJournalpostType = SykmeldingJournalpostType.UKJENT,
    override val journalpostId: String,
    override val dokumenter: List<DokumentMedTittel>,
    override val sykmeldingId: String,
) : SykmeldingJournalpost