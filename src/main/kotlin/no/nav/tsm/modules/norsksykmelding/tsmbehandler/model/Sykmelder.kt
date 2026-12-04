package no.nav.tsm.modules.norsksykmelding.tsmbehandler.model

import no.nav.tsm.ktor.core.Navn
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderGodkjenning

sealed interface Sykmelder {
    data class MedSuspensjon(
        val hpr: String,
        val navn: Navn,
        val godkjenninger: List<SykmelderGodkjenning>,
        val ident: String,
        val suspendert: Boolean,
    ) : Sykmelder

    object FinnesIkke : Sykmelder
}
