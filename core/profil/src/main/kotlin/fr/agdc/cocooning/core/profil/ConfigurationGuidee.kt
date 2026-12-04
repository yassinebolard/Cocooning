package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable

/*
 * Configuration guidée après le parcours du premier lancement (EF-ONB-11 à 18) : un réglage par
 * écran, des valeurs par défaut déjà choisies, et la reprise là où on s'est arrêté.
 */

/** Étapes de la configuration, dans l'ordre. Le nom est enregistré : ne pas renommer. */
enum class EtapeConfiguration {
    Notifications,

    /** Ce que madame partage de son cycle (EF-CYC-12). */
    PartageCycle,

    /** Ce que monsieur veut recevoir du cycle de sa partenaire (EF-NTF-01 et 03). */
    AlertesCycle,

    /** Vérifications du téléphone pour que le S.O.S sonne (EF-ONB-16). */
    Sos,

    /** Verrou de l'appli par code ou empreinte (EF-CPT-07), passable. */
    Verrou,

    /** Seulement si elle n'a pas été faite dans le parcours. */
    Sauvegarde,
}

/**
 * Où en est la configuration guidée.
 *
 * @param faites étapes validées par « Continuer », par nom.
 * @param ouverte l'assistant est à l'écran : une appli fermée à ce moment le rouvre à [etape].
 * @param etape dernière étape affichée, par nom ; nulle pour le récapitulatif.
 * @param terminee le récapitulatif a été validé : la carte de l'accueil disparaît.
 */
@Serializable
data class EtatConfiguration(
    val faites: Set<String> = emptySet(),
    val ouverte: Boolean = false,
    val etape: String? = null,
    val terminee: Boolean = false,
)

object EtapesConfiguration {
    /**
     * Les étapes qui concernent ce téléphone (EF-ONB-12), sans le récapitulatif. Même règle que
     * l'onglet Cycle (EF-ONB-07 et 08) : le partage pour une femme, les alertes pour un homme dont
     * l'espace compte une femme, rien sur le cycle sinon.
     *
     * @param sauvegardeFaite une sauvegarde existe déjà : l'étape n'est pas proposée.
     */
    fun pour(moi: Profil?, autres: Map<String, Profil>, sauvegardeFaite: Boolean): List<EtapeConfiguration> = buildList {
        add(EtapeConfiguration.Notifications)
        when (EcransCycle.mode(moi, autres)) {
            ModeCycle.SuiviPersonnel -> add(EtapeConfiguration.PartageCycle)
            is ModeCycle.ResumesPartages -> add(EtapeConfiguration.AlertesCycle)
            ModeCycle.Aucun -> Unit
        }
        add(EtapeConfiguration.Sos)
        add(EtapeConfiguration.Verrou)
        if (!sauvegardeFaite) add(EtapeConfiguration.Sauvegarde)
    }

    /** Étapes pas encore validées, dans l'ordre. */
    fun restantes(etapes: List<EtapeConfiguration>, etat: EtatConfiguration?): List<EtapeConfiguration> =
        etapes.filter { it.name !in etat?.faites.orEmpty() }

    /**
     * La carte « Terminer la configuration » de l'accueil est due (EF-ONB-17). Aussi sur un
     * téléphone installé avant la configuration guidée ([etat] nul), qui ne l'a jamais vue.
     */
    fun carteDue(etat: EtatConfiguration?): Boolean = etat?.terminee != true && etat?.ouverte != true
}

/** La configuration guidée a été ouverte, ou fermée par « Plus tard » ([ouverte] faux). */
suspend fun MagasinProfils.modifierConfiguration(transformation: (EtatConfiguration) -> EtatConfiguration) = modifier {
    it.copy(configuration = transformation(it.configuration ?: EtatConfiguration()))
}
