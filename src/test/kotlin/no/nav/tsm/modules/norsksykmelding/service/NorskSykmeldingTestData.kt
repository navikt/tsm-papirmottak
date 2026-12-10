package no.nav.tsm.modules.norsksykmelding.service

import java.time.LocalDate
import java.time.LocalDateTime
import no.nav.tsm.core.model.*
import no.nav.tsm.diagnoser.ICPC2
import no.nav.tsm.ktor.core.SimpleNavn
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdent
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlIdentgruppe
import no.nav.tsm.modules.journalfoeringhendelse.pdl.models.PdlPerson
import no.nav.tsm.modules.journalfoeringhendelse.saf.models.*
import no.nav.tsm.modules.norsksykmelding.tsmbehandler.model.Sykmelder
import no.nav.tsm.sykmelding.model.*
import no.nav.tsm.sykmelding.ocr.OcrResult

internal object NorskSykmeldingTestData {
    const val journalpostId = "123456789"
    const val sykmeldingId = "f1b6dc29-94dc-41cb-8236-c2a18599e05e"
    const val fnr = "12345678910"
    const val hpr = "1234567"

    val pasient =
        PdlPerson(
            foedselsdato = LocalDate.of(1990, 1, 1),
            identer =
                listOf(
                    PdlIdent(fnr, PdlIdentgruppe.FOLKEREGISTERIDENT, historisk = false),
                    PdlIdent("test-aktor-id", PdlIdentgruppe.AKTORID, historisk = false),
                ),
        )

    val sykmelder =
        Sykmelder.MedSuspensjon(
            hpr = hpr,
            navn = SimpleNavn(fornavn = "Test", mellomnavn = null, etternavn = "Lege"),
            godkjenninger = emptyList(),
            ident = "10987654321",
            suspendert = false,
        )

    val arkivDokument =
        DokumentInfo(
            journalpostId = journalpostId,
            dokumentInfoId = "dokument-1",
            filtype = "pdf",
            filUUID = "arkiv-fil",
            variantFormat = DokumentVariantFormat.ARKIV,
        )
    val originalDokument =
        arkivDokument.copy(
            filtype = "xml",
            filUUID = "original-fil",
            variantFormat = DokumentVariantFormat.ORIGINAL,
        )
    val sladdetDokument =
        arkivDokument.copy(filUUID = "sladdet-fil", variantFormat = DokumentVariantFormat.SLADDET)

    val journalpostMetadata =
        JournalpostMetadata(
            bruker = Bruker(fnr, "FNR"),
            dokumenter =
                listOf(
                    DokumentMedTittel(
                        tittel = "Testsykmelding",
                        dokumentInfoId = arkivDokument.dokumentInfoId,
                        variantformat = DokumentVariantFormat.ARKIV,
                    )
                ),
            jpErIkkeJournalfort = true,
            gjelderUtland = false,
            datoOpprettet = LocalDateTime.of(2026, 12, 3, 10, 0),
            dokumentInfoIdPdf = arkivDokument.dokumentInfoId,
            alleDokumenter = listOf(arkivDokument, originalDokument, sladdetDokument),
        )

    private val hoveddiagnose = requireNotNull(ICPC2["L02"])
    private val bidiagnose = requireNotNull(ICPC2["L03"])

