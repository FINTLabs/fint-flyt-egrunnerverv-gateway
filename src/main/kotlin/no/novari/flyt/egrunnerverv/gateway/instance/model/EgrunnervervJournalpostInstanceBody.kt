package no.novari.flyt.egrunnerverv.gateway.instance.model

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank

@Schema(description = "eGrunnerverv journalpost that is mapped to a Flyt instance.")
data class EgrunnervervJournalpostInstanceBody(
    @field:Schema(
        description = "ServiceNow sys_id of the document record. Used as source application instance id in Flyt.",
        example = "f0e1d2c3b4a5968778695a4b3c2d1e0f",
    )
    @field:JsonProperty("sys_id")
    val sysId: String,
    @field:Schema(
        description = "ServiceNow table the document record comes from.",
        example = "x_nvas_grunnerverv_dokumenter",
    )
    @field:NotBlank
    val table: String,
    @field:Schema(description = "Journalpost title.", example = "Kontrakt om grunnerverv")
    val tittel: String,
    @field:Schema(description = "Document name.", example = "Kontrakt")
    val dokumentNavn: String? = null,
    @field:Schema(description = "Document date.", example = "2024-01-01")
    val dokumentDato: String,
    @field:Schema(description = "Forsendelsesmåte.", example = "Digital")
    @field:JsonProperty("forsendelsesmaate")
    val forsendelsesMate: String,
    @field:Schema(description = "Municipality name.", example = "TRONDHEIM")
    val kommunenavn: String,
    @field:Schema(description = "Kommunenummer.", example = "5001")
    val knr: String,
    @field:Schema(description = "Gårdsnummer.", example = "2")
    val gnr: String,
    @field:Schema(description = "Bruksnummer.", example = "3")
    val bnr: String,
    @field:Schema(description = "Festenummer.", example = "4")
    val fnr: String,
    @field:Schema(description = "Seksjonsnummer.", example = "5")
    val snr: String,
    @field:Schema(description = "Ownership type.", example = "Privat")
    val eierforhold: String? = null,
    @field:Schema(description = "Record id in eGrunnerverv.")
    val id: String,
    @field:Schema(description = "Template title.", example = "Kontrakt")
    val maltittel: String,
    @field:Schema(description = "Project name.", example = "Fv. 715 Ny bru")
    val prosjektnavn: String,
    @field:Schema(
        description =
            "Email of the saksbehandler. Its domain must be the county's, and the county can require it to belong to " +
                "a user in the archive.",
        example = "ola.nordmann@trondelagfylke.no",
    )
    @field:JsonProperty("saksbehandler")
    val saksbehandlerEpost: String,
    @field:Schema(description = "Recipients.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    val mottakere: List<@Valid EgrunnervervJournalpostReceiver> = emptyList(),
    @field:Schema(
        description =
            "Documents. Exactly one must have `hoveddokument: true`. None or more than one is rejected with 422.",
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    val dokumenter: List<@Valid EgrunnervervJournalpostDocument> = emptyList(),
)
