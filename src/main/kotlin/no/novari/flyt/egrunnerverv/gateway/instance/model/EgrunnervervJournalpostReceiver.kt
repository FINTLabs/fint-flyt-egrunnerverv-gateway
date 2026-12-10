package no.novari.flyt.egrunnerverv.gateway.instance.model

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "Recipient of the journalpost.")
data class EgrunnervervJournalpostReceiver(
    @field:Schema(description = "Name.", example = "Kari Nordmann")
    val navn: String,
    @field:Schema(description = "Organization number.", example = "999999999")
    val organisasjonsnummer: String,
    @field:Schema(description = "Email address.", example = "kari.nordmann@example.com")
    val epost: String,
    @field:Schema(description = "Phone number.", example = "99887766")
    val telefon: String,
    @field:Schema(description = "Postal address.", example = "Gate 1")
    val postadresse: String,
    @field:Schema(description = "Postal code.", example = "7010")
    val postnummer: String,
    @field:Schema(description = "Postal town.", example = "Trondheim")
    val poststed: String,
)
