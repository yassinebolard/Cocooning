package fr.agdc.cocooning.core.cycle.domaine

import fr.agdc.cocooning.core.profil.ExpressionsDetresse
import java.time.LocalDate

/**
 * Détresse importante (section 5.5) : l'application montre le 3114 juste après le point du jour.
 * Calculé sur le téléphone seulement, quel que soit le mode du suivi.
 */
object Detresse {

    /** Jours de suite « mal » ou « très mal » qui suffisent. */
    const val JOURS_DE_SUITE = 3

    /**
     * Vrai si la journée [jour] évoque une détresse : humeur « très mal », ou « mal » ou « très
     * mal » ce jour-là et les deux jours d'avant, ou un [texte] libre inquiétant.
     */
    fun declenchee(journees: List<Journee>, jour: LocalDate, texte: String? = null): Boolean {
        if (ExpressionsDetresse.contient(texte)) return true
        val parDate = journees.associateBy { it.date }
        if (parDate[jour]?.humeur == Humeur.TresMal) return true
        return (0 until JOURS_DE_SUITE).all { i ->
            parDate[jour.minusDays(i.toLong())]?.humeur.let { it == Humeur.Mal || it == Humeur.TresMal }
        }
    }

    /** La carte se montre au plus une fois par jour : pas si elle a déjà été vue [aujourdhui]. */
    fun aMontrer(declenchee: Boolean, dejaVueLe: LocalDate?, aujourdhui: LocalDate): Boolean =
        declenchee && dejaVueLe != aujourdhui
}
