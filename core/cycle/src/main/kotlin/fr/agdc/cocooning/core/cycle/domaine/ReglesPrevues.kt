package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Prochaines règles prévues, jour par jour, pour le calendrier (EF-CAL-06). La date retenue est
 * le milieu de la fourchette de [CalculateurCycle] ; la durée, celle des règles habituelles.
 */
object ReglesPrevues {

    /** Nombre de règles à venir montrées dans le calendrier. */
    const val NOMBRE = 3

    /**
     * Les [nombre] prochaines règles prévues qui ne sont pas déjà finies le jour [aujourdhui].
     * Vide sans suivi. Les règles en cours ne sont pas prévues : elles sont déjà saisies.
     */
    fun periodes(etat: EtatCycle, aujourdhui: LocalDate, nombre: Int = NOMBRE): List<ClosedRange<LocalDate>> {
        if (etat !is EtatCycle.Suivi) return emptyList()
        val fourchette = etat.prochainesRegles
        val milieu = fourchette.start.plusDays(ChronoUnit.DAYS.between(fourchette.start, fourchette.endInclusive) / 2)
        val longueur = ChronoUnit.DAYS.between(etat.debut, milieu).coerceIn(
            CalculateurCycle.CYCLE_PLAUSIBLE.first.toLong(),
            CalculateurCycle.CYCLE_PLAUSIBLE.last.toLong(),
        )
        val duree = etat.dureeReglesHabituelle.jours.coerceIn(CalculateurCycle.REGLES_PLAUSIBLES).toLong()
        return (0 until nombre).map { k ->
            val debut = milieu.plusDays(k * longueur)
            debut..debut.plusDays(duree - 1)
        }.filter { !it.endInclusive.isBefore(aujourdhui) }
    }
}
