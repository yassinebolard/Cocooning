package fr.agdc.cocooning.core.agenda.domaine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Dépliage des répétitions (EF-CAL-01 et 02). Mêmes règles que la RRULE envoyée à l'agenda du
 * téléphone : un évènement mensuel du 31 saute les mois sans 31, un annuel du 29 février les
 * années non bissextiles. Les répétitions se calculent dans le fuseau de l'auteur.
 */
object Occurrences {
    /** Garde-fou : jamais plus d'occurrences que cela pour un évènement dans une fenêtre. */
    private const val MAX = 1_000

    /** Occurrences de [evenement] qui touchent la fenêtre [[de], [a][ (heures locales de [zone]). */
    fun entre(evenement: Evenement, de: LocalDateTime, a: LocalDateTime, zone: ZoneId): List<Occurrence> {
        val horaire = evenement.horaire
        val resultat = mutableListOf<Occurrence>()
        if (horaire.journee) {
            val premier = horaire.premierJour
            val jours = ChronoUnit.DAYS.between(premier, horaire.dernierJour).coerceAtLeast(0)
            for (debut in departs(premier, evenement.frequence, de.toLocalDate().minusDays(jours))) {
                val occDebut = debut.atStartOfDay()
                if (occDebut >= a) break
                val occFin = debut.plusDays(jours + 1).atStartOfDay()
                if (occFin > de) resultat += occurrence(evenement, debut, occDebut, occFin)
                if (resultat.size >= MAX) break
            }
        } else {
            val fuseau = ZoneId.of(horaire.fuseau)
            val debutAuteur = LocalDateTime.parse(horaire.debut)
            val duree = Duration.between(debutAuteur, LocalDateTime.parse(horaire.fin)).coerceAtLeast(Duration.ZERO)
            // Premier départ utile : un jour avant la fenêtre, à cause des fuseaux et des durées.
            val plancher = de.atZone(zone).withZoneSameInstant(fuseau).toLocalDate().minusDays(duree.toDays() + 1)
            for (jour in departs(debutAuteur.toLocalDate(), evenement.frequence, plancher)) {
                val depart = ZonedDateTime.of(jour, debutAuteur.toLocalTime(), fuseau)
                val occDebut = depart.withZoneSameInstant(zone).toLocalDateTime()
                if (occDebut >= a) break
                val occFin = depart.plus(duree).withZoneSameInstant(zone).toLocalDateTime()
                if (occFin > de || (duree.isZero && occDebut >= de)) resultat += occurrence(evenement, jour, occDebut, occFin)
                if (resultat.size >= MAX) break
            }
        }
        return resultat
    }

    /** Toutes les occurrences de [evenements] dans la fenêtre, triées par début. */
    fun entre(evenements: List<Evenement>, de: LocalDateTime, a: LocalDateTime, zone: ZoneId): List<Occurrence> =
        evenements.flatMap { entre(it, de, a, zone) }.sortedWith(ordre)

    /** Journées d'abord, puis par heure de début, puis par titre. */
    val ordre: Comparator<Occurrence> = compareBy<Occurrence> { it.debut.toLocalDate() }
        .thenBy { !it.journee }
        .thenBy { it.debut }
        .thenBy { it.titre.lowercase() }

    /**
     * Jours de départ de la répétition, à partir du premier qui peut toucher [plancher] (pour ne
     * pas parcourir des années d'occurrences passées). Sans répétition, le seul jour de départ.
     */
    private fun departs(premier: LocalDate, frequence: Frequence, plancher: LocalDate): Sequence<LocalDate> {
        val unite = when (frequence) {
            Frequence.Aucune -> return sequenceOf(premier)
            Frequence.Quotidienne -> ChronoUnit.DAYS
            Frequence.Hebdomadaire -> ChronoUnit.WEEKS
            Frequence.Mensuelle -> ChronoUnit.MONTHS
            Frequence.Annuelle -> ChronoUnit.YEARS
        }
        val saut = if (plancher > premier) (unite.between(premier, plancher) - 1).coerceAtLeast(0) else 0
        return generateSequence(saut) { it + 1 }
            .map { n -> n to premier.plus(n, unite) }
            // Le 31 ou le 29 février : le mois ou l'année qui n'a pas ce jour est sauté, comme en RRULE.
            .filter { (_, jour) -> jour.dayOfMonth == premier.dayOfMonth || unite == ChronoUnit.DAYS || unite == ChronoUnit.WEEKS }
            .map { it.second }
            .take(MAX * 4)
    }

    private fun occurrence(evenement: Evenement, jourDepart: LocalDate, debut: LocalDateTime, fin: LocalDateTime) = Occurrence(
        cle = "${evenement.id}@$jourDepart",
        idEvenement = evenement.id,
        titre = evenement.titre,
        lieu = evenement.lieu,
        debut = debut,
        fin = fin,
        journee = evenement.horaire.journee,
        couleur = evenement.couleur.argb,
        participants = evenement.participants,
        prive = evenement.prive,
    )
}

/** Un rappel à notifier : l'occurrence et l'instant où le rappel sonne. */
data class RappelPrevu(val quand: Instant, val occurrence: Occurrence, val minutes: Int)

/**
 * Rappels (EF-CAL-02). Un rappel sonne seulement chez les membres concernés (choix 3A proposé le
 * 30/11/2026). Pour une journée entière, le délai se compte depuis 9 h le premier jour.
 */
object Rappels {
    val HEURE_JOURNEE: LocalTime = LocalTime.of(9, 0)

    /** Rappels de [membre] qui sonnent dans ]apres, jusqua], dans l'ordre. */
    fun entre(evenements: List<Evenement>, membre: String, apres: Instant, jusqua: Instant, zone: ZoneId): List<RappelPrevu> {
        val avecRappel = evenements.filter { it.rappelMinutes != null && Participants.concerne(it.participants, membre) }
        if (avecRappel.isEmpty()) return emptyList()
        val maxDelai = avecRappel.maxOf { it.rappelMinutes!! }.toLong()
        val de = LocalDateTime.ofInstant(apres, zone)
        val a = LocalDateTime.ofInstant(jusqua, zone).plusMinutes(maxDelai).plusDays(1)
        return avecRappel.flatMap { evenement ->
            Occurrences.entre(evenement, de, a, zone).mapNotNull { occ ->
                val minutes = evenement.rappelMinutes!!
                val reference = if (occ.journee) occ.debut.toLocalDate().atTime(HEURE_JOURNEE) else occ.debut
                val quand = reference.minusMinutes(minutes.toLong()).atZone(zone).toInstant()
                RappelPrevu(quand, occ, minutes).takeIf { quand > apres && quand <= jusqua }
            }
        }.sortedBy { it.quand }
    }
}
