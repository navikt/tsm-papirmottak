package no.nav.tsm.modules.journalfoeringhendelse.saf

import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.coEvery
import io.mockk.mockk
import java.io.IOException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import no.nav.tsm.core.Environment
import no.nav.tsm.core.Runtime
import no.nav.tsm.ktor.nais.RuntimeCluster

class SafDokumentClientTest {

    private val safTokenClientMock = mockk<SafTokenClient>()
    private val environment: Environment =
        Environment(
            runtime = Runtime(env = RuntimeCluster.LOCAL, name = "test-app"),
            safEndpoint = "http://localhost:8818",
            tsmPdlCacheEndpoint = "http://localhost:8819/",
            tsmBehandlerEndpoint = "http://localhost:8820/",
        )

    @Test
    fun `Should throw IOException when httpResponse is InternalServerError`() = testApplication {
        val journalpostId = "1213234"
        val dokumentInfoId = "123123"
        val dokumentFilType = "pdf"
        val variantFormat = "ARKIV"
        val sykmeldingId = UUID.randomUUID().toString()
        val safEndpoint = environment.safEndpoint

        environment { config = MapApplicationConfig() }

        externalServices {
            hosts(safEndpoint) {
                routing {
                    get("/rest/hentdokument/$journalpostId/$dokumentInfoId/$variantFormat") {
                        call.respond(HttpStatusCode.InternalServerError)
                    }
                }
            }
        }

        coEvery { safTokenClientMock.token() } returns "test-token"

        val safClient =
            SafDokumentClient(
                safTokenClient = safTokenClientMock,
                httpClient = client,
                environment = environment,
            )

        val exception =
            assertFailsWith<IOException> {
                safClient.getDocument(
                    journalpostId = journalpostId,
                    dokumentInfoId = dokumentInfoId,
                    dokumentFilType = dokumentFilType,
                    variantFormat = variantFormat,
                    sykmeldingId = sykmeldingId,
                )
            }

        assertEquals(
            "Saf hentdokument svarte med feilmelding ved henting av ${dokumentFilType}-dokument for or sykmeldingId $sykmeldingId",
            exception.message,
        )
    }

    @Test
    fun `Should throw IOException when httpResponse is NotFound`() = testApplication {
        val journalpostId = "1213234"
        val dokumentInfoId = "123123"
        val dokumentFilType = "pdf"
        val variantFormat = "ARKIV"
        val sykmeldingId = UUID.randomUUID().toString()
        val safEndpoint = environment.safEndpoint

        environment { config = MapApplicationConfig() }

        externalServices {
            hosts(safEndpoint) {
                routing {
                    get("/rest/hentdokument/$journalpostId/$dokumentInfoId/$variantFormat") {
                        call.respond(HttpStatusCode.NotFound)
                    }
                }
            }
        }

        coEvery { safTokenClientMock.token() } returns "test-token"

        val safClient =
            SafDokumentClient(
                safTokenClient = safTokenClientMock,
                httpClient = client,
                environment = environment,
            )

        val exception =
            assertFailsWith<IOException> {
                safClient.getDocument(
                    journalpostId = journalpostId,
                    dokumentInfoId = dokumentInfoId,
                    dokumentFilType = dokumentFilType,
                    variantFormat = variantFormat,
                    sykmeldingId = sykmeldingId,
                )
            }

        assertEquals(
            "Saf svarte med fant ikke pdf-dokumentet for sykmeldingId $sykmeldingId",
            exception.message,
        )
    }

    @Test
    fun `Should return a ByteArray when all good`() = testApplication {
        val journalpostId = "1213234"
        val dokumentInfoId = "123123"
        val dokumentFilType = "pdf"
        val variantFormat = "ARKIV"
        val sykmeldingId = UUID.randomUUID().toString()
        val safEndpoint = environment.safEndpoint

        environment { config = MapApplicationConfig() }

        externalServices {
            hosts(safEndpoint) {
                routing {
                    get("/rest/hentdokument/$journalpostId/$dokumentInfoId/$variantFormat") {
                        call.respond(HttpStatusCode.OK)
                    }
                }
            }
        }

        coEvery { safTokenClientMock.token() } returns "test-token"

        val safClient =
            SafDokumentClient(
                safTokenClient = safTokenClientMock,
                httpClient = client,
                environment = environment,
            )

        val documentByteArray =
            safClient.getDocument(
                journalpostId = journalpostId,
                dokumentInfoId = dokumentInfoId,
                dokumentFilType = dokumentFilType,
                variantFormat = variantFormat,
                sykmeldingId = sykmeldingId,
            )

        assertNotNull(documentByteArray)
    }
}
