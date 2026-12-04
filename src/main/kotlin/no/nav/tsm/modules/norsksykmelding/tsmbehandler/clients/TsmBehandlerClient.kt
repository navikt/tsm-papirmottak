package no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients

import arrow.core.Either
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients.model.SykmelderMedHpr

sealed interface BehandlerQuery {
    enum class QueryType {
        HPR
    }

    val id: String
    val type: QueryType

    data class HprQuery(override val id: String) : BehandlerQuery {
        override val type = QueryType.HPR
    }
}

sealed interface TsmBehandlerClient {
    enum class BehandlerErrors {
        NotFound,
        Unknown,
    }

    suspend fun getSykmelderByHpr(behandlerHpr: String): Either<BehandlerErrors, SykmelderMedHpr>
}
