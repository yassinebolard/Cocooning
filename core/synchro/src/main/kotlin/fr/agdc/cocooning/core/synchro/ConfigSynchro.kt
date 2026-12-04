package fr.agdc.cocooning.core.synchro

import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.reseau.RapportSynchro
import fr.agdc.cocooning.core.reseau.ReactionRecue
import fr.agdc.cocooning.protocole.api.ReveilApi

/**
 * Identifiants Firebase de l'appli (console Firebase, Paramètres du projet, appli Android). Ils
 * viennent de `config/cocooning.properties` ; vides tant que le projet Firebase n'existe pas,
 * et la voie FCM reste alors inactive.
 */
data class OptionsFirebase(
    val cleApi: String = "",
    val idAppli: String = "",
    val idProjet: String = "",
    val idExpediteur: String = "",
) {
    val complet: Boolean get() = listOf(cleApi, idAppli, idProjet, idExpediteur).all(String::isNotBlank)
}

/**
 * Réglages de la synchronisation (ENF-CONF-01), lus par l'appli dans `config/cocooning.properties`.
 *
 * @param adresseNtfy serveur ntfy écouté par un téléphone sans Google, sans barre finale. Doit être
 *   celui que le serveur Cocooning appelle (`reveil.ntfy.url`). Vide : pas de voie ntfy.
 */
data class ConfigSynchro(
    val adresseServeur: String,
    val adresseNtfy: String = "",
    val firebase: OptionsFirebase = OptionsFirebase(),
)

/** Ce que la synchronisation demande à la messagerie, sans rien savoir de Signal ni des écrans. */
interface SourceSynchro {
    /** Vrai quand ce téléphone a un espace et sa clé d'appareil (pas avant l'inscription). */
    suspend fun inscrit(): Boolean
    suspend fun synchroniser(): RapportSynchro
    suspend fun enregistrerReveil(reveil: ReveilApi)

    /** Jeton d'accès pour la WebSocket. */
    suspend fun jeton(): String

    /** Faux si les messages sont coupés dans Réglages > Notifications (EF-NTF-04). */
    suspend fun notifierMessages(): Boolean = true

    /** Vrai pendant la plage « ne pas déranger Cocooning » (EF-NTF-05). */
    suspend fun silencieux(): Boolean = false

    /** Ce que la notification montre sur l'écran verrouillé (EF-NTF-06). */
    suspend fun ecranVerrouille(): EcranVerrouille = EcranVerrouille.Discret

    /** Qui écrit et ce qu'il a écrit, pour la notification ; nul si on ne sait pas encore. */
    suspend fun apercuMessages(): ApercuMessages? = null

    /** Faux si les réactions sont coupées dans Réglages > Notifications. */
    suspend fun notifierReactions(): Boolean = true

    /**
     * Qui a réagi (prénom, couleur, photo) et ce qu'il a touché (une ligne : mon message) ; nul si
     * le membre est encore inconnu.
     */
    suspend fun apercuReaction(reaction: ReactionRecue): ApercuMessages? = null
}

/**
 * Contenu de la notification des messages, construit sur le téléphone après déchiffrement
 * (jamais transporté par FCM, ENF-SEC-07). Téléphone déverrouillé : prénom, photo et aperçu ;
 * écran verrouillé : par défaut, seulement « Nouveau message » (EF-NTF-06, choix de Yassine du
 * 01/12/2026), réglable dans Réglages > Notifications.
 *
 * @param couleur ARGB du fond de l'initiale, quand il n'y a pas de photo.
 * @param photo JPEG de la photo de profil, nul sans photo.
 * @param messages les derniers messages non lus, du plus ancien au plus récent.
 */
class ApercuMessages(
    val membre: String,
    val prenom: String,
    val couleur: Int,
    val photo: ByteArray?,
    val messages: List<LigneApercu>,
)

class LigneApercu(val texte: String, val le: Long)

/** L'objet Application de l'appli : il donne accès à la synchronisation aux services Android. */
interface HoteSynchro {
    val synchronisation: Synchronisation
}
