package no.nav.tsm.modules.journalfoeringhendelse.model

enum class Mottakskanal {
    SKAN_NETS,
    SKAN_IM,
    NAV_NO,
    EESSI,
}

enum class HendelsesType(val verdi: String) {
    MIDLERTIDIG_JOURNALFOERT("MidlertidigJournalført"),
    JOURNALPOST_MOTTATT("JournalpostMottatt"),
    TEMA_ENDRET("TemaEndret"),
}

enum class Tema {
    SYM
}
