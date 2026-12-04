package fr.agdc.cocooning.feature.configuration

import fr.agdc.cocooning.core.profil.EcranVerrouille

/** Les mots de Réglages > Notifications : l'écran reste court, le reste attend derrière « ? ». */
object TextesNotifications {
    const val NE_PAS_DERANGER = "Ne pas déranger"
    const val ECRAN_VERROUILLE = "Écran verrouillé"

    fun libelle(choix: EcranVerrouille): String = when (choix) {
        EcranVerrouille.Discret -> "Discret"
        EcranVerrouille.Complet -> "Tout"
        EcranVerrouille.Rien -> "Rien"
    }

    const val MASQUER_TELEPHONE = "Ton téléphone affiche tout sur l'écran verrouillé."

    val AIDE_MASQUER_TELEPHONE = listOf(
        "Cocooning cache alors lui-même le message. Écran verrouillé, il montre « Nouveau message » ou parfois rien du tout.",
        "Une fois déverrouillé, il reste parfois « Nouveau message » jusqu'à ce que tu l'ouvres.",
        "Active « Masquer le contenu » dans les réglages du téléphone (Notifications sur l'écran verrouillé). Le message s'affiche alors en entier dès le déverrouillage.",
        "Tu peux laisser les autres applis montrer leur contenu, application par application.",
    )

    val AIDE_ECRAN_VERROUILLE = listOf(
        "Discret : « Nouveau message » ou « Rappel », sans prénom ni contenu.",
        "Tout : comme téléphone déverrouillé. Quelqu'un qui prend ton téléphone peut le lire.",
        "Rien : Cocooning n'apparaît pas tant que le téléphone est verrouillé.",
        "Une alerte S.O.S s'affiche toujours en entier.",
    )

    val AIDE = listOf(
        "Une alerte S.O.S ne se coupe pas ici. Sa réception se règle dans Réglages > S.O.S.",
        "Réactions : quand ton partenaire réagit à un de tes messages.",
        "Alertes du cycle : avant l'heure d'envoi, elles attendent. Après, elles arrivent aussitôt.",
        "« Son et vibration » ouvre Android, qui les règle type par type.",
    )

    val AIDE_SILENCE = listOf(
        "Pendant la plage, Cocooning ne sonne pas, ne vibre pas et n'affiche pas de bandeau.",
        "Les notifications t'attendent dans le volet. Un rappel du calendrier aussi : il ne te réveillera pas.",
        "Le S.O.S sonne quand même.",
        "Le « Ne pas déranger » du téléphone ne change pas.",
    )
}
