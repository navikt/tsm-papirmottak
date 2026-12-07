package no.nav.tsm.modules.journalfoeringhendelse.saf

import io.ktor.http.ContentType
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.response.respondText
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.coEvery
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertNull
import no.nav.tsm.core.Environment
import no.nav.tsm.core.Runtime
import no.nav.tsm.ktor.nais.RuntimeCluster

class SafJournalpostClientTest {

    private val safTokenClientMock = mockk<SafTokenClient>()
    private val environment: Environment =
        Environment(
            runtime = Runtime(env = RuntimeCluster.LOCAL, name = "test-app"),
            safEndpoint = "http://localhost:8818",
            tsmPdlCacheEndpoint = "http://localhost:8819/",
            tsmBehandlerEndpoint = "http://localhost:8820/",
        )

    @Test
    fun `Should return null when getJournalpostMetadata call failed`() = testApplication {
        val journalpostId = "1213234"

        val safEndpoint = environment.safEndpoint

        environment { config = MapApplicationConfig() }

        externalServices {
            hosts(safEndpoint) {
                routing {
                    post("/graphql") {
                        call.respondText("null", contentType = ContentType.Application.Json)
                    }
                }
            }
        }

        coEvery { safTokenClientMock.token() } returns "test-token"

        val safJournalpostClient =
            SafJournalpostClient(
                safTokenClient = safTokenClientMock,
                httpClient = client,
                environment = environment,
                safEndpoint = safEndpoint,
            )

        val findJournalpostResponse = safJournalpostClient.getJournalpostMetadata(journalpostId)

        assertNull(findJournalpostResponse)
    }
}
