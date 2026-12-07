package no.nav.tsm.modules.norsksykmelding.service

import arrow.core.getOrElse
import java.time.LocalDateTime
import java.util.*
import no.nav.tsm.core.model.DigitalisertSykmelding
import no.nav.tsm.core.model.DigitalisertSykmeldingAktivitet
import no.nav.tsm.core.model.DigitalisertSykmeldingAnnenFraversArsak
import no.nav.tsm.core.model.DigitalisertSykmeldingArbeidsgiver
import no.nav.tsm.core.model.DigitalisertSykmeldingArbeidsrelatertArsakType
import no.nav.tsm.core.model.DigitalisertSykmeldingDiagnose
import no.nav.tsm.core.model.DigitalisertSykmeldingHarArbeidsgiver
import no.nav.tsm.core.model.DigitalisertSykmeldingLovfestetFravaersgrunn
import no.nav.tsm.core.model.DigitalisertSykmeldingMedisinskArsakType
import no.nav.tsm.core.model.DigitalisertSykmeldingMedisinskVurdering
import no.nav.tsm.core.model.DigitalisertSykmeldingPasient
import no.nav.tsm.core.model.SykmeldingJournalpost
import no.nav.tsm.core.model.SykmeldingJournalpostType
import no.nav.tsm.core.model.Ukjent
import no.nav.tsm.ktor.logger
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlPerson
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.findActiveIdent
import no.nav.tsm.modules.journalfoeringhendelse.saf.SafDokumentClient
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentInfo
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.DokumentVariantFormat
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.JournalpostMetadata
import no.nav.tsm.modules.norsksykmelding.ocr.service.OcrService
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.model.Sykmelder
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.service.TsmBehandlerService
import no.nav.tsm.sykmelding.model.CheckboxState
import no.nav.tsm.sykmelding.model.HarArbeidsgiver
import no.nav.tsm.sykmelding.model.OcrParserAktivitet
import no.nav.tsm.sykmelding.model.OcrParserAnnenFraversArsak
import no.nav.tsm.sykmelding.model.OcrParserArbeidsgiver
import no.nav.tsm.sykmelding.model.OcrParserDiagnose
import no.nav.tsm.sykmelding.model.OcrParserMedisinskVurdering
import no.nav.tsm.sykmelding.model.OcrParserPasient
import no.nav.tsm.sykmelding.model.valueOrNull
import no.nav.tsm.sykmelding.ocr.OcrResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val logger = logger()

