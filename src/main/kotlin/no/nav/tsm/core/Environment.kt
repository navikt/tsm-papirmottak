package no.nav.tsm.core

import io.ktor.server.config.*
import no.nav.tsm.ktor.nais.RuntimeCluster
import no.nav.tsm.ktor.nais.getRuntimeCluster

class Runtime(val env: RuntimeCluster, val name: String)

class Environment(
    val runtime: Runtime,
    val safEndpoint: String,
    val tsmPdlCacheEndpoint: String,
    val tsmBehandlerEndpoint: String,
)

fun initializeEnvironment(config: ApplicationConfig): Environment {

    return Environment(
        runtime =
            Runtime(env = getRuntimeCluster(), name = config.property("app.name").getString()),
        safEndpoint = config.property("external.safEndpoint").getAs(),
        tsmPdlCacheEndpoint = config.property("external.tsmPdlCacheEndpoint").getAs(),
        tsmBehandlerEndpoint = config.property("external.tsmBehandlerEndpoint").getAs(),
    )
}
