package fr.agdc.cocooning.navigation

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.designsystem.components.DestinationNav
import fr.agdc.cocooning.designsystem.components.destinationsPrincipales
import fr.agdc.cocooning.feature.accueil.AccueilCle
import fr.agdc.cocooning.feature.calendrier.CalendrierCle
import fr.agdc.cocooning.feature.cycle.CycleCle
import fr.agdc.cocooning.feature.notes.NotesCle

/**
 * Configuration de la barre de navigation : les cinq onglets de premier niveau, dans l'ordre du
 * cahier des charges (Accueil, Messages, Cycle, Notes, Calendrier). Libellés et icônes viennent de
 * [destinationsPrincipales] ; ce fichier n'ajoute que la clé de navigation de chaque onglet.
 */
object OngletsPrincipaux {
    /** Clés dans l'ordre des destinations de [destinationsPrincipales]. */
    val cles: List<NavKey> = listOf(AccueilCle, MessagesCle, CycleCle, NotesCle, CalendrierCle)

    /** Onglet de départ, et racine de la pile : le retour depuis un autre onglet y ramène. */
    val depart: NavKey = AccueilCle

    fun destinations(nonLus: Int): List<DestinationNav> =
        destinationsPrincipales(nonLus).also {
            check(it.size == cles.size) { "Chaque destination de la barre doit avoir sa clé." }
        }

    /**
     * Le calendrier est codé (EF-CAL-01 à 05) : son onglet est de retour. Le drapeau reste pour
     * pouvoir le cacher de nouveau d'un geste (choix de Yassine du 30/11 pour un onglet pas prêt).
     */
    const val CALENDRIER_PRET: Boolean = true

    private fun montre(cle: NavKey, avecCycle: Boolean): Boolean = when (cle) {
        CycleCle -> avecCycle
        CalendrierCle -> CALENDRIER_PRET
        else -> true
    }

    /**
     * Onglets montrés à ce téléphone : sans l'onglet Cycle quand il n'y a aucun cycle à suivre
     * ni à voir (EF-ONB-07 et 08, par exemple deux hommes dans l'espace), sans le Calendrier tant
     * que [CALENDRIER_PRET] est faux.
     */
    fun visibles(avecCycle: Boolean): List<NavKey> = cles.filter { montre(it, avecCycle) }

    fun destinations(nonLus: Int, avecCycle: Boolean): List<DestinationNav> =
        destinations(nonLus).filterIndexed { index, _ -> montre(cles[index], avecCycle) }
}
