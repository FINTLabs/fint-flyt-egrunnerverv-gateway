package no.novari.flyt.egrunnerverv.gateway.instance.model

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "Classification of the sak.")
data class EgrunnervervSakKlassering(
    @field:Schema(description = "Ordningsprinsipp.")
    val ordningsprinsipp: String,
    @field:Schema(description = "Ordningsverdi.")
    val ordningsverdi: String,
    @field:Schema(description = "Description.")
    val beskrivelse: String,
    @field:Schema(description = "Sort order.", example = "1")
    val sortering: String,
    @field:Schema(
        description = "Whether the classification is exempt from public access: `true` or `false`.",
        example = "false",
    )
    val untattOffentlighet: String,
)
