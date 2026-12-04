package fr.agdc.cocooning.feature.parcours.introduction

/** Ce que le pictogramme d'une page fait pendant qu'elle est à l'écran. */
internal enum class AnimationPictogramme {
    /** Trois points qui sautillent sous la bulle, comme quelqu'un qui écrit. */
    Ecriture,
    /** Un anneau qui se remplit autour, comme le cycle. */
    Anneau,
    /** Des ondes qui partent du centre, comme une alerte. */
    Ondes,
    /** Le pictogramme se balance doucement. */
    Balancement,
    /** Le cœur de Cocooning bat. */
    Battement,
}

/** Ce que présente une carte, et donc son pictogramme. */
internal enum class Sujet { Messages, Cycle, Sos, Notes, Calendrier, Couple }

/** Une carte de la visite : un pictogramme, un titre court, une ligne. */
internal data class PageIntroduction(
    val sujet: Sujet,
    val titre: String,
    val ligne: String,
    val animation: AnimationPictogramme,
)

/**
 * Les cartes de la visite, dans l'ordre. Libellés courts (règle UX du 30/11) : un titre de quelques
 * mots et une seule ligne, lisibles à 200 %.
 */
internal object PagesIntroduction {
    val toutes: List<PageIntroduction> = listOf(
        PageIntroduction(Sujet.Messages, "Messages", "Texte, vocal, photo et vidéo. Chiffrés, rien que pour vous deux.", AnimationPictogramme.Ecriture),
        PageIntroduction(Sujet.Cycle, "Cycle", "Ses phases, partagées comme elle le choisit.", AnimationPictogramme.Anneau),
        PageIntroduction(Sujet.Sos, "S.O.S", "Un appui long et ton partenaire est alerté, avec ta position.", AnimationPictogramme.Ondes),
        PageIntroduction(Sujet.Notes, "Notes", "Listes, dessins, photos et vocaux, à deux.", AnimationPictogramme.Balancement),
        PageIntroduction(Sujet.Calendrier, "Calendrier", "Vos rendez-vous, sur vos deux téléphones.", AnimationPictogramme.Balancement),
        PageIntroduction(Sujet.Couple, "Rien que vous deux", "Vos données restent chez vous.", AnimationPictogramme.Battement),
    )
}

/**
 * Les temps de l'ouverture, en millisecondes : le cœur se trace en miroir, bat, une goutte tombe,
 * l'onde dévoile le nom, puis une courte pause avant la visite. Mouvement réduit : rien ne bouge,
 * l'icône et le nom s'affichent tout de suite et restent [PAUSE_REDUITE] avant la visite.
 */
internal object ChronologieOuverture {
    const val TRACE = 900
    const val BATTEMENT = 380
    const val CHUTE = 420
    const val ONDE = 800
    const val PAUSE = 900
    const val PAUSE_REDUITE = 1200

    fun totale(animationsCoupees: Boolean): Int =
        if (animationsCoupees) PAUSE_REDUITE else TRACE + BATTEMENT + CHUTE + ONDE + PAUSE
}
