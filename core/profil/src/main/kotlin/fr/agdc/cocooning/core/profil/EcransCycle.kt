package fr.agdc.cocooning.core.profil

/** Ce que l'onglet Cycle montre à ce téléphone (EF-ONB-07 et 08). */
sealed interface ModeCycle {
    /** Une femme suit son propre cycle, seule à voir ses données. */
    data object SuiviPersonnel : ModeCycle

    /**
     * Un homme voit le résumé que chacune de ses partenaires lui partage (EF-CYC-12).
     *
     * @param partenaires identifiants des membres de sexe femme, avec leur prénom.
     */
    data class ResumesPartages(val partenaires: Map<String, String>) : ModeCycle

    /** Aucun cycle à suivre ni à voir : pas d'onglet Cycle. */
    data object Aucun : ModeCycle
}

/**
 * Les écrans se construisent à partir de la liste des membres, pas d'un couple fixe : la même
 * règle vaut pour un espace de deux (V1) ou de plus (V2 famille).
 */
object EcransCycle {
    /**
     * @param moi profil de ce téléphone ; nul pendant le premier lancement.
     * @param autres profils déjà reçus des autres membres, par identifiant.
     */
    fun mode(moi: Profil?, autres: Map<String, Profil>): ModeCycle = when (moi?.sexe) {
        Sexe.Femme -> ModeCycle.SuiviPersonnel
        Sexe.Homme -> {
            val femmes = autres.filterValues { it.sexe == Sexe.Femme }.mapValues { it.value.prenom }
            if (femmes.isEmpty()) ModeCycle.Aucun else ModeCycle.ResumesPartages(femmes)
        }
        null -> ModeCycle.Aucun
    }

    fun ongletVisible(mode: ModeCycle): Boolean = mode != ModeCycle.Aucun
}
