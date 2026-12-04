package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/**
 * Calendrier du cycle (EF-CYC-09) : règles passées et prévues, fenêtre fertile et jours notés.
 *
 * Les jours passés ne montrent que ce qui a été saisi, plus la fenêtre fertile estimée après coup.
 * Les jours à venir montrent les prévisions, sur [MOIS_PREVUS] mois au plus, et rien quand les
 * règles sont en retard (une prévision dépassée n'est pas prolongée).
 */
object CalendrierCycle {

    const val MOIS_PREVUS = 6L

    /** Durée de la fenêtre fertile avant l'ovulation, ovulation comprise (5 jours + le jour J). */
    const val JOURS_FERTILES_AVANT = 5L

    enum class Regles { Saisies, Prevues }

    /**
     * @param ovulationParSignes l'ovulation de ce jour vient des signes notés, pas du calcul.
     * @param notee madame a rempli le questionnaire ce jour-là.
     */
    data class Marque(
        val regles: Regles? = null,
        val fertile: Boolean = false,
        val ovulation: Boolean = false,
        val ovulationParSignes: Boolean = false,
        val prevue: Boolean = false,
        val notee: Boolean = false,
    )

    fun marques(
        historique: List<CycleSaisi>,
        parametres: ParametresCycle,
        journees: List<Journee>,
        signesOvulation: Boolean,
        aujourdhui: LocalDate,
    ): Map<LocalDate, Marque> {
        val resultat = mutableMapOf<LocalDate, Marque>()
        fun maj(jour: LocalDate, f: (Marque) -> Marque) {
            resultat[jour] = f(resultat[jour] ?: Marque())
        }

        val cycles = historique.filter { !it.debut.isAfter(aujourdhui) }.sortedBy { it.debut }
        val etat = CalculateurCycle.etat(cycles, parametres, aujourdhui)

        cycles.forEachIndexed { i, cycle ->
            val suivant = cycles.getOrNull(i + 1)?.debut
            val enCours = suivant == null
            // Règles saisies (ou estimées quand la fin n'a pas été indiquée).
            val finRegles = when {
                cycle.finRegles != null -> cycle.finRegles
                enCours && etat is EtatCycle.Suivi && etat.reglesEnCours -> aujourdhui
                etat is EtatCycle.Suivi -> cycle.debut.plusDays((etat.dureeReglesHabituelle.jours - 1).toLong())
                else -> cycle.debut
            }
            jours(cycle.debut, minOf(finRegles, aujourdhui, suivant?.minusDays(1) ?: aujourdhui))
                .forEach { j -> maj(j) { it.copy(regles = Regles.Saisies) } }

            // Ovulation : signes notés d'abord, sinon le calcul.
            val parSignes = if (signesOvulation) DetectionOvulation.detecter(journees, cycle.debut, suivant) else null
            val calculee = when {
                suivant != null -> {
                    val longueur = CalculateurCycle.joursEntreInclus(cycle.debut, suivant) - 1
                    if (longueur in CalculateurCycle.CYCLE_PLAUSIBLE) ovulation(cycle.debut, longueur, dureeRegles(cycle, etat)) else null
                }
                etat is EtatCycle.Suivi && etat.joursDeRetard == 0 -> etat.ovulationEstimee
                else -> null
            }
            val ovulation = parSignes?.date ?: calculee
            if (ovulation != null) marquerFenetre(ovulation, parSignes != null, prevue = false, aujourdhui = null, maj = ::maj)
        }

        // Prévisions des cycles à venir.
        if (etat is EtatCycle.Suivi && etat.joursDeRetard == 0) {
            val longueur = etat.dureeCycle.jours.coerceIn(CalculateurCycle.CYCLE_PLAUSIBLE)
            val dureeRegles = etat.dureeReglesHabituelle.jours
            val limite = aujourdhui.plusMonths(MOIS_PREVUS)
            var debut = etat.debut.plusDays(longueur.toLong())
            while (!debut.isAfter(limite)) {
                jours(debut, debut.plusDays((dureeRegles - 1).toLong()))
                    .filter { it.isAfter(aujourdhui) && resultat[it]?.regles == null }
                    .forEach { j -> maj(j) { it.copy(regles = Regles.Prevues, prevue = true) } }
                val ov = ovulation(debut, longueur, dureeRegles)
                marquerFenetre(ov, parSignes = false, prevue = true, aujourdhui = aujourdhui, maj = ::maj)
                debut = debut.plusDays(longueur.toLong())
            }
        }

        journees.filter { it.remplie && !it.date.isAfter(aujourdhui) }
            .forEach { j -> maj(j.date) { it.copy(notee = true) } }
        return resultat
    }

    private fun dureeRegles(cycle: CycleSaisi, etat: EtatCycle): Int =
        cycle.finRegles?.let { CalculateurCycle.joursEntreInclus(cycle.debut, it) }
            ?: (etat as? EtatCycle.Suivi)?.dureeReglesHabituelle?.jours
            ?: ParametresCycle.DUREE_REGLES_PAR_DEFAUT

    private fun ovulation(debut: LocalDate, longueur: Int, dureeRegles: Int): LocalDate =
        debut.plusDays((CalculateurCycle.decouper(longueur, dureeRegles).jourOvulation - 1).toLong())

    /** Fenêtre fertile et ovulation, hors jours de règles. Avec [aujourdhui], seulement les jours suivants. */
    private fun marquerFenetre(
        ovulation: LocalDate,
        parSignes: Boolean,
        prevue: Boolean,
        aujourdhui: LocalDate?,
        maj: (LocalDate, (Marque) -> Marque) -> Unit,
    ) {
        jours(ovulation.minusDays(JOURS_FERTILES_AVANT), ovulation)
            .filter { aujourdhui == null || it.isAfter(aujourdhui) }
            .forEach { j ->
                maj(j) {
                    if (it.regles != null) {
                        it
                    } else {
                        it.copy(
                            fertile = true,
                            ovulation = it.ovulation || j == ovulation,
                            ovulationParSignes = it.ovulationParSignes || (j == ovulation && parSignes),
                            prevue = it.prevue || prevue,
                        )
                    }
                }
            }
    }

    private fun jours(de: LocalDate, a: LocalDate): Sequence<LocalDate> =
        if (a.isBefore(de)) emptySequence() else generateSequence(de) { it.plusDays(1) }.takeWhile { !it.isAfter(a) }
}
