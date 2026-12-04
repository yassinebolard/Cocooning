package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/**
 * Mode « projet bébé » (EF-CYC-15), activé par madame seulement : la fenêtre fertile et les jours
 * les plus favorables passent au premier plan. Ce sont des estimations ; rien ne promet une
 * grossesse.
 *
 * Fenêtre fertile : environ 6 jours finissant à l'ovulation ; les chances sont les plus hautes
 * les deux jours avant l'ovulation et le jour même (Wilcox et al. 2000, cahier section 5.1).
 */
object ProjetBebe {
    /** Jours favorables : l'ovulation estimée et les [AVANT_OVULATION] jours qui la précèdent. */
    const val AVANT_OVULATION = 2L

    data class Jours(val fenetre: ClosedRange<LocalDate>, val favorables: ClosedRange<LocalDate>)

    /**
     * Fenêtre du cycle en cours, ou du suivant si elle est déjà passée. Nulle sans suivi, en
     * pause ou en retard de règles (la date d'ovulation n'a alors plus de sens).
     */
    fun jours(etat: EtatCycle, aujourdhui: LocalDate): Jours? {
        val suivi = etat as? EtatCycle.Suivi ?: return null
        if (suivi.joursDeRetard > 0) return null
        val decalage = if (aujourdhui.isAfter(suivi.ovulationEstimee)) suivi.dureeCycle.jours.coerceIn(CalculateurCycle.CYCLE_PLAUSIBLE).toLong() else 0L
        val ovulation = suivi.ovulationEstimee.plusDays(decalage)
        val fenetre = suivi.fenetreFertile.start.plusDays(decalage)..ovulation
        return Jours(fenetre = fenetre, favorables = ovulation.minusDays(AVANT_OVULATION)..ovulation)
    }
}
