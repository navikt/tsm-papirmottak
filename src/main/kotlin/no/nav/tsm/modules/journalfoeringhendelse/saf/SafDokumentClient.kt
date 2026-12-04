package no.nav.tsm.modules.journalfoeringhendelse.saf

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.serialization.jackson3.jackson
import java.io.IOException
import no.nav.tsm.core.Environment

class SafDokumentClient(
    private val safTokenClient: SafTokenClient,
    httpClient: HttpClient,
    environment: Environment,
    private val safEndpoint: String = environment.safEndpoint,
    private val appName: String = environment.runtime.name,
) {

    private val httpClient: HttpClient = httpClient.config {
        install(ContentNegotiation) { jackson {} }
        install(HttpRequestRetry) {
            retryOnServerErrors(maxRetries = 3)
            exponentialDelay()
        }
    }

    suspend fun getDocument(
        journalpostId: String,
        dokumentInfoId: String,
        dokumentFilType: String,
        variantFormat: String,
        sykmeldingId: String,
    ): ByteArray {

        val token = safTokenClient.token()

        val httpResponse: HttpResponse =
            httpClient.get(
                "$safEndpoint/rest/hentdokument/$journalpostId/$dokumentInfoId/${variantFormat}"
            ) {
                accept(contentTypeForFilType(dokumentFilType))
                header("Authorization", "Bearer $token")
                header("Nav-Callid", sykmeldingId)
                header("Nav-Consumer-Id", appName)
            }
        when (httpResponse.status) {
            HttpStatusCode.InternalServerError -> {
                logger.error(
                    "Saf hentdokument svarte med feilmelding ved henting av ${dokumentFilType}-dokument for sykmeldingId $sykmeldingId"
                )
                throw IOException(
                    "Saf hentdokument svarte med feilmelding ved henting av ${dokumentFilType}-dokument for or sykmeldingId $sykmeldingId"
                )
            }

            NotFound -> {
                logger.error(
                    "Saf svarte med svarte med ${dokumentFilType}-dokumentet finnes ikke for sykmeldingId $sykmeldingId"
                )
                throw IOException(
                    "Saf svarte med fant ikke ${dokumentFilType}-dokumentet for sykmeldingId $sykmeldingId"
                )
            }

            else -> {
                logger.info("Hentet ${dokumentFilType}-dokument for for sykmeldingId $sykmeldingId")
                return httpResponse.body<ByteArray>()
            }
        }
    }

    private fun contentTypeForFilType(filType: String): ContentType {
        return when (filType.lowercase()) {
            "pdf" -> ContentType.Application.Pdf
            "xml" -> ContentType.Application.Xml
            "json" -> ContentType.Application.Json
            "txt" -> ContentType.Text.Plain
            else -> ContentType.Application.OctetStream
        }
    }
}
