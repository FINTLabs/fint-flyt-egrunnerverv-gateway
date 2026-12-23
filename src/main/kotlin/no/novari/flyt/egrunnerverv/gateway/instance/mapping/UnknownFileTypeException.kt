package no.novari.flyt.egrunnerverv.gateway.instance.mapping

import no.novari.flyt.gateway.instance.exception.AbstractInstanceRejectedException

/** The media type is taken from the file name, and its extension is unknown. */
class UnknownFileTypeException(
    filnavn: String,
) : AbstractInstanceRejectedException("Unknown file type for filnavn='$filnavn'")
