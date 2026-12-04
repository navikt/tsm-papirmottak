package no.nav.tsm.modules.norsksykmelding.tsmbehandler.service

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.right
import io.opentelemetry.instrumentation.annotations.WithSpan
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.TsmBehandlerClient
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderMedHpr
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.model.Sykmelder

class TsmBehandlerService(private val tsmBehandlerClient: TsmBehandlerClient) {

    enum class SykmelderErrors {
        HprUnknownError,
        SuspendertNotFound,
        SuspendertUnknownError,
    }

    @WithSpan
    suspend fun byHpr(hpr: String): Either<SykmelderErrors, Sykmelder> = either {
        val sykmelderMedHpr: SykmelderMedHpr =
            tsmBehandlerClient
                .getSykmelderByHpr(behandlerHpr = hpr)
                .mapLeft {
                    when (it) {
                        TsmBehandlerClient.BehandlerErrors.NotFound ->
                            return@either Sykmelder.FinnesIkke
                        TsmBehandlerClient.BehandlerErrors.Unknown ->
                            SykmelderErrors.HprUnknownError
                    }
                }
                .bind()

        return Sykmelder.MedSuspensjon(
                hpr = hpr,
                navn = sykmelderMedHpr.navn,
                ident = sykmelderMedHpr.ident,
                suspendert = sykmelderMedHpr.suspendert,
                godkjenninger = sykmelderMedHpr.godkjenninger,
            )
            .right()
    }
}
