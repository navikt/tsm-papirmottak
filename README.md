# tsm-papirmottak
`tsm-papirmottak` consumes journalpost entry events for papirsykmeldinger
, retrieves journalpost entries from SAF, and attempts to get them ready for digitization

## TODO before real prod
- [ ] Write more unit tests
- [ ] Test more OCR scanning to handle more cases 

## How tsm-papirmottak works

The app has separate flows for Norwegian and foreign sykmelding.
Both publish a `SykmeldingJournalpost` to `tsm.journalposter`, using a newly
generated UUID (`sykmeldingId`) as the Kafka key. Each message includes the
`journalpostId` and document references from SAF, not the document files themselves.

### Shared intake and routing

1. **Filter journal entry events.** The app reads from the Kafka topic
   `teamdokumenthandtering.aapen-dok-journalfoering`. It processes only events
   with subject code `SYM` (`temaNytt`), an intake channel of `SKAN_NETS`, `SKAN_IM`,
   `NAV_NO`, or `EESSI`, and an event type of `MidlertidigJournalført`,
   `JournalpostMottatt`, or `TemaEndret`.
2. **Look up the journal entry in SAF.** The app uses the `journalpostId`
   from the event to retrieve metadata. Only entries with status `MOTTATT`
   or `FEILREGISTRERT` proceed. At least one document with an `ARKIV` variant
   is required.
3. **Choose the Norwegian or foreign sykmelding flow.** The document letter code
   (`brevkode`) determines the flow. If a document has an `ORIGINAL` variant,
   the app uses the letter code of the first such document. Otherwise, it
   checks all documents for a foreign letter code. `NAV 08-07.04 U` and the
   legacy code `900023` select the foreign flow; other codes, including
   `NAV 08-07.04`, select the Norwegian flow.

### Norwegian sykmelding

`NorskSykmeldingService` attempts to digitize the sykmelding before publishing:

1. Retrieve the `ARKIV` and `ORIGINAL` document variants from SAF.
2. Run optical character recognition (OCR) if exactly one retrieved variant
   is a PDF. Zero or multiple PDFs produce a `Failed` result without running OCR.
3. Publish a `NASJONAL` message. The OCR result determines its `sykmelding` field:

| OCR result | Published `sykmelding` |
| --- | --- |
| `Parsed` | A `DigitalisertSykmelding` mapped from the parsed data. |
| `Failed`, `NoMatch`, `NotYetSupported`, or `TooManyPages` | `null`; the journal entry and document references are still included. |

An unsuccessful OCR result stays in the Norwegian flow; it is not reclassified
as a foreign sykmelding.

### Foreign sykmelding

`UtenlandskSykmeldingService` publishes an `UTENLANDSK` message directly from
the journal entry metadata. It does not download document contents or run OCR.
The message contains the IDs and document references, with no `sykmelding` field.

Kafka publishing errors propagate in both flows rather than being treated as
successful processing.

## Flowchart

The diagram shows the scanning path into Joark and how tsm-papirmottak processes
journal entry events through the Norwegian and foreign flows.

