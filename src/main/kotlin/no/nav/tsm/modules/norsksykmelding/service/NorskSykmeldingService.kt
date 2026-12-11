package no.nav.tsm.modules.norsksykmelding.service

import java.util.*
import no.nav.tsm.core.model.*
import no.nav.tsm.ktor.kafka.producer.KafkaRecordProducer
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentInfo
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentMedTittel
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentVariantFormat
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.sykmelding.model.*
import no.nav.tsm.sykmelding.ocr.OcrResult

val logger = logger()

class NorskSykmeldingService(
    private val ocrService: OcrService,
    private val safDokumentClient: SafDokumentClient,
    private val tsmJournalposterProducer: KafkaRecordProducer<SykmeldingJournalpost>,
) {

    suspend fun processSykmelding(journalpostMetadata: JournalpostMetadata, journalpostId: String) {
        val sykmeldingId = UUID.randomUUID().toString()
        val dokumenter = hentDokumenter(journalpostMetadata, journalpostId, sykmeldingId)

        val ocrResult = ocrService.tryToParseSykmeldingOcr(dokumenter)

        handleParsingResult(
            ocrResult = ocrResult,
            sykmeldingId = sykmeldingId,
            journalpostId = journalpostId,
            journalpostMetadata = journalpostMetadata,
        )
    }

    private suspend fun hentDokumenter(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
        sykmeldingId: String,
    ): Map<DokumentInfo, ByteArray> {
        return journalpostMetadata.alleDokumenter
            .filter {
                it.variantFormat == DokumentVariantFormat.ARKIV ||
                    it.variantFormat == DokumentVariantFormat.ORIGINAL
            }
            .associateWith {
                safDokumentClient.getDocument(
                    journalpostId,
                    it.dokumentInfoId,
                    it.filtype,
                    it.variantFormat.name,
                    sykmeldingId,
                )
            }
    }

    internal fun handleParsingResult(
        ocrResult: OcrResult,
        sykmeldingId: String,
        journalpostId: String,
        journalpostMetadata: JournalpostMetadata,
    ) {
        when (ocrResult) {
            is OcrResult.Parsed -> {
                val digitalisertSykmelding = toDigitalisertSykmelding(ocrResult)
                val sykmeldingMedJournalpost =
                    toJournalpost(
                        digitalisertSykmelding = digitalisertSykmelding,
                        sykmeldingId = sykmeldingId,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                    )
                logger.info("Successfully parsed OCR result for sykmelding with id $sykmeldingId")
                sendToKafka(sykmeldingMedJournalpost)
            }

            is OcrResult.Failed -> {
                logger.info(
                    "OCR parsing failed for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.NotYetSupported -> {
                logger.info(
                    "OCR parsing not yet supported for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.NoMatch -> {
                logger.info(
                    "OCR parsing resulted in no match for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }

            is OcrResult.TooManyPages -> {
                logger.info(
                    "OCR parsing resulted in too many pages for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: NASJONAL, but sykmelding == null"
                )
                sendToKafka(
                    Nasjonal(
                        type = SykmeldingJournalpostType.NASJONAL,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId,
                        sykmelding = null,
                    )
                )
            }
        }
    }

    fun sendToKafka(sykmeldingJournalpost: SykmeldingJournalpost) {
        try {
            tsmJournalposterProducer.send(sykmeldingJournalpost.sykmeldingId, sykmeldingJournalpost)
            logger.info(
                "Message sykmeldingJournalpost of type ${sykmeldingJournalpost.type} sent to kafka sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}"
            )
        } catch (ex: Exception) {
            logger.error(
                "Failed to send sykmeldingJournalpost of type ${sykmeldingJournalpost.type} to kafka for sykmeldingId: ${sykmeldingJournalpost.sykmeldingId}, journalpostId: ${sykmeldingJournalpost.journalpostId}"
            )
            throw ex
        }
    }

    private fun toJournalpost(
        digitalisertSykmelding: DigitalisertSykmelding,
        sykmeldingId: String,
        journalpostId: String,
        dokumenter: List<DokumentMedTittel>,
    ): Nasjonal {
        return Nasjonal(
            type = SykmeldingJournalpostType.NASJONAL,
            journalpostId = journalpostId,
            dokumenter = dokumenter,
            sykmeldingId = sykmeldingId,
            sykmelding = digitalisertSykmelding,
        )
    }

    internal fun toDigitalisertSykmelding(parsed: OcrResult.Parsed): DigitalisertSykmelding {
        return DigitalisertSykmelding(
            syketilfelletStartDato = parsed.sykmelding.syketilfelletStartDato.valueOrNull(),
            pasient = toPasient(parsed.sykmelding.pasient),
            arbeidsgiver = toDigitalisertSykmeldingArbeidsgiver(parsed.sykmelding.arbeidsgiver),
            medisinskVurdering = toMedisinskVurdering(parsed.sykmelding.medisinskVurdering),
            aktivitet = toAktivitet(parsed.sykmelding.aktivitet),
            prognose = toPrognose(parsed.sykmelding.prognose),
            tiltak = toTiltak(parsed.sykmelding.tiltak),
            bistandNav = toBistandNav(parsed.sykmelding.bistandNav),
            meldingTilArbeidsgiver = parsed.sykmelding.meldingTilArbeidsgiver,
            tilbakedatering = toTilbakedatering(parsed.sykmelding.tilbakedatering),
            sykmelder = toSykmelder(parsed.sykmelding.behandler),
        )
    }

    private fun toSykmelder(behandler: OcrParserBehandler): DigitalisertSykmeldingSykmelder? {

        return DigitalisertSykmeldingSykmelder(
            navn = behandler.navn,
            hpr = behandler.hpr.valueOrNull(),
            telefon = behandler.telefon.valueOrNull(),
            adresse = behandler.adresse,
            behandletDato = behandler.behandletDato.valueOrNull(),
        )
    }

    private fun toTilbakedatering(
        tilbakedatering: OcrParserTilbakedatering
    ): DigitalisertSykmeldingTilbakedatering? {
        return DigitalisertSykmeldingTilbakedatering(
            kontaktDato = tilbakedatering.kontaktDato.valueOrNull(),
            begrunnelse = tilbakedatering.begrunnelse,
        )
    }

    private fun toBistandNav(bistandNav: OcrParserBistandNav): DigitalisertSykmeldingBistandNav? {
        return DigitalisertSykmeldingBistandNav(
            bistandUmiddelbart = isCheckboxChecked(bistandNav.bistandUmiddelbart),
            beskrivBistand = bistandNav.beskrivBistand,
        )
    }

    private fun toTiltak(tiltak: OcrParserTiltak): DigitalisertSykmeldingTiltak? {
        return DigitalisertSykmeldingTiltak(
            tiltakArbeidsplassen = tiltak.tiltakArbeidsplassen,
            tiltakNav = tiltak.tiltakNav,
            andreTiltak = tiltak.andreTiltak,
        )
    }

    private fun toPrognose(prognose: OcrParserPrognose): DigitalisertSykmeldingPrognose? {
        return DigitalisertSykmeldingPrognose(
            arbeidsforEtterPeriode = isCheckboxChecked(prognose.arbeidsforEtterPeriode),
            hensynArbeidsplassen = prognose.hensynArbeidsplassen,
        )
    }

    private fun toPasient(pasient: OcrParserPasient): DigitalisertSykmeldingPasient {
        return DigitalisertSykmeldingPasient(
            fnr = pasient.fnr.value?.text,
            fornavn = pasient.fornavn.value?.text,
            etternavn = pasient.etternavn.value?.text,
            navnFastlege = pasient.navnFastlege,
        )
    }

    private fun toMedisinskVurdering(
        medisinskVurdering: OcrParserMedisinskVurdering
    ): DigitalisertSykmeldingMedisinskVurdering? {
        return DigitalisertSykmeldingMedisinskVurdering(
            hovedDiagnose =
                DigitalisertSykmeldingDiagnose(
                    diagnose = medisinskVurdering.hovedDiagnose?.diagnose.valueOrNull(),
                    system = medisinskVurdering.hovedDiagnose?.system,
                    tekst = medisinskVurdering.hovedDiagnose?.tekst,
                ),
            biDiagnoser = toBidiagnoser(medisinskVurdering.biDiagnoser),
            annenFraversArsak = toAnnenFraversArsak(medisinskVurdering.annenFraversArsak),
            svangerskap = isCheckboxChecked(medisinskVurdering.svangerskap),
            yrkesskade = isCheckboxChecked(medisinskVurdering.yrkesskade),
            yrkesskadeDato = medisinskVurdering.yrkesskadeDato.valueOrNull(),
            skjermetForPasient = isCheckboxChecked(medisinskVurdering.skjermetForPasient),
        )
    }

    private fun toAnnenFraversArsak(
        annenFraversArsak: OcrParserAnnenFraversArsak?
    ): DigitalisertSykmeldingAnnenFraversArsak? {
        if (annenFraversArsak == null) return null
        return DigitalisertSykmeldingAnnenFraversArsak(
            arsak =
                annenFraversArsak.arsak.map { arsak ->
                    DigitalisertSykmeldingLovfestetFravaersgrunn.valueOf(arsak.name)
                },
            beskrivelse = annenFraversArsak.beskrivelse,
            tekst = annenFraversArsak.tekst,
        )
    }

    private fun toBidiagnoser(
        biDiagnoser: List<OcrParserDiagnose>
    ): List<DigitalisertSykmeldingDiagnose?> {
        return biDiagnoser.map {
            DigitalisertSykmeldingDiagnose(
                diagnose = it.diagnose.valueOrNull(),
                system = it.system,
                tekst = it.tekst,
            )
        }
    }

    private fun toDigitalisertSykmeldingArbeidsgiver(
        arbeidsgiver: OcrParserArbeidsgiver
    ): DigitalisertSykmeldingArbeidsgiver {
        return DigitalisertSykmeldingArbeidsgiver(
            harArbeidsgiver = finnArbeidsgiver(arbeidsgiver.harArbeidsgiver.valueOrNull()),
            navn = arbeidsgiver.navn,
            yrkesbetegnelse = arbeidsgiver.yrkesbetegnelse,
            stillingsprosent = arbeidsgiver.stillingsprosent.valueOrNull(),
        )
    }

    private fun finnArbeidsgiver(
        harArbeidsgiver: HarArbeidsgiver?
    ): DigitalisertSykmeldingHarArbeidsgiver? {
        return when (harArbeidsgiver) {
            HarArbeidsgiver.EN_ARBEIDSGIVER -> DigitalisertSykmeldingHarArbeidsgiver.EN_ARBEIDSGIVER
            HarArbeidsgiver.INGEN_ARBEIDSGIVER ->
                DigitalisertSykmeldingHarArbeidsgiver.INGEN_ARBEIDSGIVER

            HarArbeidsgiver.FLERE_ARBEIDSGIVERE ->
                DigitalisertSykmeldingHarArbeidsgiver.FLERE_ARBEIDSGIVERE

            null -> null
        }
    }

    private fun toAktivitet(
        aktivitet: List<OcrParserAktivitet>
    ): List<DigitalisertSykmeldingAktivitet> {
        return aktivitet.map { periode ->
            when (periode) {
                is OcrParserAktivitet.IkkeMulig ->
                    DigitalisertSykmeldingAktivitet.IkkeMulig(
                        fom = periode.fom.valueOrNull(),
                        tom = periode.tom.valueOrNull(),
                        medisinskArsak = isCheckboxChecked(periode.medisinskArsak),
                        arbeidsrelatertArsak = isCheckboxChecked(periode.arbeidsrelatertArsak),
                        medisinskArsakGrunn =
                            periode.medisinskArsakGrunn.valueOrNull()?.let {
                                DigitalisertSykmeldingMedisinskArsakType.valueOf(it.name)
                            },
                        medisinskArsakBegrunn = periode.medisinskArsakBegrunn,
                        arbeidsrelatertArsakGrunn =
                            periode.arbeidsrelatertArsakGrunn.valueOrNull()?.let {
                                DigitalisertSykmeldingArbeidsrelatertArsakType.valueOf(it.name)
                            },
                        arbeidsrelatertArsakBegrunn = periode.arbeidsrelatertArsakBegrunn,
                    )

                is OcrParserAktivitet.Gradert ->
                    DigitalisertSykmeldingAktivitet.Gradert(
                        fom = periode.fom.valueOrNull(),
                        tom = periode.tom.valueOrNull(),
                        grad = periode.grad.valueOrNull(),
                        reisetilskudd = isCheckboxChecked(periode.reisetilskudd),
                    )

                is OcrParserAktivitet.Behandlingsdager ->
                    DigitalisertSykmeldingAktivitet.Behandlingsdager(
                        fom = periode.fom.valueOrNull(),
                        tom = periode.tom.valueOrNull(),
                        antallBehandlingsdager = periode.antallBehandlingsdager.valueOrNull(),
                    )

                is OcrParserAktivitet.Reisetilskudd ->
                    DigitalisertSykmeldingAktivitet.Reisetilskudd(
                        fom = periode.fom.valueOrNull(),
                        tom = periode.tom.valueOrNull(),
                    )

                is OcrParserAktivitet.Avventende ->
                    DigitalisertSykmeldingAktivitet.Avventende(
                        fom = periode.fom.valueOrNull(),
                        tom = periode.tom.valueOrNull(),
                        innspillTilArbeidsgiver = periode.innspillTilArbeidsgiver,
                    )
            }
        }
    }

    private fun isCheckboxChecked(checkboxState: CheckboxState): Boolean? {
        return when (checkboxState) {
            CheckboxState.CHECKED -> true
            CheckboxState.UNCHECKED -> false
            CheckboxState.UNCERTAIN -> null
        }
    }
}
