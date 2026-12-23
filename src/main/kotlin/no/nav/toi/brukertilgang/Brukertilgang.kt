package no.nav.toi.brukertilgang

import io.javalin.http.HttpStatus
import io.javalin.http.bodyAsClass
import io.javalin.openapi.*
import io.javalin.router.JavalinDefaultRoutingApi
import no.nav.toi.*
import no.nav.toi.kandidatsøk.ModiaKlient
import no.nav.toi.logging.TeamLogLogger
import no.nav.toi.logging.log
import org.opensearch.client.opensearch.OpenSearchClient
import org.opensearch.client.opensearch.core.SearchResponse
import tools.jackson.databind.JsonNode

private const val endepunkt = "/api/brukertilgang"

private data class BrukertilgangRequestDto(
    val fodselsnummer: String?,
    val aktorid: String?,
    val kandidatnr: String?
)

@OpenApi(
    summary = "Oppslag for å sjekke om en ident har tilgang til kandidatdata for en spesifikk bruker",
    operationId = endepunkt,
    tags = [],
    requestBody = OpenApiRequestBody([OpenApiContent(BrukertilgangRequestDto::class)]),
    responses = [OpenApiResponse("200"), OpenApiResponse("400", description = "Bad Request")],
    path = endepunkt,
    methods = [HttpMethod.POST]
)
fun JavalinDefaultRoutingApi.handleBrukertilgang(openSearchClient: OpenSearchClient, modiaKlient: ModiaKlient) {
    post(endepunkt) { ctx ->
        val teamlog = TeamLogLogger(log)
        val authenticatedUser = ctx.authenticatedUser()
        val request = ctx.bodyAsClass<BrukertilgangRequestDto>()

        log.info("Oppslag for brukertilgang")
        teamlog.info("Brukertilgang-request: $request")
        val result = when {
            request.fodselsnummer != null -> openSearchClient.lookupBrukertilgang(
                "fodselsnummer",
                request.fodselsnummer
            )

            request.aktorid != null -> openSearchClient.lookupBrukertilgang("aktorId", request.aktorid)
            request.kandidatnr != null -> openSearchClient.lookupBrukertilgang("kandidatnr", request.kandidatnr)
            else -> {
                ctx.status(HttpStatus.BAD_REQUEST)
                    .result("Bad Request: minst en identifikator (fodselsnummer, aktorid, kandidatnr) must sendes med")
                return@post
            }
        }

        val kandidat = result.hits().hits().firstOrNull()?.source()
        val orgEnhet = kandidat?.get("orgenhet")?.asString()
        val veileder = kandidat?.get("veilederIdent")?.asString()

        authenticatedUser.verifiserTilgangTilBruker(orgEnhet, veileder, modiaKlient, {})
        ctx.json(result.toResponseJson())
    }
}

private fun OpenSearchClient.lookupBrukertilgang(field: String, value: String): SearchResponse<JsonNode> {
    return search<JsonNode> {
        index(DEFAULT_INDEX)
        query_ {
            term_ { field(field).value(value) }
        }
        source_ {
            includes(
                "veilederIdent",
                "orgenhet"
            )
        }
    }
}
