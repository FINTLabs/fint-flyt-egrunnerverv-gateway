package no.novari.flyt.egrunnerverv.gateway.instance.mapping

import no.novari.flyt.gateway.instance.exception.AbstractInstanceRejectedException

/** A journalpost has no document, or more than one, with `hoveddokument: true`. */
class MainDocumentCountException :
    AbstractInstanceRejectedException("Exactly one document per journalpost must be flagged as hoveddokument")
