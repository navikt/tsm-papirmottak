package no.nav.tsm.core.model

import java.time.LocalDate
import no.nav.tsm.ktor.logger

private val logger = logger()

data class DelvisSykmelding(
    val syketilfelletStartDato: LocalDate?,
    val pasient: DelvisSykmeldingPasient?,
    val arbeidsgiver: DelvisSykmeldingArbeidsgiver?,
    val medisinskVurdering: DelvisSykmeldingMedisinskVurdering?,
    val aktivitet: List<DelvisSykmeldingAktivitet>?,
    val prognose: DelvisSykmeldingPrognose?,
    val tiltak: DelvisSykmeldingTiltak?,
    val bistandNav: DelvisSykmeldingBistandNav?,
    val meldingTilArbeidsgiver: String?,
    val tilbakedatering: DelvisSykmeldingTilbakedatering?,
    val behandler: DelvisSykmeldingBehandler?,
)

data class DelvisSykmeldingPasient(
    val fnr: String?,
    val fornavn: String?,
    val etternavn: String?,
    val navnFastlege: String?,
)

data class DelvisSykmeldingArbeidsgiver(
    val harArbeidsgiver: DelvisSykmeldingHarArbeidsgiver?,
    val navn: String?,
    val yrkesbetegnelse: String?,
    val stillingsprosent: Int?,
)

enum class DelvisSykmeldingHarArbeidsgiver {
    EN_ARBEIDSGIVER,
    FLERE_ARBEIDSGIVERE,
    INGEN_ARBEIDSGIVER,
}

data class DelvisSykmeldingMedisinskVurdering(
    val hovedDiagnose: DelvisSykmeldingDiagnose?,
    val biDiagnoser: List<DelvisSykmeldingDiagnose?>,
    val annenFraversArsak: DelvisSykmeldingAnnenFraversArsak?,
    val svangerskap: Boolean?,
    val yrkesskade: Boolean?,
    val yrkesskadeDato: LocalDate?,
    val skjermetForPasient: Boolean?,
)

data class DelvisSykmeldingDiagnose(
    val diagnose: DelvisSykmeldingDiagnose?,
    val system: String?,
    val tekst: String?,
)

data class DelvisSykmeldingAnnenFraversArsak(
    val arsak: List<DelvisSykmeldingLovfestetFravaersgrunn?>,
    val tekst: String?,
    val beskrivelse: String?,
)

enum class DelvisSykmeldingLovfestetFravaersgrunn(val bokstav: Char) {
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
        fun fraTekst(tekst: String): List<DelvisSykmeldingLovfestetFravaersgrunn> {
            val trimmed = tekst.trim()
            if (trimmed.length < 2 || !trimmed.substring(1).trimStart().startsWith(')'))
                return emptyList()
            val bokstav = trimmed[0].lowercaseChar()
            return entries.filter { it.bokstav == bokstav }
        }
    }
}

sealed interface DelvisSykmeldingAktivitet {
    val fom: LocalDate?
    val tom: LocalDate?

    data class DelvisSykmeldingAvventende(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val innspillTilArbeidsgiver: String?,
    ) : DelvisSykmeldingAktivitet

    data class DelvisSykmeldingGradert(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val grad: Int?,
        val reisetilskudd: Boolean,
    ) : DelvisSykmeldingAktivitet

    data class DelvisSykmeldingIkkeMulig(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val medisinskArsak: Boolean?,
        val arbeidsrelatertArsak: Boolean?,
        val medisinskArsakGrunn: DelvisSykmeldingMedisinskArsakType? = null,
        val medisinskArsakBegrunn: String? = null,
        val arbeidsrelatertArsakGrunn: DelvisSykmeldingArbeidsrelatertArsakType? = null,
        val arbeidsrelatertArsakBegrunn: String? = null,
    ) : DelvisSykmeldingAktivitet

    data class DelvisSykmeldingBehandlingsdager(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
        val antallBehandlingsdager: Int?,
    ) : DelvisSykmeldingAktivitet

    data class DelvisSykmeldingReisetilskudd(
        override val fom: LocalDate?,
        override val tom: LocalDate?,
    ) : DelvisSykmeldingAktivitet
}

enum class DelvisSykmeldingMedisinskArsakType {
    TILSTAND_HINDRER_AKTIVITET,
    AKTIVITET_FORVERRER_TILSTAND,
    AKTIVITET_FORHINDRER_BEDRING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<DelvisSykmeldingMedisinskArsakType> {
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

enum class DelvisSykmeldingArbeidsrelatertArsakType {
    MANGLENDE_TILRETTELEGGING,
    ANNET;

    companion object {
        fun fraTekst(tekst: String): List<DelvisSykmeldingArbeidsrelatertArsakType> {
            val text = tekst.lowercase()
            return listOfNotNull(
                    MANGLENDE_TILRETTELEGGING.takeIf { "manglende" in text },
                    ANNET.takeIf { "annet" in text.split(NOT_LETTERS) },
                )
                .also { if (it.isEmpty()) logger.warn("could not map arbeidsrelatert arsak") }
        }
    }
}

data class DelvisSykmeldingPrognose(
    val arbeidsforEtterPeriode: Boolean,
    val hensynArbeidsplassen: String?,
)

data class DelvisSykmeldingTiltak(
    val tiltakArbeidsplassen: String?,
    val tiltakNav: String?,
    val andreTiltak: String?,
)

data class DelvisSykmeldingBistandNav(val bistandUmiddelbart: Boolean?, val beskrivBistand: String?)

data class DelvisSykmeldingTilbakedatering(val kontaktDato: LocalDate?, val begrunnelse: String?)

data class DelvisSykmeldingBehandler(
    val navn: String?,
    val hpr: String?,
    val telefon: String?,
    val adresse: String?,
    val behandletDato: LocalDate?,
)
