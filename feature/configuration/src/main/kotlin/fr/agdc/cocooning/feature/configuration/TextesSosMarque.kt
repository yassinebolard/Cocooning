package fr.agdc.cocooning.feature.configuration

/** Les mots des réglages du fabricant dans l'assistant S.O.S. */
object TextesSosMarque {
    fun titre(marque: MarqueTelephone): String =
        if (marque.famille == FamilleTelephone.Autre) "Ne pas déranger" else "Réglages ${marque.nom}"

    val AIDE = listOf(
        "Ton téléphone ne dit pas à Cocooning si ces réglages sont faits.",
        "Ouvre chaque réglage, fais-le, puis active « Fait ».",
        "Une alerte d'essai confirme que tout sonne.",
    )
}
