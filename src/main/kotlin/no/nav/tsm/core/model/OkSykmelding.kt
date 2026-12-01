package no.nav.tsm.core.model

import java.time.LocalDate
import no.nav.tsm.ktor.logger

private val logger = logger()

data class OkSykmelding(
    val syketilfelletStartDato: LocalDate,
    val pasient: OkSykmeldingPasient,
    val arbeidsgiver: OkSykmeldingArbeidsgiver,
    val medisinskVurdering: OkSykmeldingMedisinskVurdering,
    val aktivitet: List<OkSykmeldingAktivitet>,
    val prognose: OkSykmeldingPrognose,
    val tiltak: OkSykmeldingTiltak,
    val bistandNav: OkSykmeldingBistandNav,
    val meldingTilArbeidsgiver: String?,
    val tilbakedatering: OkSykmeldingTilbakedatering,
    val behandler: OkSykmeldingBehandler,
)

data class OkSykmeldingPasient(
    val fnr: String,
    val fornavn: String,
    val etternavn: String,
    val navnFastlege: String?,
)

data class OkSykmeldingArbeidsgiver(
    val harArbeidsgiver: OkSykmeldingHarArbeidsgiver?,
    val navn: String?,
    val yrkesbetegnelse: String?,
    val stillingsprosent: Int?,
)

enum class OkSykmeldingHarArbeidsgiver {
    EN_ARBEIDSGIVER,
    FLERE_ARBEIDSGIVERE,
    INGEN_ARBEIDSGIVER,
}

data class OkSykmeldingMedisinskVurdering(
    val hovedDiagnose: OkSykmeldingDiagnose?,
    val biDiagnoser: List<OkSykmeldingDiagnose>,
    val annenFraversArsak: OkSykmeldingAnnenFraversArsak?,
    val svangerskap: Boolean,
    val yrkesskade: Boolean,
    val yrkesskadeDato: LocalDate?,
    val skjermetForPasient: Boolean,
)

data class OkSykmeldingDiagnose(
    val diagnose: OkSykmeldingDiagnose?,
    val system: String?,
    val tekst: String?,
)

data class OkSykmeldingAnnenFraversArsak(
    val arsak: List<OkSykmeldingLovfestetFravaersgrunn>,
    val tekst: String?,
    val beskrivelse: String?,
)

enum class OkSykmeldingLovfestetFravaersgrunn(val bokstav: Char) {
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
        fun fraTekst(tekst: String): List<OkSykmeldingLovfestetFravaersgrunn> {
            val trimmed = tekst.trim()
            if (trimmed.length < 2 || !trimmed.substring(1).trimStart().startsWith(')'))
                return emptyList()
            val bokstav = trimmed[0].lowercaseChar()
            return entries.filter { it.bokstav == bokstav }
        }
    }
}

sealed interface OkSykmeldingAktivitet {
    val fom: LocalDate?
    val tom: LocalDate?

    data class OkSykmeldingAvventende(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val innspillTilArbeidsgiver: String?,
    ) : OkSykmeldingAktivitet

    data class OkSykmeldingGradert(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val grad: Int?,
        val reisetilskudd: Boolean,
    ) : OkSykmeldingAktivitet

    data class OkSykmeldingIkkeMulig(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val medisinskArsak: Boolean,
        val arbeidsrelatertArsak: Boolean,
        val medisinskArsakGrunn: OkSykmeldingMedisinskArsakType? = null,
        val medisinskArsakBegrunn: String? = null,
        val arbeidsrelatertArsakGrunn: OkSykmeldingArbeidsrelatertArsakType? = null,
        val arbeidsrelatertArsakBegrunn: String? = null,
    ) : OkSykmeldingAktivitet

    data class OkSykmeldingBehandlingsdager(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val antallBehandlingsdager: Int?,
    ) : OkSykmeldingAktivitet

    data class OkSykmeldingReisetilskudd(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
    ) : OkSykmeldingAktivitet
}

enum class OkSykmeldingMedisinskArsakType {
    TILSTAND_HINDRER_AKTIVITET,
    AKTIVITET_FORVERRER_TILSTAND,
    AKTIVITET_FORHINDRER_BEDRING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<OkSykmeldingMedisinskArsakType> {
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

enum class OkSykmeldingArbeidsrelatertArsakType {
    MANGLENDE_TILRETTELEGGING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<OkSykmeldingArbeidsrelatertArsakType> {
            val text = tekst.lowercase()
            return listOfNotNull(
                    MANGLENDE_TILRETTELEGGING.takeIf { "manglende" in text },
                    ANNET.takeIf { "annet" in text.split(NOT_LETTERS) },
                )
                .also { if (it.isEmpty()) logger.warn("could not map arbeidsrelatert arsak") }
        }
    }
}

data class OkSykmeldingPrognose(
    val arbeidsforEtterPeriode: Boolean,
    val hensynArbeidsplassen: String?,
)

data class OkSykmeldingTiltak(
    val tiltakArbeidsplassen: String?,
    val tiltakNav: String?,
    val andreTiltak: String?,
)

data class OkSykmeldingBistandNav(val bistandUmiddelbart: Boolean, val beskrivBistand: String?)

data class OkSykmeldingTilbakedatering(val kontaktDato: LocalDate?, val begrunnelse: String?)

data class OkSykmeldingBehandler(
    val navn: String?,
    val hpr: String?,
    val telefon: String?,
    val adresse: String?,
    val behandletDato: LocalDate?,
)
