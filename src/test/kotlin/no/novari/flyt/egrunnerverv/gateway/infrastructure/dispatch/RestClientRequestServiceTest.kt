package no.novari.flyt.egrunnerverv.gateway.infrastructure.dispatch

import no.novari.flyt.egrunnerverv.gateway.infrastructure.dispatch.model.InstanceReceiptDispatchEntity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.HttpStatus
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import tools.jackson.module.kotlin.jsonMapper
import tools.jackson.module.kotlin.kotlinModule
import java.io.IOException

@ExtendWith(OutputCaptureExtension::class)
class RestClientRequestServiceTest {
    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `logs uri and case number on dispatch failure`(
        httpError: Boolean,
        output: CapturedOutput,
    ) {
        val objectMapper = jsonMapper { addModule(kotlinModule()) }
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        val service = RestClientRequestService(builder.build(), objectMapper)
        val receipt =
            InstanceReceiptDispatchEntity(
                sourceApplicationInstanceId = "id-1",
                uri = "http://servicenow.test/table/id-1",
                instanceReceipt = """{"arkivnummer":"202412345"}""",
            )
        val error = if (httpError) withStatus(HttpStatus.FORBIDDEN) else withException(IOException("Connection failed"))
        server.expect(requestTo(receipt.uri)).andRespond(error)

        assertThrows<RestClientException> { service.dispatchInstance(receipt) }

        val failure =
            output.out
                .lineSequence()
                .filter { it.startsWith("{") }
                .map { objectMapper.readTree(it) }
                .single { it.path("message").asString() == "Failed to dispatch instance receipt" }
        assertThat(failure.path("uri").asString()).isEqualTo(receipt.uri)
        assertThat(failure.path("saksnummer").asString()).isEqualTo("202412345")
        assertThat(failure.has("statusCode")).isEqualTo(httpError)
        server.verify()
    }
}
