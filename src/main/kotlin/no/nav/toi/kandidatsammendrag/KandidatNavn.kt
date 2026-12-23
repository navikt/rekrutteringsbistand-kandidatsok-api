package no.nav.toi.kandidatsammendrag

import io.javalin.http.bodyAsClass
import io.javalin.openapi.*
import io.javalin.router.JavalinDefaultRoutingApi
import no.nav.toi.*
import no.nav.toi.logging.AuditLogg
import no.nav.toi.logging.log
import org.opensearch.client.opensearch.OpenSearchClient
import org.opensearch.client.opensearch.core.SearchResponse
import tools.jackson.databind.JsonNode

private const val endepunkt = "/api/navn"

private data class KandidatNavnRequestDto(
    val fodselsnummer: String,
)

private enum class Kilde { REKRUTTERINGSBISTAND, PDL }

private data class KandidatNavnResponsDto(
    val fornavn: String,
    val etternavn: String,
    val kilde: Kilde
)

@OpenApi(
    summary = "Oppslag av navn for en enkelt person basert på fødselsnummer.",
    operationId = endepunkt,
    tags = [],
    requestBody = OpenApiRequestBody([OpenApiContent(KandidatNavnRequestDto::class)]),
    responses = [
        OpenApiResponse("200", [OpenApiContent(KandidatNavnResponsDto::class)]),
        OpenApiResponse(status = "403", description = "Personen har adressebeskyttelse"),
        OpenApiResponse(status = "404", description = "Fant ikke personen")
    ],
    path = endepunkt,
    methods = [HttpMethod.POST]
)
fun JavalinDefaultRoutingApi.handleKandidatNavn(
    livshendelseKlient: LivshendelseKlient,
    openSearchClient: OpenSearchClient,
    pdlKlient: PdlKlient
) {
    post(endepunkt) { ctx ->
        ctx.authenticatedUser().verifiserAutorisasjon(Rolle.UTVIKLER, Rolle.ARBEIDSGIVER_RETTET, Rolle.JOBBSØKER_RETTET)

        val request = ctx.bodyAsClass<KandidatNavnRequestDto>()
        AuditLogg.loggOppslagNavn(request.fodselsnummer, ctx.authenticatedUser().navIdent)
        if (livshendelseKlient.harAdressebeskyttelse(request.fodselsnummer, ctx.authenticatedUser().jwt)) {
            log.info("403 fordi personen har adressebeskyttelse")
            ctx.status(403)
            return@post
        }
        val result = openSearchClient.lookupKandidatNavn(request.fodselsnummer)
        result.hits().hits().firstOrNull()?.source()?.let {
            ctx.json(
                KandidatNavnResponsDto(
                    it["fornavn"]!!.asString(),
                    it["etternavn"]!!.asString(),
                    Kilde.REKRUTTERINGSBISTAND
                )
            )
        } ?: pdlKlient.hentFornavnOgEtternavn(request.fodselsnummer, ctx.authenticatedUser().jwt)
            ?.let { [fornavn, etternavn] ->
                ctx.json(KandidatNavnResponsDto(fornavn, etternavn, Kilde.PDL))
            } ?: ctx.status(404)
    }
}

private fun OpenSearchClient.lookupKandidatNavn(fodselsnummer: String): SearchResponse<JsonNode> {
    return search<JsonNode> {
        index(DEFAULT_INDEX)
        query_ {
            term_ { field("fodselsnummer").value(fodselsnummer) }
        }
        source_ {
            includes("fornavn", "etternavn")
        }
    }
}
