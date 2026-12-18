package no.novari.flyt.egrunnerverv.gateway.api.instance

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.enums.ParameterIn
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import no.novari.flyt.egrunnerverv.gateway.OPEN_API_BEARER_AUTH_SCHEME
import no.novari.flyt.egrunnerverv.gateway.instance.model.EgrunnervervJournalpostInstance
import no.novari.flyt.egrunnerverv.gateway.instance.model.EgrunnervervJournalpostInstanceBody
import no.novari.flyt.egrunnerverv.gateway.instance.model.EgrunnervervSakInstance
import no.novari.flyt.gateway.instance.InstanceProcessor
import no.novari.flyt.security.UrlPaths.EXTERNAL_API
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Instances", description = "Receive eGrunnerverv saker and journalposter.")
@SecurityRequirement(name = OPEN_API_BEARER_AUTH_SCHEME)
@ApiResponse(responseCode = "202", description = "Instance accepted for processing.", content = [Content()])
@ApiResponse(
    responseCode = "400",
    description = "Invalid instance payload, such as a missing field or a document that is not Base64.",
    content = [Content()],
)
@ApiResponse(
    responseCode = "401",
    description = "Missing or invalid bearer token, or a token from another client.",
    content = [Content()],
)
@ApiResponse(responseCode = "413", description = "Request or document is too large.", content = [Content()])
@ApiResponse(
    responseCode = "422",
    description =
        "Instance was rejected: no active integration for it, or the email is invalid or does not match the " +
            "county or a user in the archive.",
    content = [Content()],
)
@ApiResponse(
    responseCode = "500",
    description = "System error in the gateway. Send the instance again later.",
    content = [Content()],
)
@ApiResponse(
    responseCode = "502",
    description = "Flyt could not store a document. Send the instance again later.",
    content = [Content()],
)
@RestController
@RequestMapping("$EXTERNAL_API/egrunnerverv/instances/{orgNr}")
class EgrunnervervInstanceController(
    private val sakInstanceProcessor: InstanceProcessor<EgrunnervervSakInstance>,
    private val journalpostInstanceProcessor: InstanceProcessor<EgrunnervervJournalpostInstance>,
) {
    @Operation(
        summary = "Submit sak",
        description =
            "Receives an eGrunnerverv sak and maps it to a Flyt instance. When the sak is archived, Flyt writes the " +
                "archive case id back to the record in ServiceNow.",
    )
    @Parameter(
        name = "orgNr",
        `in` = ParameterIn.PATH,
        description = "Organization number of the county the instance is for.",
        schema = Schema(type = "string", example = "998283914"),
    )
    @PostMapping("archive")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun postSakInstance(
        @Valid @RequestBody egrunnervervSakInstance: EgrunnervervSakInstance,
    ) {
        sakInstanceProcessor.processInstance(egrunnervervSakInstance)
    }

    @Operation(
        summary = "Submit journalpost",
        description =
            "Receives an eGrunnerverv journalpost for an archived sak and maps it to a Flyt instance. When the " +
                "journalpost is archived, Flyt writes the journalpost number back to the record in ServiceNow.",
    )
    @Parameter(
        name = "orgNr",
        `in` = ParameterIn.PATH,
        description = "Organization number of the county the instance is for.",
        schema = Schema(type = "string", example = "998283914"),
    )
    @ApiResponse(
        responseCode = "422",
        description =
            "Journalpost was rejected: not exactly one document has `hoveddokument: true`, a file name with an " +
                "unknown extension, a document Flyt cannot store, no active integration, or the email is invalid " +
                "or does not match the county or a user in the archive.",
        content = [Content()],
    )
    @PostMapping("document")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun postJournalpostInstance(
        @Valid @RequestBody body: EgrunnervervJournalpostInstanceBody,
        @Parameter(
            description = "Archive case id (saksnummer) of the sak the journalpost belongs to.",
            example = "2026/456",
        )
        @RequestParam("id") saksnummer: String,
    ) {
        journalpostInstanceProcessor.processInstance(
            EgrunnervervJournalpostInstance(
                egrunnervervJournalpostInstanceBody = body,
                saksnummer = saksnummer,
            ),
        )
    }
}
