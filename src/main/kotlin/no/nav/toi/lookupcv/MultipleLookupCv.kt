package no.nav.toi.lookupcv

import io.javalin.http.bodyAsClass
import io.javalin.openapi.*
import io.javalin.router.JavalinDefaultRoutingApi
import no.nav.toi.*
import no.nav.toi.kandidatsøk.ModiaKlient
import no.nav.toi.logging.log
import org.opensearch.client.opensearch.OpenSearchClient
import org.opensearch.client.opensearch.core.SearchResponse
import tools.jackson.databind.JsonNode
import java.time.LocalDateTime

private const val endepunkt = "/api/multiple-lookup-cv"

private data class MultipleLookupCvRequestDto(
    val kandidatnr: List<String>,
)

@OpenApi(
    summary = "Oppslag av hele CVene til personer basert på kandidatnummer",
    operationId = endepunkt,
    tags = [],
    requestBody = OpenApiRequestBody([OpenApiContent(MultipleLookupCvRequestDto::class)]),
    responses = [OpenApiResponse("200", [OpenApiContent(OpensearchResponse::class)])],
    path = endepunkt,
    methods = [HttpMethod.POST]
)
fun JavalinDefaultRoutingApi.handleMultipleLookupCv(openSearchClient: OpenSearchClient, modiaKlient: ModiaKlient) {
    post(endepunkt) { ctx ->
        val startTime = LocalDateTime.now()
        val authenticatedUser = ctx.authenticatedUser()
        authenticatedUser.verifiserAutorisasjon(Rolle.JOBBSØKER_RETTET, Rolle.ARBEIDSGIVER_RETTET, Rolle.UTVIKLER)

        if (authenticatedUser.erEnAvRollene(Rolle.UTVIKLER)) {
            log.info("Tid brukt på multipleLookupCv 1: ${java.time.Duration.between(startTime, LocalDateTime.now())}")
        }
        val result = openSearchClient.multipleLookupCv(ctx.bodyAsClass<MultipleLookupCvRequestDto>())

        if (authenticatedUser.erEnAvRollene(Rolle.UTVIKLER)) {
            log.info("Tid brukt på multipleLookupCv 2: ${java.time.Duration.between(startTime, LocalDateTime.now())}")
        }
        val filtrerteKandidater = result.hits().hits().filter { kandidat ->
            val orgEnhet = kandidat?.source()?.get("orgenhet")?.asString()
            val veileder = kandidat?.source()?.get("veilederIdent")?.asString()
            authenticatedUser.harTilgangTilBruker(orgEnhet, veileder, modiaKlient)
        }

        if (authenticatedUser.erEnAvRollene(Rolle.UTVIKLER)) {
            log.info("Tid brukt på multipleLookupCv 3: ${java.time.Duration.between(startTime, LocalDateTime.now())}")
        }

        val filtrertSearchResponse = SearchResponse.Builder<JsonNode>()
            .took(result.took())
            .timedOut(result.timedOut())
            .shards(result.shards())
            .hits { it.hits(filtrerteKandidater) }
            .aggregations(result.aggregations())
            .build()

        if (authenticatedUser.erEnAvRollene(Rolle.UTVIKLER)) {
            log.info("Tid brukt på multipleLookupCv 4: ${java.time.Duration.between(startTime, LocalDateTime.now())}")
        }

        ctx.json(filtrertSearchResponse.toResponseJson())
        if (authenticatedUser.erEnAvRollene(Rolle.UTVIKLER)) {
            log.info("Tid brukt på multipleLookupCv 5: ${java.time.Duration.between(startTime, LocalDateTime.now())}")
        }
    }
}


private fun OpenSearchClient.multipleLookupCv(params: MultipleLookupCvRequestDto): SearchResponse<JsonNode> =
    search<JsonNode> {
        index(DEFAULT_INDEX)
        query_ {
            terms_("kandidatnr" to params.kandidatnr)
        }
        size(params.kandidatnr.size)
    }