class NorskSykmeldingService(
    private val ocrService: OcrService,
    private val safDokumentClient: SafDokumentClient,
    private val tsmBehandlerService: TsmBehandlerService,
) {

    suspend fun processSykmelding(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
        pasient: PdlPerson?,
    ) {
        val sykmeldingId = UUID.randomUUID().toString()
        val dokumenter = hentDokumenter(journalpostMetadata, journalpostId, sykmeldingId)

        val aktorId = pasient?.findActiveIdent(PdlIdentgruppe.AKTORID)
        val ident = pasient?.findActiveIdent(PdlIdentgruppe.FOLKEREGISTERIDENT)

        if (aktorId != null && ident != null) {
            val ocrResult = ocrService.tryToParseSykmeldingOcr(dokumenter)

            handleParsingResult(
                ocrResult = ocrResult,
                aktorId = aktorId,
                ident = ident,
                pasient = pasient,
                sykmeldingId = sykmeldingId,
                journalpostId = journalpostId,
                journalpostMetadata = journalpostMetadata
            )

        } else {
            sendToKafka(
                Ukjent(
                    type = SykmeldingJournalpostType.UKJENT,
                    journalpostId = journalpostId,
                    dokumenter = journalpostMetadata.dokumenter,
                    sykmeldingId = sykmeldingId
                )
            )
        }
    }

    private suspend fun hentDokumenter(
        journalpostMetadata: JournalpostMetadata,
        journalpostId: String,
        sykmeldingId: String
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

    private suspend fun handleParsingResult(
        ocrResult: OcrResult,
        aktorId: String,
        ident: String,
        pasient: PdlPerson,
        sykmeldingId: String,
        journalpostId: String,
        journalpostMetadata: JournalpostMetadata,
    ) {
        val datoOpprettet = journalpostMetadata.datoOpprettet

        when (ocrResult) {
            is OcrResult.Parsed -> {
                val sykmelder =
                    tsmBehandlerService
                        .byHpr(ocrResult.sykmelding.behandler.hpr.toString())
                        .getOrElse { error ->
                            throw IllegalStateException(
                                "Tsmbehandler failed to fetch sykmelder: $error"
                            )
                        }

                logger.info("Fetched sykmelder from tsm-behandler with id $sykmeldingId")

                val digitalisertSykmelding =
                    toDigitalisertSykmelding(ocrResult, pasient, sykmelder)
                val sykmeldingMedJournalpost =
                    toJournalpost(
                        digitalisertSykmelding,
                        sykmeldingId,
                        pasient,
                        datoOpprettet,
                        journalpostId,
                        aktorId,
                        ident,
                    )
                sendToKafka(sykmeldingMedJournalpost)
            }

            is OcrResult.Failed -> {
                logger.info("OCR parsing failed for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: UKJENT")
                sendToKafka(
                    Ukjent(
                        type = SykmeldingJournalpostType.UKJENT,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId
                    )
                )
            }

            is OcrResult.NotYetSupported -> {
                logger.info("OCR parsing not yet supported for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: UKJENT")
                sendToKafka(
                    Ukjent(
                        type = SykmeldingJournalpostType.UKJENT,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId
                    )
                )
            }

            is OcrResult.NoMatch -> {
                logger.info("OCR parsing resulted in no match for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: UKJENT")
                sendToKafka(
                    Ukjent(
                        type = SykmeldingJournalpostType.UKJENT,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId
                    )
                )
            }

            is OcrResult.TooManyPages -> {
                logger.info("OCR parsing resulted in too many pages for sykmelding with id $sykmeldingId. Creating SykmeldingJournalpost as type: UKJENT")
                sendToKafka(
                    Ukjent(
                        type = SykmeldingJournalpostType.UKJENT,
                        journalpostId = journalpostId,
                        dokumenter = journalpostMetadata.dokumenter,
                        sykmeldingId = sykmeldingId
                    )
                )
            }
        }
    }

    fun sendToKafka(sykmeldingJournalpost: SykmeldingJournalpost) {
        logger.info("Made it to sendToKafka")
        // TODO implemented this last
        TODO("Not yet implemented")
    }

    private fun toJournalpost(
        digitalisertSykmelding: DigitalisertSykmelding,
        sykmeldingId: String,
        pasient: PdlPerson,
        datoOpprettet: LocalDateTime?,
        journalpostId: String,
        aktorId: String,
        fnr: String,
    ): SykmeldingJournalpost {
        TODO("map it")
    }

    private fun toDigitalisertSykmelding(
        parsed: OcrResult.Parsed,
        pasient: PdlPerson,
        sykmelder: Sykmelder,
    ): DigitalisertSykmelding {
        return DigitalisertSykmelding(
            syketilfelletStartDato = parsed.sykmelding.syketilfelletStartDato?.text?.let {
                LocalDate.parse(
                    it,
                    DateTimeFormatter.ISO_DATE
                )
            },
            pasient = toPasient(parsed.sykmelding.pasient, pasient),
            arbeidsgiver = toDigitalisertSykmeldingArbeidsgiver(parsed.sykmelding.arbeidsgiver),
            medisinskVurdering = toMedisinskVurdering(parsed.sykmelding.medisinskVurdering),
            aktivitet = toAktivitet(parsed.sykmelding.aktivitet),
            prognose = TODO(),
            tiltak = TODO(),
            bistandNav = TODO(),
            meldingTilArbeidsgiver = TODO(),
            tilbakedatering = TODO(),
            behandler = TODO()
        )

    }

    private fun toPasient(pasient: OcrParserPasient, pdlPerson: PdlPerson): DigitalisertSykmeldingPasient {
        return DigitalisertSykmeldingPasient(
            fnr = finnIdent(pdlPerson, pasient.fnr.value?.text),
            fornavn = pasient.fornavn.value?.text,
            etternavn = pasient.etternavn.value?.text,
            navnFastlege = pasient.navnFastlege
        )
    }

    private fun finnIdent(pasient: PdlPerson, parsedFnr: String?): String? {
        //TODO ønsker vi å samanlikne parsa fnr og det i saka? er logikken her då rett ifht return value ?
        val ident = pasient.identer.filter { it.gruppe == PdlIdentgruppe.FOLKEREGISTERIDENT }.firstOrNull()?.ident
        if (ident != null && parsedFnr != null && ident != parsedFnr) {
            logger.warn("Mismatch between PDL ident and parsed FNR: PDL=$ident, parsed=$parsedFnr")
        }
        return ident ?: parsedFnr
    }

    private fun toMedisinskVurdering(medisinskVurdering: OcrParserMedisinskVurdering): DigitalisertSykmeldingMedisinskVurdering? {
        return DigitalisertSykmeldingMedisinskVurdering(
            hovedDiagnose = DigitalisertSykmeldingDiagnose(
                diagnose = medisinskVurdering.hovedDiagnose?.diagnose.valueOrNull(),
                system = medisinskVurdering.hovedDiagnose?.system,
                tekst = medisinskVurdering.hovedDiagnose?.tekst
            ),
            biDiagnoser = toBidiagnoser(medisinskVurdering.biDiagnoser),
            annenFraversArsak = toAnnenFraversArsak(medisinskVurdering.annenFraversArsak),
            svangerskap = isCheckboxChecked(medisinskVurdering.svangerskap),
            yrkesskade = isCheckboxChecked(medisinskVurdering.yrkesskade),
            yrkesskadeDato = medisinskVurdering.yrkesskadeDato?.text?.let {
                LocalDate.parse(
                    it,
                    DateTimeFormatter.ISO_DATE
                )
            },
            skjermetForPasient = isCheckboxChecked(medisinskVurdering.skjermetForPasient)
        )
    }

    private fun toAnnenFraversArsak(annenFraversArsak: OcrParserAnnenFraversArsak?): DigitalisertSykmeldingAnnenFraversArsak? {
        if (annenFraversArsak == null) return null
        return DigitalisertSykmeldingAnnenFraversArsak(
            arsak = annenFraversArsak.arsak.map { arsak ->
                DigitalisertSykmeldingLovfestetFravaersgrunn.valueOf(arsak.name)
            },
            beskrivelse = annenFraversArsak.beskrivelse,
            tekst = annenFraversArsak.tekst
        )
    }

    private fun toBidiagnoser(biDiagnoser: List<OcrParserDiagnose>): List<DigitalisertSykmeldingDiagnose?> {
        return biDiagnoser.map {
            DigitalisertSykmeldingDiagnose(
                diagnose = it.diagnose.valueOrNull(),
                system = it.system,
                tekst = it.tekst
            )
        }
    }

    private fun toDigitalisertSykmeldingArbeidsgiver(arbeidsgiver: OcrParserArbeidsgiver): DigitalisertSykmeldingArbeidsgiver {
        return DigitalisertSykmeldingArbeidsgiver(
            harArbeidsgiver = finnArbeidsgiver(arbeidsgiver.harArbeidsgiver.valueOrNull()),
            navn = arbeidsgiver.navn,
            yrkesbetegnelse = arbeidsgiver.yrkesbetegnelse,
            stillingsprosent = arbeidsgiver.stillingsprosent?.text?.toIntOrNull()
        )
    }

    private fun finnArbeidsgiver(harArbeidsgiver: HarArbeidsgiver?): DigitalisertSykmeldingHarArbeidsgiver? {
        return when (harArbeidsgiver) {
            HarArbeidsgiver.EN_ARBEIDSGIVER -> DigitalisertSykmeldingHarArbeidsgiver.EN_ARBEIDSGIVER
            HarArbeidsgiver.INGEN_ARBEIDSGIVER -> DigitalisertSykmeldingHarArbeidsgiver.INGEN_ARBEIDSGIVER
            HarArbeidsgiver.FLERE_ARBEIDSGIVERE -> DigitalisertSykmeldingHarArbeidsgiver.FLERE_ARBEIDSGIVERE
            null -> null
        }
    }

    private fun toAktivitet(aktivitet: List<OcrParserAktivitet>): List<DigitalisertSykmeldingAktivitet> {
        return aktivitet.map { periode ->
            when (periode) {
                is OcrParserAktivitet.IkkeMulig -> DigitalisertSykmeldingAktivitet.IkkeMulig(
                    fom = periode.fom.valueOrNull(),
                    tom = periode.tom.valueOrNull(),
                    medisinskArsak = isCheckboxChecked(periode.medisinskArsak),
                    arbeidsrelatertArsak = isCheckboxChecked(periode.arbeidsrelatertArsak),
                    medisinskArsakGrunn = periode.medisinskArsakGrunn.valueOrNull()?.let {
                        DigitalisertSykmeldingMedisinskArsakType.valueOf(it.name)
                    },
                    medisinskArsakBegrunn = periode.medisinskArsakBegrunn,
                    arbeidsrelatertArsakGrunn = periode.arbeidsrelatertArsakGrunn.valueOrNull()?.let {
                        DigitalisertSykmeldingArbeidsrelatertArsakType.valueOf(it.name)
                    },
                    arbeidsrelatertArsakBegrunn = periode.arbeidsrelatertArsakBegrunn
                )
                is OcrParserAktivitet.Gradert -> DigitalisertSykmeldingAktivitet.Gradert(
                    fom = periode.fom.valueOrNull(),
                    tom = periode.tom.valueOrNull(),
                    grad = periode.grad.valueOrNull(),
                    reisetilskudd = isCheckboxChecked(periode.reisetilskudd)
                )
                is OcrParserAktivitet.Behandlingsdager -> DigitalisertSykmeldingAktivitet.Behandlingsdager(
                    fom = periode.fom.valueOrNull(),
                    tom = periode.tom.valueOrNull(),
                    antallBehandlingsdager = periode.antallBehandlingsdager.valueOrNull()
                )
                is OcrParserAktivitet.Reisetilskudd -> DigitalisertSykmeldingAktivitet.Reisetilskudd(
                    fom = periode.fom.valueOrNull(),
                    tom = periode.tom.valueOrNull()
                )
                is OcrParserAktivitet.Avventende -> DigitalisertSykmeldingAktivitet.Avventende(
                    fom = periode.fom.valueOrNull(),
                    tom = periode.tom.valueOrNull(),
                    innspillTilArbeidsgiver = periode.innspillTilArbeidsgiver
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
