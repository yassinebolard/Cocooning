package fr.agdc.cocooning.feature.configuration

import fr.agdc.cocooning.core.profil.ReglagesCaptures

/** Textes de Réglages > Captures d'écran (ENF-SEC-08). */
object TextesCaptures {
    const val TITRE = "Captures d'écran"
    const val BLOQUER_CYCLE = "Bloquer sur le Cycle"
    const val DETAIL_CYCLE = "Et sur l'accueil, qui montre ta phase"

    val AIDE = listOf(
        "Activé, aucune capture ni vidéo de l'écran n'est possible sur le Cycle et l'accueil.",
        "Sur ces écrans, l'aperçu de Cocooning est aussi masqué dans les applis récentes.",
        "Besoin d'une capture pour l'assistance ? Coupe ce réglage, fais-la, puis réactive-le.",
        "Les messages, eux, ne se capturent jamais.",
    )

    fun resume(reglages: ReglagesCaptures): String = if (reglages.bloquerCycle) "Bloquées sur le Cycle" else "Autorisées"
}