    val ocrSykmelding =
        OcrParserSykmelding(
            templateVersion = "03.2019",
            syketilfelletStartDato = OcrValue.Read(LocalDate.of(2026, 12, 1), "01.12.2026"),
            pasient =
                OcrParserPasient(
                    fnr = crossChecked(fnr),
                    fornavn = crossChecked("Test"),
                    etternavn = crossChecked("Pasient"),
                    telefon = OcrValue.Read("12345678", "12 34 56 78"),
                    navnFastlege = "Test Fastlege",
                    navKontor = "Testkontor",
                ),
            arbeidsgiver =
                OcrParserArbeidsgiver(
                    harArbeidsgiver = OcrValue.Read(HarArbeidsgiver.EN_ARBEIDSGIVER, "En"),
                    navn = "Testbedrift",
                    yrkesbetegnelse = "Utvikler",
                    stillingsprosent = OcrValue.Read(80, "80 %"),
                ),
            medisinskVurdering =
                OcrParserMedisinskVurdering(
                    hovedDiagnose =
                        OcrParserDiagnose(
                            OcrValue.Read(hoveddiagnose, "L02"),
                            "ICPC-2",
                            "Testdiagnose",
                        ),
                    biDiagnoser =
                        listOf(
                            OcrParserDiagnose(
                                OcrValue.Read(bidiagnose, "L03"),
                                "ICPC-2",
                                "Testbidiagnose",
                            )
                        ),
                    annenFraversArsak = null,
                    svangerskap = CheckboxState.UNCHECKED,
                    yrkesskade = CheckboxState.CHECKED,
                    yrkesskadeDato = OcrValue.Read(LocalDate.of(2026, 11, 30), "30.11.2026"),
                    skjermetForPasient = CheckboxState.UNCHECKED,
                ),
            aktivitet =
                listOf(
                    OcrParserAktivitet.Gradert(
                        fom = OcrValue.Read(LocalDate.of(2026, 12, 1), "01.12.2026"),
                        tom = OcrValue.Read(LocalDate.of(2026, 12, 14), "14.12.2026"),
                        grad = OcrValue.Read(50, "50 %"),
                        reisetilskudd = CheckboxState.UNCHECKED,
                    )
                ),
            prognose =
                OcrParserPrognose(
                    arbeidsforEtterPeriode = CheckboxState.CHECKED,
                    hensynArbeidsplassen = "Tilpassede oppgaver",
                ),
            tiltak =
                OcrParserTiltak(
                    tiltakArbeidsplassen = "Tilrettelegging",
                    tiltakNav = "Oppfolging",
                    andreTiltak = "Gradvis opptrapping",
                ),
            bistandNav =
                OcrParserBistandNav(
                    bistandUmiddelbart = CheckboxState.CHECKED,
                    beskrivBistand = "Behov for oppfolging",
                ),
            meldingTilArbeidsgiver = "Tilpass arbeidstiden",
            tilbakedatering =
                OcrParserTilbakedatering(
                    kontaktDato = OcrValue.Read(LocalDate.of(2026, 12, 1), "01.12.2026"),
                    begrunnelse = "Kontaktet legekontoret",
                ),
            behandler =
                OcrParserBehandler(
                    navn = "Test Lege",
                    hpr = OcrValue.Read(hpr, hpr),
                    telefon = OcrValue.Read("87654321", "87 65 43 21"),
                    adresse = "Testveien 1",
                    behandletDato = OcrValue.Read(LocalDate.of(2026, 12, 2), "02.12.2026 signatur"),
                ),
        )

    val parsed = OcrResult.Parsed(ocrSykmelding, emptyList())
    val unsuccessfulResults =
        listOf(
            OcrResult.Failed("Could not read test document"),
            OcrResult.NoMatch,
            OcrResult.NotYetSupported,
            OcrResult.TooManyPages(pages = 5, maxPages = 4),
        )

    val digitalisertSykmelding =
        DigitalisertSykmelding(
            syketilfelletStartDato = LocalDate.of(2026, 12, 1),
            pasient =
                DigitalisertSykmeldingPasient(
                    fnr = fnr,
                    fornavn = "Test",
                    etternavn = "Pasient",
                    navnFastlege = "Test Fastlege",
                ),
            arbeidsgiver =
                DigitalisertSykmeldingArbeidsgiver(
                    harArbeidsgiver = DigitalisertSykmeldingHarArbeidsgiver.EN_ARBEIDSGIVER,
                    navn = "Testbedrift",
                    yrkesbetegnelse = "Utvikler",
                    stillingsprosent = 80,
                ),
            medisinskVurdering =
                DigitalisertSykmeldingMedisinskVurdering(
                    hovedDiagnose =
                        DigitalisertSykmeldingDiagnose(hoveddiagnose, "ICPC-2", "Testdiagnose"),
                    biDiagnoser =
                        listOf(
                            DigitalisertSykmeldingDiagnose(bidiagnose, "ICPC-2", "Testbidiagnose")
                        ),
                    annenFraversArsak = null,
                    svangerskap = false,
                    yrkesskade = true,
                    yrkesskadeDato = LocalDate.of(2026, 11, 30),
                    skjermetForPasient = false,
                ),
            aktivitet =
                listOf(
                    DigitalisertSykmeldingAktivitet.Gradert(
                        fom = LocalDate.of(2026, 12, 1),
                        tom = LocalDate.of(2026, 12, 14),
                        grad = 50,
                        reisetilskudd = false,
                    )
                ),
            prognose = DigitalisertSykmeldingPrognose(true, "Tilpassede oppgaver"),
            tiltak =
                DigitalisertSykmeldingTiltak(
                    tiltakArbeidsplassen = "Tilrettelegging",
                    tiltakNav = "Oppfolging",
                    andreTiltak = "Gradvis opptrapping",
                ),
            bistandNav = DigitalisertSykmeldingBistandNav(true, "Behov for oppfolging"),
            meldingTilArbeidsgiver = "Tilpass arbeidstiden",
            tilbakedatering =
                DigitalisertSykmeldingTilbakedatering(
                    LocalDate.of(2026, 12, 1),
                    "Kontaktet legekontoret",
                ),
            behandler =
                DigitalisertSykmeldingSykmelder(
                    navn = "Test Lege",
                    hpr = hpr,
                    telefon = "87654321",
                    adresse = "Testveien 1",
                    behandletDato = LocalDate.of(2026, 12, 2),
                ),
        )

    private fun crossChecked(value: String): OcrCrossChecked<String> =
        OcrCrossChecked(OcrValue.Read(value, value), emptyList(), confirmations = 1)
}
