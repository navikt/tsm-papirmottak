package no.nav.tsm.core.model

import java.time.LocalDate
import no.nav.tsm.ktor.logger

private val logger = logger()

data class DigitalisertSykmelding(
    val syketilfelletStartDato: LocalDate?,
    val pasient: DigitalisertSykmeldingPasient?,
    val arbeidsgiver: DigitalisertSykmeldingArbeidsgiver?,
    val medisinskVurdering: DigitalisertSykmeldingMedisinskVurdering?,
    val aktivitet: List<DigitalisertSykmeldingAktivitet>?,
    val prognose: DigitalisertSykmeldingPrognose?,
    val tiltak: DigitalisertSykmeldingTiltak?,
    val bistandNav: DigitalisertSykmeldingBistandNav?,
    val meldingTilArbeidsgiver: String?,
    val tilbakedatering: DigitalisertSykmeldingTilbakedatering?,
    val behandler: DigitalisertSykmeldingBehandler?,
)

data class DigitalisertSykmeldingPasient(
    val fnr: String?,
    val fornavn: String?,
    val etternavn: String?,
    val navnFastlege: String?,
)

data class DigitalisertSykmeldingArbeidsgiver(
    val harArbeidsgiver: DigitalisertSykmeldingHarArbeidsgiver?,
    val navn: String?,
    val yrkesbetegnelse: String?,
    val stillingsprosent: Int?,
)

enum class DigitalisertSykmeldingHarArbeidsgiver {
    EN_ARBEIDSGIVER,
    FLERE_ARBEIDSGIVERE,
    INGEN_ARBEIDSGIVER,
}

data class DigitalisertSykmeldingMedisinskVurdering(
    val hovedDiagnose: DigitalisertSykmeldingDiagnose?,
    val biDiagnoser: List<DigitalisertSykmeldingDiagnose?>,
    val annenFraversArsak: DigitalisertSykmeldingAnnenFraversArsak?,
    val svangerskap: Boolean?,
    val yrkesskade: Boolean?,
    val yrkesskadeDato: LocalDate?,
    val skjermetForPasient: Boolean?,
)

data class DigitalisertSykmeldingDiagnose(
    val diagnose: DigitalisertSykmeldingDiagnose?,
    val system: String?,
    val tekst: String?,
)

data class DigitalisertSykmeldingAnnenFraversArsak(
    val arsak: List<DigitalisertSykmeldingLovfestetFravaersgrunn?>,
    val tekst: String?,
    val beskrivelse: String?,
)

enum class DigitalisertSykmeldingLovfestetFravaersgrunn(val bokstav: Char) {
    GODKJENT_HELSEINSTITUSJON('a'),
    BEHANDLING_FORHINDRER_ARBEID('b'),
    ARBEIDSRETTET_TILTAK('c'),
    MOTTAR_TILSKUDD_GRUNNET_HELSETILSTAND('d'),
    NODVENDIG_KONTROLLUNDENRSOKELSE('e'),
    SMITTEFARE('f'),
    ABORT('g'),
    UFOR_GRUNNET_BARNLOSHET('h'),
    DONOR('i'),
    BEHANDLING_STERILISERING('j');

    companion object {
        /**
         * The grunn whose letter [tekst] starts with when a `)` follows it, e.g. "b) Under
         * behandling" or "b )"; empty otherwise. The field is too small for the whole text of the
         * grunn, so the letter is what tells them apart.
         */
        fun fraTekst(tekst: String): List<DigitalisertSykmeldingLovfestetFravaersgrunn> {
            val trimmed = tekst.trim()
            if (trimmed.length < 2 || !trimmed.substring(1).trimStart().startsWith(')'))
                return emptyList()
            val bokstav = trimmed[0].lowercaseChar()
            return entries.filter { it.bokstav == bokstav }
        }
    }
}

sealed interface DigitalisertSykmeldingAktivitet {
    val fom: LocalDate?
    val tom: LocalDate?

    data class DigitalisertSykmeldingAvventende(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val innspillTilArbeidsgiver: String?,
    ) : DigitalisertSykmeldingAktivitet

    data class DigitalisertSykmeldingGradert(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val grad: Int?,
        val reisetilskudd: Boolean,
    ) : DigitalisertSykmeldingAktivitet

    data class DigitalisertSykmeldingIkkeMulig(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val medisinskArsak: Boolean?,
        val arbeidsrelatertArsak: Boolean?,
        val medisinskArsakGrunn: DigitalisertSykmeldingMedisinskArsakType? = null,
        val medisinskArsakBegrunn: String? = null,
        val arbeidsrelatertArsakGrunn: DigitalisertSykmeldingArbeidsrelatertArsakType? = null,
        val arbeidsrelatertArsakBegrunn: String? = null,
    ) : DigitalisertSykmeldingAktivitet

    data class DigitalisertSykmeldingBehandlingsdager(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val antallBehandlingsdager: Int?,
    ) : DigitalisertSykmeldingAktivitet

    data class DigitalisertSykmeldingReisetilskudd(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
    ) : DigitalisertSykmeldingAktivitet
}

enum class DigitalisertSykmeldingMedisinskArsakType {
    TILSTAND_HINDRER_AKTIVITET,
    AKTIVITET_FORVERRER_TILSTAND,
    AKTIVITET_FORHINDRER_BEDRING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<DigitalisertSykmeldingMedisinskArsakType> {
            val text = tekst.lowercase()
            return listOfNotNull(
                    TILSTAND_HINDRER_AKTIVITET.takeIf { "helsetilstanden hindrer" in text },
                    AKTIVITET_FORVERRER_TILSTAND.takeIf { "aktivitet vil forverre" in text },
                    AKTIVITET_FORHINDRER_BEDRING.takeIf { "aktivitet vil hindre" in text },
                    ANNET.takeIf { "annet" in text.split(NOT_LETTERS) },
                )
                .also { if (it.isEmpty()) logger.warn("could not map medisinsk arsak") }
        }
    }
}

private val NOT_LETTERS = Regex("""[^\p{L}]+""")

enum class DigitalisertSykmeldingArbeidsrelatertArsakType {
    MANGLENDE_TILRETTELEGGING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<DigitalisertSykmeldingArbeidsrelatertArsakType> {
            val text = tekst.lowercase()
            return listOfNotNull(
                    MANGLENDE_TILRETTELEGGING.takeIf { "manglende" in text },
                    ANNET.takeIf { "annet" in text.split(NOT_LETTERS) },
                )
                .also { if (it.isEmpty()) logger.warn("could not map arbeidsrelatert arsak") }
        }
    }
}

data class DigitalisertSykmeldingPrognose(
    val arbeidsforEtterPeriode: Boolean,
    val hensynArbeidsplassen: String?,
)

data class DigitalisertSykmeldingTiltak(
    val tiltakArbeidsplassen: String?,
    val tiltakNav: String?,
    val andreTiltak: String?,
)

data class DigitalisertSykmeldingBistandNav(
    val bistandUmiddelbart: Boolean?,
    val beskrivBistand: String?,
)

data class DigitalisertSykmeldingTilbakedatering(
    val kontaktDato: LocalDate?,
    val begrunnelse: String?,
)

data class DigitalisertSykmeldingBehandler(
    val navn: String?,
    val hpr: String?,
    val telefon: String?,
    val adresse: String?,
    val behandletDato: LocalDate?,
)
