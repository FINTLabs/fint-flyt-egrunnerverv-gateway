# FINT Flyt egrunnerverv gateway

Kotlin-basert Spring Boot-tjeneste for mottak av eGrunnerverv-instanser i Flyt. Tjenesten eksponerer et eksternt HTTP-API, mapper innkommende payloads til Flyt sine instance-objekter, laster opp dokumenter til fil-tjenesten og håndterer dispatch av kvitteringer tilbake til kildesystemet når instanser er ferdig behandlet.

## Høydepunkter

- Spring Boot 4.2
- Spring MVC (`spring-boot-starter-webmvc`)
- Kotlin 2.4.21
- Java 25
- `flyt-gateway-starter` for mottak og videreformidling av instanser
- `flyt-security-starter` (via `flyt-gateway-starter`) for sikring av eksterne API-er
- `fint-kafka-starter` (via `flyt-kafka`) og standard `@KafkaListener` for Kafka
- Global feilbehandling med `ProblemDetail`
- Kafka-basert dispatchflyt for kvitteringer
- Postgres + Flyway for persistens av dispatch-kø
- `ktlint` og `.editorconfig`

## Hva tjenesten gjør

- Mottar `sak`- og `journalpost`-payloads over HTTP.
- Validerer payloads og mapper dem til Flyt sine `InstanceObject`-strukturer.
- Slår opp arkivressurser for saksansvarlig og saksbehandler når disse kontrollene er aktivert.
- Laster opp hoveddokument og vedlegg til fil-tjenesten.
- Publiserer instanser videre i Flyt-økosystemet via `flyt-gateway-starter`.
- Lytter på `instance-dispatched`-events og bygger kvitteringspayloads tilbake til ServiceNow.

## Arkitektur

| Komponent                                       | Ansvar                                                             |
| ----------------------------------------------- | ------------------------------------------------------------------ |
| `EgrunnervervInstanceController`                | Eksterne endepunkter for mottak av `sak` og `journalpost`.         |
| `EgrunnervervSakInstanceMappingService`         | Mapper `sak` til Flyt `InstanceObject`.                            |
| `EgrunnervervJournalpostInstanceMappingService` | Mapper `journalpost`, inkludert filopplasting.                     |
| `ResourceRepository`                            | Oppslag direkte i Kafka-synkede `FintCache`-ressurser.             |
| `DispatchService`                               | Håndterer lagring, konvertering og retry av dispatch-kvitteringer. |
| `ArchiveGatewayClient`                          | Henter `SakResource` fra archive-gateway over HTTP.                |
| `RestClientRequestService`                      | Sender kvitteringer til ServiceNow.                                |
| `GlobalExceptionHandler`                        | Standardiserer feilresponser med `ProblemDetail`.                  |

## Flyt

### Mottak og videre behandling

```mermaid
flowchart TD
    A["Kildesystem"] --> B1["POST /api/egrunnerverv/instances/{orgNr}/archive"]
    A["Kildesystem"] --> B2["POST /api/egrunnerverv/instances/{orgNr}/document"]
    B1 --> C["Controller"]
    B2 --> C["Controller"]
    C --> D["InstanceProcessor"]
    D --> E["MappingService"]
    E --> F["ResourceRepository oppslag"]
    E --> G["Filopplasting til file-service"]
    D --> H["Publiser instance i Flyt"]
    H --> I["instance-dispatched event"]
```

### Dispatch av kvittering

```mermaid
sequenceDiagram
    participant Source as Kildesystem
    participant Gateway as egrunnerverv-gateway
    participant Kafka as Kafka
    participant Archive as Arkiv/Flyt
    participant SN as ServiceNow

    Source->>Gateway: POST sak eller journalpost
    Gateway->>Kafka: Publiser instance
    Archive-->>Kafka: instance-dispatched
    Kafka->>Gateway: Konsumer event
    Gateway->>Gateway: Lagre headers / bygg receipt
    Gateway->>Archive: GET /api/intern-klient/arkiv/saker ved behov
    Archive-->>Gateway: SakResource
    Gateway->>SN: PATCH kvittering
    alt Vellykket
        Gateway->>Gateway: Slett receipt fra Postgres
    else Midlertidig feil
        Gateway->>Gateway: Behold receipt for retry
    else Permanent 4xx-feil
        Gateway->>Gateway: Slett receipt
    end
```

## HTTP API

Base path:

```text
/api/egrunnerverv/instances/{orgNr}
```

