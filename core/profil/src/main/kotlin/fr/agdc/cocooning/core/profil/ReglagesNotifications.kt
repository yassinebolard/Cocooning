package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable

/*
 * Tous les réglages des notifications de ce téléphone et leurs valeurs par défaut (EF-NTF-04 et
 * 05, EF-ONB-13). Le S.O.S n'y figure pas : il ne se coupe pas ici et la plage « ne pas déranger »
 * ne le touche pas (EF-NTF-07, ADR 0001).
 *
 * Deux réglages vivent ailleurs, pour ne rien avoir en double : les alertes du cycle de la
 * partenaire ([AlertesCycle]) et le rappel « Point du jour » avec son heure (base du cycle).
 * Le son et la vibration appartiennent aux canaux d'Android, un par type.
 */

/* Valeurs par défaut, en minutes depuis minuit. */
private const val HEURE_CYCLE_PAR_DEFAUT = 6 * 60
private const val SILENCE_DEBUT_PAR_DEFAUT = 22 * 60
private const val SILENCE_FIN_PAR_DEFAUT = 7 * 60

/**
 * Notifications que ce téléphone affiche, type par type. Tout est actif par défaut.
 *
 * @param reactions une réaction de l'autre membre à un de mes messages (« Myla a réagi ❤️ »).
 * @param calendrier rappels des évènements du calendrier commun (EF-CAL-02).
 * @param notes une note partagée créée, modifiée ou supprimée par l'autre membre.
 * @param heureCycle heure d'envoi des alertes sur le cycle de la partenaire : une alerte arrivée
 *   avant attend cette heure, une alerte arrivée après part aussitôt.
 * @param ecranVerrouille ce que montrent les notifications sur l'écran verrouillé (EF-NTF-06).
 */
@Serializable
data class ReglagesNotifications(
    val messages: Boolean = true,
    val humeur: Boolean = true,
    val calendrier: Boolean = true,
    val notes: Boolean = true,
    val heureCycle: Int = HEURE_CYCLE_PAR_DEFAUT,
    val silence: PlageSilence = PlageSilence(),
    val ecranVerrouille: EcranVerrouille = EcranVerrouille.Discret,
    val reactions: Boolean = true,
)

/**
 * Ce qu'une notification de Cocooning montre sur l'écran verrouillé (EF-NTF-06). Par défaut,
 * rien de personnel : « Nouveau message », « Rappel »… Le S.O.S n'est pas concerné, son alerte
 * s'affiche toujours en entier (EF-SOS-05).
 *
 * Android peut cacher davantage (réglage « contenu sensible » du téléphone), jamais montrer plus.
 */
@Serializable
enum class EcranVerrouille {
    /** Une phrase neutre, sans prénom ni contenu (défaut). */
    Discret,

    /** La notification entière, comme téléphone déverrouillé. */
    Complet,

    /** Aucune notification de Cocooning sur l'écran verrouillé. */
    Rien,
}

/**
 * La plage « ne pas déranger Cocooning » (EF-NTF-05), coupée par défaut. Pendant la plage, les
 * notifications arrivent sans son, sans vibration et sans bandeau : elles restent dans le volet.
 * Elle ne concerne que Cocooning, pas le « Ne pas déranger » d'Android.
 *
 * @param debut première minute de la plage.
 * @param fin première minute après la plage ; avant [debut], la plage passe minuit. Égale à
 *   [debut], la plage dure toute la journée.
 */
@Serializable
data class PlageSilence(
    val active: Boolean = false,
    val debut: Int = SILENCE_DEBUT_PAR_DEFAUT,
    val fin: Int = SILENCE_FIN_PAR_DEFAUT,
) {
    /** Vrai si une notification affichée à [minute] (depuis minuit) doit rester silencieuse. */
    fun couvre(minute: Int): Boolean = when {
        !active -> false
        debut < fin -> minute >= debut && minute < fin
        debut > fin -> minute >= debut || minute < fin
        else -> true
    }
}

suspend fun MagasinProfils.changerNotifications(transformation: (ReglagesNotifications) -> ReglagesNotifications) =
    modifier { it.copy(notifications = transformation(it.notifications)) }
