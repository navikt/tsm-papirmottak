package no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients

import arrow.core.Either
import arrow.core.right
import no.nav.tsm.ktor.core.SimpleNavn
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderGodkjenning
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderKode
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderMedHpr

class TsmBehandlerLocalClient : TsmBehandlerClient {
    private val logger = logger()

    override suspend fun getSykmelderByHpr(
        behandlerHpr: String
    ): Either<TsmBehandlerClient.BehandlerErrors, SykmelderMedHpr> {
        if (behandlerHpr == "brokenHpr") {
            logger.info("HprMock: Got brokenHpr, mocking failure.")

            throw IllegalStateException("HprMock: Simulated failure for brokenHpr")
        }

        if (behandlerHpr == "hprButHasBrokenFnrAndNoGodkjenninger") {
            logger.info(
                "HprMock: Got hprButHasBrokenFnrAndNoGodkjenninger, mocking broken FNR with no godkjenninger."
            )

            return SykmelderMedHpr(
                    ident = "brokenFnr",
                    hprNummer = "hprButHasBrokenFnrAndNoGodkjenninger",
                    navn = SimpleNavn(fornavn = "Test", mellomnavn = null, etternavn = "Test"),
                    godkjenninger = emptyList(),
                    suspendert = false,
                )
                .right()
        }

        if (behandlerHpr == "hprButFnrIsSuspended") {
            logger.info(
                "HprMock: Got hprButFnrIsSuspended, returning as normal and letting mock handle the rest"
            )

            return SykmelderMedHpr(
                    ident = "suspendertFnr",
                    hprNummer = "hprButFnrIsSuspended",
                    navn = SimpleNavn(fornavn = "Test", mellomnavn = null, etternavn = "Test"),
                    godkjenninger = aktivLegeGodkjenninger,
                    suspendert = true,
                )
                .right()
        }

        logger.info("HprMock: Got $behandlerHpr, mocking normal response.")
        return SykmelderMedHpr(
                ident = "09099012345",
                hprNummer = behandlerHpr,
                navn = SimpleNavn(fornavn = "Test", mellomnavn = null, etternavn = "Test"),
                godkjenninger = aktivLegeGodkjenninger,
                suspendert = false,
            )
            .right()
    }
}

private val aktivLegeGodkjenninger: List<SykmelderGodkjenning> =
    listOf(
        SykmelderGodkjenning(
            helsepersonellkategori = SykmelderKode(aktiv = true, oid = 0, verdi = "LE"),
            autorisasjon = SykmelderKode(aktiv = true, oid = 7704, verdi = "1"),
            tillegskompetanse = null,
        )
    )