API-et er beskyttet av `flyt-security-starter`. Bare tokens fra eGrunnerverv sin NAM-klient slipper til (`sub` lik `fint.flyt.egrunnerverv.sso.client-id`, fra secreten `fint-flyt-egrunnerverv-oauth2-client` som authorization-service eier). Kildeapplikasjonen (`EGRUNNERVERV`) og rutene (`/api/egrunnerverv/**`) er satt i [`src/main/resources/application-flyt-security.yaml`](src/main/resources/application-flyt-security.yaml).

### POST `/archive`

Oppretter en `sak`-instans.

Eksempel:

```json
{
  "sys_id": "abc123",
  "table": "x_nvas_grunnerverv_grunnerverv",
  "knr": "0301",
  "gnr": "1",
  "bnr": "2",
  "fnr": "0",
  "snr": "0",
  "takstnummer": "100",
  "tittel": "Erverv av grunn",
  "saksansvarligEpost": "saksansvarlig@vlfk.no",
  "eierforholdsnavn": "Privat",
  "eierforholdskode": "P",
  "prosjektnr": "12345",
  "prosjektnavn": "Nytt prosjekt",
  "kommunenavn": "BERGEN",
  "adresse": "Eksempelveien 1",
  "saksparter": [
    {
      "navn": "Ola Nordmann",
      "organisasjonsnummer": "999999999",
      "epost": "ola@example.no",
      "telefon": "12345678",
      "postadresse": "Eksempelveien 2",
      "postnummer": "5000",
      "poststed": "Bergen"
    }
  ],
  "klasseringer": [
    {
      "ordningsprinsipp": "GNR",
      "ordningsverdi": "1/2",
      "beskrivelse": "Eiendom",
      "sortering": "1",
      "untattOffentlighet": "false"
    }
  ]
}
```

Respons:

- `202 Accepted` ved vellykket mottak
- `400 Bad Request` ved ugyldig request
- `422 Unprocessable Entity` ved domenefeil fra instance-prosessering

### POST `/document?id={saksnummer}`

Oppretter en `journalpost`-instans. Requesten må inneholde ett hoveddokument (`hoveddokument=true`).

Eksempel:

```json
{
  "sys_id": "abc123",
  "table": "x_nvas_grunnerverv_dokumenter",
  "tittel": "Tilbudsbrev",
  "dokumentNavn": "Tilbudsbrev.pdf",
  "dokumentDato": "2026-04-08",
  "forsendelsesmaate": "Digital",
  "kommunenavn": "BERGEN",
  "knr": "0301",
  "gnr": "1",
  "bnr": "2",
  "fnr": "0",
  "snr": "0",
  "eierforhold": "Privat",
  "id": "journalpost-1",
  "maltittel": "Standardmal",
  "prosjektnavn": "Nytt prosjekt",
  "saksbehandler": "saksbehandler@vlfk.no",
  "mottakere": [
    {
      "navn": "Ola Nordmann",
      "organisasjonsnummer": "999999999",
      "epost": "ola@example.no",
      "telefon": "12345678",
      "postadresse": "Eksempelveien 2",
      "postnummer": "5000",
      "poststed": "Bergen"
    }
  ],
  "dokumenter": [
    {
      "tittel": "Tilbudsbrev",
      "hoveddokument": true,
      "filnavn": "tilbudsbrev.pdf",
      "dokumentBase64": "JVBERi0xLjcKJYGBgY..."
    },
    {
      "tittel": "Vedlegg",
      "hoveddokument": false,
      "filnavn": "vedlegg.pdf",
      "dokumentBase64": "JVBERi0xLjcKJYGBgY..."
    }
  ]
}
```

Respons:

- `202 Accepted` ved vellykket mottak
- `400 Bad Request` ved ugyldig request
- `422 Unprocessable Entity` ved domenefeil fra instance-prosessering

Swagger UI ligger på `/api/egrunnerverv/instances/<orgnr>/swagger-ui`, og OpenAPI-dokumentet på
`/api/egrunnerverv/instances/<orgnr>/v3/api-docs` (`.yaml` for YAML). De ligger under orgnr-stien fordi ingressen bare
ruter den, så hvert overlay setter `novari.flyt.egrunnerverv.org-nr`. Under `/api` slipper flyt-security-starter bare
gjennom eksakte offentlige stier, så hver fil UI-et laster står i `novari.flyt.security.public-paths`.
`EgrunnervervSecurityHttpTest` feiler hvis en springdoc-oppgradering trenger flere.

`docs/openapi.json` genereres av `EgrunnervervSecurityHttpTest` fra OpenAPI-dokumentet appen serverer, og
fint-flyt-architecture lager API-dokumentasjonen fra den. Etter en API-endring kjører du `gradle check` og committer den
oppdaterte filen.

