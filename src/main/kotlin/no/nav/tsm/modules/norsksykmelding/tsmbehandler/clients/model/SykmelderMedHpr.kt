package no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model

import java.time.LocalDateTime
import no.nav.tsm.ktor.core.Navn

data class SykmelderMedHpr(
    val ident: String,
    val navn: Navn,
    val hprNummer: String,
    val godkjenninger: List<SykmelderGodkjenning>,
    val suspendert: Boolean,
)

data class SykmelderGodkjenning(
    val autorisasjon: SykmelderKode?,
    val helsepersonellkategori: SykmelderKode?,
    val tillegskompetanse: List<SykmelderTilleggskompetanse>?,
)

data class SykmelderTilleggskompetanse(
    val avsluttetStatus: SykmelderKode?,
    val gyldig: SykmelderPeriode?,
    val type: SykmelderKode?,
)

data class SykmelderPeriode(val fra: LocalDateTime?, val til: LocalDateTime?)

data class SykmelderKode(val aktiv: Boolean, val oid: Int, val verdi: String?)
