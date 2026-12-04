package fr.agdc.cocooning.feature.sos.domaine

/**
 * Tuile Réglages rapides et widget S.O.S (EF-SOS-01). Ni l'une ni l'autre n'envoie quoi que ce soit :
 * un toucher ouvre l'écran du bouton à maintenir, avec le même geste que dans l'appli (3 s puis 5 s
 * annulables, EF-SOS-02). Ces règles disent quoi ouvrir et quoi afficher.
 */
object RaccourcisSos {
    /** Ce qu'ouvre un toucher sur la tuile ou le widget. */
    enum class Ouverture {
        /** Le bouton S.O.S à maintenir, comme sur l'accueil. */
        BoutonAMaintenir,

        /** Une alerte montrée est déjà partie : son écran de suivi, sans rien renvoyer. */
        SuiviAlerte,
    }

    /**
     * Une alerte cachée par « Arrêter » ne se trahit pas (cahier 6.8) : le bouton normal reste, et
     * le maintenir la remontre, comme sur l'accueil.
     */
    fun ouverture(etat: EtatSos): Ouverture =
        if (etat.emissionVisible) Ouverture.SuiviAlerte else Ouverture.BoutonAMaintenir

    /** Texte sous « S.O.S » dans la tuile, et si elle s'affiche allumée. */
    data class Tuile(val sousTitre: String, val allumee: Boolean)

    fun tuile(etat: EtatSos): Tuile = when (ouverture(etat)) {
        Ouverture.SuiviAlerte -> Tuile(if (etat.emise?.test == true) "Essai en cours" else "Alerte en cours", allumee = true)
        Ouverture.BoutonAMaintenir -> Tuile("Maintenir 3 s", allumee = false)
    }

    /** Phrase au-dessus du bouton, sur l'écran ouvert par la tuile ou le widget. */
    fun consigne(partenaire: String): String = "Maintiens le bouton 3 secondes pour alerter $partenaire. " +
        "Tu auras encore 5 secondes pour annuler."
}