## Feilhåndtering

Tjenesten returnerer `ProblemDetail` (`application/problem+json`) fra `GlobalExceptionHandler`.

Typiske statuser:

- `400 Bad Request`: valideringsfeil, ugyldig JSON eller manglende query-parametre
- `405 Method Not Allowed`: ikke støttet HTTP-metode
- `422 Unprocessable Entity`: domenefeil fra instance-gateway, for eksempel manglende integrasjon eller avvist instance
- `500 Internal Server Error`: uventede serverfeil

Interne detaljer eksponeres ikke i generiske `500`-responser, men alle feil logges.

## Persistens

Flyway-migrasjoner ligger i [`src/main/resources/db/migration`](src/main/resources/db/migration).

Opprettede tabeller:

- `instance_headers_entity`: midlertidig lagring av dispatch-headere
- `instance_receipt_dispatch_entity`: retry-kø for kvitteringer som ikke er dispatch-et ennå

## Konfigurasjon

Viktige konfigurasjonsfiler:

- [`src/main/resources/application.yaml`](src/main/resources/application.yaml)
- [`src/main/resources/application-flyt-security.yaml`](src/main/resources/application-flyt-security.yaml)
- [`src/main/resources/application-flyt-file-web-client.yaml`](src/main/resources/application-flyt-file-web-client.yaml)
- [`src/main/resources/application-flyt-service-now-web-client.yaml`](src/main/resources/application-flyt-service-now-web-client.yaml)
- [`src/main/resources/application-flyt-postgres.yaml`](src/main/resources/application-flyt-postgres.yaml)
- [`src/main/resources/application-local-staging.yaml`](src/main/resources/application-local-staging.yaml)

Vanlige properties og secrets:

| Property                                          | Beskrivelse                                                                                           |
| ------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| `fint.application-id`                             | App-id for tjenesten.                                                                                 |
| `fint.org-id`                                     | Org-id brukt blant annet i Slack-meldinger og lokal profil.                                           |
| `fint.database.url`                               | JDBC URL til Postgres.                                                                                |
| `fint.database.username`                          | DB-bruker.                                                                                            |
| `fint.database.password`                          | DB-passord.                                                                                           |
| `fint.sso.client-id`                              | OAuth2 client id for fil-tjenesten.                                                                   |
| `fint.sso.client-secret`                          | OAuth2 client secret for fil-tjenesten.                                                               |
| `fint.flyt.authorization.sso.client-id`           | OAuth2 client id for interne FLYT-kall.                                                               |
| `fint.flyt.authorization.sso.client-secret`       | OAuth2 client secret for interne FLYT-kall.                                                           |
| `novari.flyt.egrunnerverv.service-context-path`   | Kontekststi til de andre FLYT-tjenestene: `/<org>` i api og `/beta/<org>` i beta. Settes per overlay. |
| `novari.flyt.egrunnerverv.org-nr`                 | Orgnr i ingress-stien, der Swagger UI ligger. Settes per overlay.                                     |
| `novari.flyt.archive-gateway-url`                 | Base URL til archive-gateway. Standard bygger på `service-context-path`.                              |
| `novari.flyt.file-service-url`                    | Base URL til fil-tjenesten.                                                                           |
| `novari.flyt.egrunnerverv.dispatch.base-url`      | Base URL til ServiceNow-tabell-API.                                                                   |
| `novari.flyt.egrunnerverv.dispatch.token-uri`     | Token endpoint for ServiceNow OAuth2.                                                                 |
| `novari.flyt.egrunnerverv.dispatch.client-id`     | OAuth2 client id for ServiceNow.                                                                      |
| `novari.flyt.egrunnerverv.dispatch.client-secret` | OAuth2 client secret for ServiceNow.                                                                  |
| `novari.flyt.egrunnerverv.dispatch.username`      | ServiceNow brukernavn for password grant (`PasswordGrantAuthorizedClientProvider`).                   |
| `novari.flyt.egrunnerverv.dispatch.password`      | ServiceNow passord for password grant.                                                                |
| `slack.webhook.url`                               | Webhook for Slack-varsling ved manglende arkivressurs.                                                |

Registreringene `intgr-conf-service`, `history-service` og `archive-gateway` bruker den felles
`fint-flyt-authorization-oauth2-client`, mappet til `fint.flyt.authorization.sso.*` med `secretKeyRef`.

## Profiler

Default profiler inkludert via `application.yaml`:

- `flyt-kafka`
- `flyt-logging`
- `flyt-postgres`
- `flyt-security`
- `flyt-file-web-client`
- `flyt-service-now-web-client`