```mermaid
flowchart TB
    subgraph scanning["Iron Mountain"]
        paper["Papirsykmelding"] --> scanner["Scanner"]
        scanner --> files["Scanned documents file area"]
    end

    subgraph archive["Team Dokumenthandtering"]
        skanmothelse["Skanmothelse"] --> joark["Joark"]
        skanmotovrig["Skanmotovrig"] --> joark
        joark --> events[("teamdokumenthandtering.aapen-dok-journalfoering")]
        saf["SAF"]
    end

    subgraph tsm["TSM"]
        subgraph app["tsm-papirmottak"]
            relevant{"Relevant event?"}
            relevant -->|No| ignored["Ignore event"]
            relevant -->|Yes| metadata["Fetch journal entry metadata"]
            metadata --> status{"MOTTATT or FEILREGISTRERT?"}
            status -->|No| ignored
            status -->|Yes| route{"Route by brevkode"}

            route -->|Foreign| foreignId["Generate sykmeldingId"]
            foreignId --> foreign["UTENLANDSK<br/>Document references only<br/>No document download or OCR"]

            route -->|Norwegian| nationalId["Generate sykmeldingId"]
            nationalId --> documents["Fetch ARKIV and ORIGINAL variants"]
            documents --> pdf{"Exactly one PDF?"}
            pdf -->|Yes| ocr["Run OCR"]
            pdf -->|No| unparsed["NASJONAL<br/>sykmelding = null"]
            ocr --> result{"Parsed?"}
            result -->|Yes| parsed["NASJONAL<br/>sykmelding = digitized data"]
            result -->|No| unparsed

            foreign --> publish["Publish with sykmeldingId as Kafka key"]
            parsed --> publish
            unparsed --> publish
        end
        publish --> journalposter[("tsm.journalposter")]
    end

    files --> skanmothelse
    files --> skanmotovrig
    events --> relevant
    metadata <-->|Metadata| saf
    documents <-->|Document contents| saf
```

## Requirements for developing the application
#### Java
Make sure you have the Java JDK 25 installed
You can check which version you have installed using this command:
``` bash
java -version
```
or install it: https://sdkman.io/

#### Docker
Make sure you have docker installed using this command:
You can check which version you have installed using this command:
``` bash
docker --version
```
or install it: https://docs.docker.com/engine/install/

#### Docker Compose
Make sure you have docker compose installed using this command:
You can check which version you have installed using this command:
``` bash
docker compose version
```
or install it: https://docs.docker.com/compose/install/


### Building the application
To build the application locally and run tests you can simply run
``` bash
./gradlew clean build
 ```

### Running the application locally
Run in development to enable hot reloading and stubbed external dependencies:

#### With Gradle and Docker Compose

``` bash
./gradlew runLocal
```

#### With IntelliJ

In IntelliJ go to the run the main function,
then "Modify Run configuration..."
then add `-Dio.ktor.development=true -config=application-local.conf` to the "Program arguments".

#### Kafka message
```bash
docker compose exec -T schema-registry kafka-avro-console-producer \
  --bootstrap-server kafka:29092 \
  --topic teamdokumenthandtering.aapen-dok-journalfoering \
  --property schema.registry.url=http://localhost:8081 \
  --property parse.key=true \
  --property key.separator=: \
  --property key.serializer=org.apache.kafka.common.serialization.StringSerializer \
  --property 'value.schema={
    "type": "record",
    "name": "JournalfoeringHendelseRecord",
    "namespace": "no.nav.joarkjournalfoeringhendelser",
    "fields": [
      {"name": "hendelsesId", "type": "string"},
      {"name": "versjon", "type": "int"},
      {"name": "hendelsesType", "type": "string"},
      {"name": "journalpostId", "type": "long"},
      {"name": "journalpostStatus", "type": "string"},
      {"name": "temaGammelt", "type": "string"},
      {"name": "temaNytt", "type": "string"},
      {"name": "mottaksKanal", "type": "string"},
      {"name": "kanalReferanseId", "type": "string"},
      {"name": "behandlingstema", "type": "string", "default": ""}
    ]
  }' \
  < src/test/resources/kafkaMessage.txt
```


### Finding new available dependencies
``` bash
./gradlew dependencyUpdates
```

### Upgrading the Gradle wrapper version to latest
``` bash
./gradlew :wrapper --gradle-version latest
```

## Contributing

To get started, fork the repository and create a new branch.

See details in [CONTRIBUTING.md](CONTRIBUTING.md)

### Contact

This project is maintained by [navikt/tsm](CODEOWNERS)

Questions and/or feature requests? 
Please create an [issue](https://github.com/navikt/tsm-papirmottak/issues)

If you work in [@navikt](https://github.com/navikt) you can reach us at the Slack
channel [#team-symfoni](https://nav-it.slack.com/archives/C07MY3KCDS5)
