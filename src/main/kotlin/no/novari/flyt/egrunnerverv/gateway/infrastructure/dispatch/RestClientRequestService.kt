package no.novari.flyt.egrunnerverv.gateway.infrastructure.dispatch

import io.github.oshai.kotlinlogging.KotlinLogging
import net.logstash.logback.argument.StructuredArguments.kv
import no.novari.flyt.egrunnerverv.gateway.infrastructure.dispatch.model.InstanceReceiptDispatchEntity
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import tools.jackson.databind.json.JsonMapper

@Service
class RestClientRequestService(
    private val restClient: RestClient,
    private val jsonMapper: JsonMapper,
) {
    fun dispatchInstance(instanceReceiptDispatchEntity: InstanceReceiptDispatchEntity) {
        val uri = instanceReceiptDispatchEntity.uri
        val payload = jsonMapper.readTree(instanceReceiptDispatchEntity.instanceReceipt)
        val saksnummer =
            payload.path("arkivnummer").stringValue(null)
                ?: payload.path("journalpostnr").stringValue(null)?.substringBeforeLast('-')

        log.atInfo {
            message = "Dispatching instance receipt"
            arguments = arrayOf(kv("uri", uri), kv("saksnummer", saksnummer))
        }

        try {
            val response =
                restClient
                    .patch()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity()

            log.atInfo {
                message = "Successfully dispatched instance receipt"
                arguments = arrayOf(kv("uri", uri), kv("saksnummer", saksnummer), kv("statusCode", response.statusCode))
            }
        } catch (exception: RestClientResponseException) {
            log.atError {
                cause = exception
                message = "Failed to dispatch instance receipt"
                arguments =
                    arrayOf(
                        kv("uri", uri),
                        kv("saksnummer", saksnummer),
                        kv("statusCode", exception.statusCode),
                    )
            }
            throw exception
        } catch (exception: Exception) {
            log.atError {
                cause = exception
                message = "Failed to dispatch instance receipt"
                arguments = arrayOf(kv("uri", uri), kv("saksnummer", saksnummer))
            }
            throw exception
        }
    }

    private companion object {
        private val log = KotlinLogging.logger {}
    }
}
