package no.novari.flyt.egrunnerverv.gateway.exception

import no.novari.flyt.gateway.instance.exception.AbstractInstanceRejectedException

/** The email has no domain to compare with the county's. */
class InvalidEmailException(
    field: String,
) : AbstractInstanceRejectedException("Invalid email address in '$field'")
