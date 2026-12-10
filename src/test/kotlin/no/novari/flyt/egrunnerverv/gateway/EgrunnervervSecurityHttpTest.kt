package no.novari.flyt.egrunnerverv.gateway

import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.sun.net.httpserver.HttpServer
import no.novari.flyt.egrunnerverv.gateway.instance.model.EgrunnervervJournalpostInstance
import no.novari.flyt.egrunnerverv.gateway.instance.model.EgrunnervervSakInstance
import no.novari.flyt.gateway.instance.InstanceProcessor
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.kafka.config.KafkaListenerEndpointRegistry
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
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
        "novari.flyt.egrunnerverv.org-nr=$ORG_NR",
    ],
)
@AutoConfigureMockMvc
@Testcontainers
class EgrunnervervSecurityHttpTest {
    @Autowired
    private lateinit var mvc: MockMvc

    @Autowired
    private lateinit var listeners: KafkaListenerEndpointRegistry

    @MockitoBean(name = "sakInstanceProcessor")
    private lateinit var sakInstanceProcessor: InstanceProcessor<EgrunnervervSakInstance>

    @MockitoBean(name = "journalpostInstanceProcessor")
    private lateinit var journalpostInstanceProcessor: InstanceProcessor<EgrunnervervJournalpostInstance>

    @Test
    fun `egrunnerverv client submits a sak instance`() {
        submit(token("egrunnerverv-client"), 202)
        verify(sakInstanceProcessor).processInstance(any<EgrunnervervSakInstance>())
    }

    @Test
    fun `internal client and another client cannot submit instances`() {
        submit(token("internal-client"), 401)
        submit(token("another-client"), 401)
        verifyNoInteractions(sakInstanceProcessor, journalpostInstanceProcessor)
    }

    @Test
    fun `invalid signature cannot submit instances`() {
        val otherKey = RSAKeyGenerator(2048).keyID(key.keyID).generate()
        submit(token("egrunnerverv-client", NimbusJwtEncoder(ImmutableJWKSet(JWKSet(otherKey)))), 401)
        verifyNoInteractions(sakInstanceProcessor)
    }

    @Test
    fun `listeners keep their topic names and the application group id`() {
        val containers = listeners.listenerContainers
        assertThat(containers.map { it.groupId }).containsOnly("fint-flyt-egrunnerverv-gateway")
        assertThat(containers.flatMap { it.containerProperties.topics!!.toList() }).containsExactlyInAnyOrder(
            "fintlabs-no.flyt.entity.arkiv-noark-administrativenhet",
            "fintlabs-no.flyt.entity.arkiv-noark-arkivressurs",
            "fintlabs-no.flyt.entity.arkiv-kodeverk-tilgangsrestriksjon",
            "fintlabs-no.flyt.entity.arkiv-kodeverk-skjermingshjemmel",
            "fintlabs-no.flyt.entity.arkiv-kodeverk-journalstatus",
            "fintlabs-no.flyt.entity.arkiv-kodeverk-journalposttype",
            "fintlabs-no.flyt.entity.administrasjon-personal-personalressurs",
            "fintlabs-no.flyt.entity.administrasjon-personal-person",
            "fintlabs-no.flyt.event.instance-dispatched",
        )
    }

    /**
     * Loads Swagger UI as a browser does, without a token. It lies under the ingress path for the county's orgnr, where
     * flyt-security-starter only allows exact public paths, so this fails when a springdoc upgrade makes the UI load a
     * file that is not listed in `novari.flyt.security.public-paths`.
     */
    @Test
    fun `docs openapi json matches the generated OpenAPI document`() {
        assertOpenApiFileIsUpToDate(getWithoutToken("$API_BASE/v3/api-docs").contentAsString)
    }

    @Test
    fun `Swagger UI and everything it loads are public`() {
        val redirect = getWithoutToken("$API_BASE/swagger-ui")
        assertThat(redirect.status).isEqualTo(302)
        assertThat(redirect.redirectedUrl).endsWith("$API_BASE/swagger-ui/index.html")

        val index = getWithoutToken("$API_BASE/swagger-ui/index.html")
        assertThat(index.status).isEqualTo(200)
        val files =
            Regex("""(?:src|href)="(?:\./)?([^"/:]+)"""")
                .findAll(index.contentAsString)
                .map { it.groupValues[1] }
                .toList()
        assertThat(files).contains("swagger-ui-bundle.js", "swagger-initializer.js")
        files.forEach { file ->
            assertThat(getWithoutToken("$API_BASE/swagger-ui/$file").status).`as`(file).isEqualTo(200)
        }

        assertThat(getWithoutToken("$API_BASE/swagger-ui/swagger-initializer.js").contentAsString)
            .contains("$API_BASE/v3/api-docs/swagger-config")
        assertThat(getWithoutToken("$API_BASE/v3/api-docs/swagger-config").status).isEqualTo(200)
        assertThat(getWithoutToken("$API_BASE/v3/api-docs").status).isEqualTo(200)
        assertThat(getWithoutToken("$API_BASE/v3/api-docs.yaml").status).isEqualTo(200)
        assertThat(getWithoutToken("$API_BASE/swagger-ui/other.js").status).isEqualTo(401)
    }

    private fun getWithoutToken(path: String): MockHttpServletResponse = mvc.perform(get(path)).andReturn().response

    private fun submit(
        token: String,
        expectedStatus: Int,
    ) {
        mvc
            .perform(
                post("$API_BASE/archive")
                    .header("Authorization", "Bearer $token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(SAK_INSTANCE),
            ).andExpect(status().`is`(expectedStatus))
    }

    companion object {
        private const val ISSUER = "https://idp.test/nam"
        private const val SAK_INSTANCE = """{"sys_id":"sys1","table":"table","knr":"1","gnr":"2","bnr":"3","fnr":"4",
            "snr":"5","takstnummer":"6","tittel":"Tittel","saksansvarligEpost":"test@novari.no",
            "eierforholdsnavn":"Eiernavn","eierforholdskode":"KODE","prosjektnr":"42","prosjektnavn":"Prosjekt",
            "kommunenavn":"OSLO","adresse":"Gate 1"}"""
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
