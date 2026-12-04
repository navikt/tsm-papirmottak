package no.nav.tsm.modules.norsksykmelding.tsmbehandler.clients

import no.nav.tsm.core.Environment
import no.nav.tsm.ktor.auth.texas.Texas
import no.nav.tsm.ktor.auth.texas.TexasTarget
import no.nav.tsm.ktor.nais.RuntimeCluster

sealed interface TsmBehandlerTokenClient {
    suspend fun token(): String

    class Local : TsmBehandlerTokenClient {
        override suspend fun token(): String {
            return "token"
        }
    }

    class Remote(private val texas: Texas, private val environment: Environment) :
        TsmBehandlerTokenClient {

        override suspend fun token(): String {
            return texas
                .entraIdToken(
                    namespace = "tsm",
                    app = "tsm-behandler",
                    cluster = environment.runtime.env.toCorrespondingGCP(),
                )
                .token
        }

        private fun RuntimeCluster.toCorrespondingGCP(): TexasTarget {
            return when (this) {
                RuntimeCluster.DEV -> TexasTarget.DEV
                RuntimeCluster.PROD -> TexasTarget.PROD
                else ->
                    throw IllegalStateException(
                        "Unexpected 'app.runtime' configuration: ${this}. Should be one of 'dev-gcp' or 'prod-gcp'"
                    )
            }
        }
    }
}