`local-staging` overstyrer blant annet:

- lokal Kafka på `localhost:9092`
- lokal Postgres på `localhost:5439`
- `novari.flyt.file-service-url=http://localhost:8091`
- `novari.flyt.gateway-starter.check-integration-exists=false`
- enklere eGrunnerverv-validering ved å slå av oppslag for saksansvarlig og saksbehandler

## Lokal utvikling

Forutsetninger:

- Java 25
- Docker / Docker Compose
- Gradle wrapper

Start avhengigheter:

```bash
docker compose up -d
```

Dette starter:

- Kafka 3.9.2 på `localhost:9092`
- Postgres på `localhost:5439`

Legg til `--profile tools` for å også starte Kafdrop på http://localhost:19000. Topicene og databasen er tomme ved hver oppstart.

Merk:

- `docker compose` starter ikke `fint-flyt-file-service`; den må kjøres separat eller erstattes via `novari.flyt.file-service-url`
- `local-staging` slår ikke av sikkerheten, så kall mot API-et må ha et token fra eGrunnerverv-klienten dersom du tester HTTP-endepunktene manuelt
- dispatch mot ServiceNow krever gyldige OAuth2-credentials dersom du vil teste hele callback-flyten lokalt

Kjør appen:

```bash
./gradlew bootRun --args='--spring.profiles.active=local-staging'
```

Bygg og tester:

```bash
./gradlew clean build
./gradlew test
./gradlew ktlintCheck
```

## Kustomize og deploy

Kubernetes-manifester ligger i [`kustomize`](kustomize).

Base-manifestet definerer:

- `spec.url.basePath` som tom streng
- ingress-path per overlay
- miljøvariabler og OnePassword-referanser

Ved MVC-oppsett er mønsteret:

```mermaid
flowchart LR
    A["spec.url.basePath = ''"] --> B["Ingress path settes i overlay"]
    B --> C["Overlay setter server.servlet.context-path"]
    C --> D["Actuator probes og metrics følger context path"]
```

Det betyr i praksis:

- `spec.url.basePath` skal ikke brukes til å legge på servlet context path
- overlay skal sette `server.servlet.context-path`
- overlay skal sette `novari.flyt.egrunnerverv.service-context-path`, fordi gatewayens egen context path (tom i api, `/beta` i beta) ikke er den samme som for de andre FLYT-tjenestene. Den gir URL-ene til intgr-conf-service, history-service og archive-gateway
- overlay skal oppdatere probe-paths og metrics-paths tilsvarende

## Relevante filer

- [`build.gradle.kts`](build.gradle.kts)
- [`docker-compose.yaml`](docker-compose.yaml)
- [`Dockerfile`](Dockerfile)
- [`src/main/kotlin/no/novari/flyt/egrunnerverv/gateway/instance/EgrunnervervInstanceController.kt`](src/main/kotlin/no/novari/flyt/egrunnerverv/gateway/instance/EgrunnervervInstanceController.kt)
- [`src/main/kotlin/no/novari/flyt/egrunnerverv/gateway/infrastructure/dispatch/DispatchService.kt`](src/main/kotlin/no/novari/flyt/egrunnerverv/gateway/infrastructure/dispatch/DispatchService.kt)

## Låsing av avhengigheter

Bygget bruker [Gradle dependency locking](https://docs.gradle.org/current/userguide/dependency_locking.html), slik at hvert bygg løser opp nøyaktig de samme direkte og transitive versjonene. De låste versjonene ligger i de committede `gradle.lockfile`-filene. En PR viser derfor alle transitive versjonsendringer den fører med seg. Gradle-plugins låses ikke, fordi Dependabot bare oppdaterer `gradle.lockfile`; versjonene deres er i stedet låst i `plugins`-blokka.

**Automatisk (Dependabot):** Dependabot oppdaterer lockfilene i sine egne PR-er, så det trengs ingen manuelle steg. Hvis to Dependabot-PR-er kommer i konflikt i en lockfile, rebaser Dependabot den gjenværende etter at den første er merget. Skjer ikke det, kommenter `@dependabot recreate` på PR-en.

**Manuelt:** Alle endringer du gjør for hånd som påvirker oppløsningen av avhengigheter, krever at lockfilene regenereres. Det gjelder versjoner, `extra[...]`-properties, constraints og nye eller fjernede avhengigheter:

```bash
./gradlew dependencies --write-locks
```

Commit de oppdaterte lockfilene sammen med endringen. Glemmer du det, feiler bygget både lokalt og i CI med en feilmelding om at den oppløste versjonen «is not part of the dependency lock state».
