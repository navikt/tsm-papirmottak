# tsm-papirmottak
`tsm-papirmottak` consumes journal entry events for paper sick leave
certificates, retrieves journal entries from SAF, and attempts to digitize
Norwegian certificates.

## How tsm-papirmottak works

1. **Filter journal entry events.** The app reads from the Kafka topic
   `teamdokumenthandtering.aapen-dok-journalfoering`. It processes only events
   with subject code `SYM`, an intake channel of `SKAN_NETS`, `SKAN_IM`,
   `NAV_NO`, or `EESSI`, and an event type of `MidlertidigJournalført`,
   `JournalpostMottatt`, or `TemaEndret`.
2. **Look up the journal entry in SAF.** The app uses the journalpostId
   from the event to retrieve metadata. Only entries with status `MOTTATT`
   or `FEILREGISTRERT` proceed. The letter code in the document metadata
   determines whether the certificate is treated as Norwegian or foreign.
3. **Attempt to digitize papirsykmelding.** The app generates a
   sykmeldingsId and retrieves the `ARKIV` and `ORIGINAL` document variants
   from SAF. It runs optical character recognition (OCR) only if exactly one
   of the retrieved variants is a PDF. If parsing succeeds, the app creates a
   `NASJONAL` record with document references and the digitized certificate.
   If no parsed result is available, it creates the same type of record with
   document references but no digitized certificate data (`sykmelding = null`).

## FlowChart
This the high level flow of the application
```mermaid
  flowchart LR
      subgraph Iron Mountain
          papirsykmelding
          id1(Iron Mountain Skanner)
          id2(Scanned documents file area)
      end
    subgraph Team Dokumenthandtering
        id3([Skanmothelse])
        id4([Skanmotovrig])
        id5([joark])
        id7[saf]
        A[\teamdokumenthandtering.aapen-dok-journalfoering/]
    end
    subgraph TSM
        id6[tsm-papirmottak]
        C[\tsm.journalposter/]
      end
    papirsykmelding --> id1(Iron Mountain Skanner)
    id1(Iron Mountain Skanner) --> id2(Scanned documents file area)
    id2(Scanned documents file area) --> id3([Skanmothelse])
    id2(Scanned documents file area) --> id4([Skanmotovrig])
    id3([Skanmothelse]) --> id5([joark])
    id4([Skanmotovrig]) --> id5([joark])
    id5([joark]) --> A[\teamdokumenthandtering.aapen-dok-journalfoering/]
    A[\teamdokumenthandtering.aapen-dok-journalfoering/] --> |Read from topic| id6[tsm-papirmottak]
    id6[tsm-papirmottak] <--> |Fetch journalpostMetdata| id7[saf]
    id6[tsm-papirmottak] <--> |Fetch journalpost document| id7[saf]
    id6[tsm-papirmottak] <--> |Write to topic| C[\tsm.journalposter/]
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
