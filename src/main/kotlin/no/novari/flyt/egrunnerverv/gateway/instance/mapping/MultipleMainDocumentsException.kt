package no.novari.flyt.egrunnerverv.gateway.instance.mapping

import no.novari.flyt.gateway.instance.exception.AbstractInstanceRejectedException

class MultipleMainDocumentsException(
    message: String,
) : AbstractInstanceRejectedException(message)
