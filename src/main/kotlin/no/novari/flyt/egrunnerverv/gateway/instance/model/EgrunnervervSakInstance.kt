package no.novari.flyt.egrunnerverv.gateway.instance.model

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank

@Schema(description = "eGrunnerverv sak that is mapped to a Flyt instance.")
data class EgrunnervervSakInstance(
    @field:Schema(
        description = "ServiceNow sys_id of the sak. Used as source application instance id in Flyt.",
        example = "a1b2c3d4e5f60718293a4b5c6d7e8f90",
    )
    @field:NotBlank
    @field:JsonProperty("sys_id")
    val sysId: String,
    @field:Schema(description = "ServiceNow table the sak comes from.", example = "x_nvas_grunnerverv_grunnerverv")
    @field:NotBlank
    val table: String,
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
    @field:Schema(description = "Takstnummer.", example = "6")
    val takstnummer: String,
    @field:Schema(description = "Sak title.", example = "Grunnerverv Fv. 715")
    val tittel: String,
    @field:Schema(
        description =
            "Email of the saksansvarlig. Its domain must be the county's, and the county can require it to belong to " +
                "a user in the archive.",
        example = "ola.nordmann@trondelagfylke.no",
    )
    val saksansvarligEpost: String,
    @field:Schema(description = "Name of the ownership type.", example = "Privat")
    val eierforholdsnavn: String,
    @field:Schema(description = "Code of the ownership type.")
    val eierforholdskode: String,
    @field:Schema(description = "Project number.", example = "42")
    val prosjektnr: String,
    @field:Schema(description = "Project name.", example = "Fv. 715 Ny bru")
    val prosjektnavn: String,
    @field:Schema(description = "Municipality name.", example = "TRONDHEIM")
    val kommunenavn: String,
    @field:Schema(description = "Address of the property.", example = "Gate 1")
    val adresse: String,
    @field:Schema(description = "Parties to the sak.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    val saksparter: List<@Valid EgrunnervervSaksPart> = emptyList(),
    @field:Schema(description = "Classifications of the sak.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    val klasseringer: List<@Valid EgrunnervervSakKlassering> = emptyList(),
)
