package no.novari.flyt.egrunnerverv.gateway

import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.sun.net.httpserver.HttpServer
import no.novari.flyt.egrunnerverv.gateway.instance.mapping.MultipleMainDocumentsException
import no.novari.flyt.gateway.instance.FileClient
import no.novari.flyt.gateway.instance.kafka.InstanceErrorEventProducerService
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.InetSocketAddress
import java.time.Instant

/** Signed tokens through the app's real `JwtDecoder` and the filter chains of flyt-security-starter. */
@SpringBootTest(
    properties = [
        "fint.org-id=fintlabs.no",
        "novari.kafka.topic.org-id=fintlabs-no",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false",
        "fint.flyt.egrunnerverv.sso.client-id=egrunnerverv-client",
        "fint.flyt.authorization.sso.client-id=internal-client",
        "fint.flyt.authorization.sso.client-secret=test",
        "fint.sso.client-id=file-client",
        "fint.sso.client-secret=test",
        "novari.flyt.egrunnerverv.dispatch.client-id=service-now-client",
        "novari.flyt.egrunnerverv.dispatch.client-secret=test",
        "slack.webhook.url=",
        "novari.flyt.gateway-starter.check-integration-exists=false",
        "novari.flyt.egrunnerverv.checkSaksbehandler=false",
        "novari.flyt.egrunnerverv.checkEmailDomain=false",
        "novari.flyt.egrunnerverv.org-nr=$ORG_NR",
    ],
)
@AutoConfigureMockMvc
@Testcontainers
class EgrunnervervJournalpostHttpTest {
    @Autowired
    private lateinit var mvc: MockMvc

    @MockitoBean
    private lateinit var fileClient: FileClient

    @MockitoBean
    private lateinit var instanceErrorEvents: InstanceErrorEventProducerService

    @ParameterizedTest
    @ValueSource(ints = [2, 3])
    fun `multiple hoveddokument are rejected with 422`(mainDocumentCount: Int) {
        val document = """{"tittel":"Kontrakt","hoveddokument":true,"filnavn":"kontrakt.pdf","dokumentBase64":"AAAA"}"""
        val documents = List(mainDocumentCount) { document }.joinToString(",")
        val payload = """{
          "sys_id":"SYS123","table":"table","tittel":"Kontrakt","dokumentDato":"2026-12-17",
          "forsendelsesmaate":"Digital","kommunenavn":"OSLO","knr":"1","gnr":"2","bnr":"3","fnr":"4","snr":"5",
          "id":"id-1","maltittel":"Mal","prosjektnavn":"Prosjekt","saksbehandler":"test@fintlabs.no",
          "dokumenter":[$documents]
        }"""

        mvc
            .perform(
                post("$API_BASE/document")
                    .param("id", "2026/123")
                    .header("Authorization", "Bearer ${token("egrunnerverv-client")}")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload),
            ).andExpect(status().isUnprocessableContent)

        verify(instanceErrorEvents).publishInstanceRejectedErrorEvent(
            any(),
            any<MultipleMainDocumentsException>(),
        )
        verifyNoInteractions(fileClient)
    }

    companion object {
        private const val ISSUER = "https://idp.test/nam"
        private val key = RSAKeyGenerator(2048).keyID("egrunnerverv-test").generate()
        private val encoder = NimbusJwtEncoder(ImmutableJWKSet(JWKSet(key)))
        private val jwks =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/jwks") { exchange ->
                    val body = JWKSet(key.toPublicJWK()).toString().toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                start()
            }

        @Container
        @JvmStatic
        val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:16-alpine")

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { ISSUER }
            registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri") {
                "http://127.0.0.1:${jwks.address.port}/jwks"
            }
            registry.add("fint.database.url", postgres::getJdbcUrl)
            registry.add("fint.database.username", postgres::getUsername)
            registry.add("fint.database.password", postgres::getPassword)
            registry.add("spring.datasource.hikari.schema") { "public" }
            registry.add("spring.flyway.schemas") { "public" }
            registry.add("spring.flyway.default-schema") { "public" }
            registry.add("spring.flyway.placeholders.fint.database.username") { postgres.username }
        }

        private fun token(
            clientId: String,
            signer: NimbusJwtEncoder = encoder,
        ): String {
            val now = Instant.now()
            val claims =
                JwtClaimsSet
                    .builder()
                    .issuer(ISSUER)
                    .subject(clientId)
                    .audience(listOf(clientId))
                    .issuedAt(now)
                    .expiresAt(now.plusSeconds(300))
                    .claim("scope", "end-user-profile fint-api")
                    .build()
            val header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.keyID).build()
            return signer.encode(JwtEncoderParameters.from(header, claims)).tokenValue
        }
    }
}

private const val ORG_NR = "999"
private const val API_BASE = "/api/egrunnerverv/instances/$ORG_NR"
