package no.novari.flyt.egrunnerverv.gateway.instance.model

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotEmpty
import no.novari.flyt.gateway.instance.validation.constraints.ValidBase64

@Schema(description = "Document with Base64 content.")
data class EgrunnervervJournalpostDocument(
    @field:Schema(description = "Document title.", example = "Kontrakt")
    val tittel: String,
    @field:Schema(
        description =
            "Whether this is the main document. Mark exactly one. Journalposts with none or more than one " +
                "main document are rejected with 422.",
        example = "true",
    )
    val hoveddokument: Boolean,
    @field:Schema(description = "File name.", example = "kontrakt.pdf")
    val filnavn: String,
    @field:Schema(description = "File content, Base64-encoded.", example = "JVBERi0xLjQK")
    @field:NotEmpty
    @field:ValidBase64
    val dokumentBase64: String,
)
