package no.nav.toi.lookupperson

import io.javalin.http.Context
import io.javalin.http.bodyAsClass
import io.javalin.openapi.*
import io.javalin.router.JavalinDefaultRoutingApi
import no.nav.toi.*
import no.nav.toi.logging.noClassLogger
import org.opensearch.client.opensearch.OpenSearchClient
import org.opensearch.client.opensearch.core.SearchResponse
import tools.jackson.databind.JsonNode

private val log = noClassLogger()

private const val endepunkt = "/api/lookup-person"

fun JavalinDefaultRoutingApi.handleLookupPerson(openSearchClient: OpenSearchClient) {
    post(endepunkt, handleLookupPersonFraOpensearch(openSearchClient))
}

@OpenApi(
    summary = "Oppslag av persondata fra opensearch basert på kandidatnummer",
    operationId = endepunkt,
    tags = [],
    requestBody = OpenApiRequestBody([OpenApiContent(KandidatnrRequestDto::class)]),
    responses = [OpenApiResponse("200", [OpenApiContent(PersonInfoDto::class)])],
    path = endepunkt,
    methods = [HttpMethod.POST]
)
fun handleLookupPersonFraOpensearch(openSearchClient: OpenSearchClient): (Context) -> Unit = { ctx ->
    log.info("Mottatt request for oppslag av persondata fra opensearch")
    val authenticatedUser = ctx.authenticatedUser()
    authenticatedUser.verifiserAutorisasjon(
        Rolle.ARBEIDSGIVER_RETTET,
        Rolle.UTVIKLER,
        Rolle.JOBBSØKER_RETTET
    )

    val kandidatnr = ctx.bodyAsClass<KandidatnrRequestDto>().kandidatnr
    val result = openSearchClient.lookupPersonInfo(kandidatnr)
    val kandidat = result.hits().hits().firstOrNull()?.source()

    if (kandidat == null) {
        log.info("Personen finnes ikke i opensearch")
        ctx.status(404).result("Fant ikke personen i opensearch")
    } else {
        val fornavn = kandidat.get("fornavn").asString()
        val etternavn = kandidat.get("etternavn").asString()
        val aktorId = kandidat.get("aktorId").asString()
        val fodselsdato = kandidat.get("fodselsdato").asString()

        val personInfo = PersonInfoDto(
            fornavn = fornavn,
            etternavn = etternavn,
            aktorId = aktorId,
            fodselsdato = fodselsdato
        )
        ctx.status(200)
        ctx.json(personInfo)
    }
}

private fun OpenSearchClient.lookupPersonInfo(kandidatnr: String): SearchResponse<JsonNode> =
    search<JsonNode> {
        index(DEFAULT_INDEX)
        query_ {
            term_ {
                field("kandidatnr").value(kandidatnr)
            }
        }
        source_ {
            includes(
                "fornavn",
                "etternavn",
                "aktorId",
                "fodselsdato"
            )
        }
    }

