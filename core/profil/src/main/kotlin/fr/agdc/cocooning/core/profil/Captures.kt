package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable

/*
 * Blocage des captures d'écran (ENF-SEC-08) : pas de capture, d'enregistrement d'écran ni
 * d'aperçu dans les applis récentes sur les écrans qui montrent des données du cycle.
 */

/**
 * Réglage de ce téléphone (Réglages > Captures d'écran).
 *
 * @param bloquerCycle actif par défaut : le choix le plus protecteur.
 */
@Serializable
data class ReglagesCaptures(val bloquerCycle: Boolean = true)

object ProtectionCaptures {
    /**
     * Vrai si les écrans du cycle (onglet, correction, réglages du cycle et carte de l'accueil)
     * bloquent les captures sur ce téléphone.
     *
     * Chez un homme, ce sont les données de sa partenaire : toujours bloquées, sans réglage.
     */
    fun cycleProtege(mode: ModeCycle, reglages: ReglagesCaptures): Boolean = when (mode) {
        ModeCycle.SuiviPersonnel -> reglages.bloquerCycle
        is ModeCycle.ResumesPartages -> true
        ModeCycle.Aucun -> false
    }

    /** Le réglage n'apparaît que chez celle qui suit son propre cycle. */
    fun reglageVisible(mode: ModeCycle): Boolean = mode == ModeCycle.SuiviPersonnel
}

suspend fun MagasinProfils.changerCaptures(reglages: ReglagesCaptures) = modifier { it.copy(captures = reglages) }
