package fr.agdc.cocooning.protocole.api

import fr.agdc.cocooning.protocole.Octets
import kotlinx.serialization.Serializable

/*
 * Requêtes et réponses JSON du serveur Cocooning, version 1 (préfixe /v1). Le serveur ne lit
 * jamais un contenu : messages, médias et clés privées n'y passent que chiffrés ou pas du tout.
 * Les heures sont en millisecondes depuis le 1er janvier 1970 (UTC). Voir docs/adr/0004.
 */

object CheminsApi {
    const val ESPACES = "/v1/espaces"
    const val REJOINDRE = "/v1/espaces/rejoindre"
    const val INVITATIONS = "/v1/espaces/invitations"
    const val ESPACE = "/v1/espace"
    const val REMPLACER_APPAREIL = "/v1/appareils/remplacer"
    const val REVEIL = "/v1/appareils/moi/reveil"
    const val DEFI = "/v1/auth/defi"
    const val JETON = "/v1/auth/jeton"
    const val CLES = "/v1/cles"
    const val ETAT_CLES = "/v1/cles/etat"
    fun clesMembre(membre: String) = "/v1/membres/$membre/cles"
    const val MESSAGES = "/v1/messages"
    const val ACQUITTER = "/v1/messages/acquitter"
    const val MEDIAS = "/v1/medias"
    fun media(id: String) = "/v1/medias/$id"
    fun morceau(id: String, numero: Int) = "/v1/medias/$id/morceaux/$numero"
    fun terminerMedia(id: String) = "/v1/medias/$id/terminer"
    fun mediaRecu(id: String) = "/v1/medias/$id/recu"
    const val GIFS = "/v1/gifs"
    const val FICHIER_GIF = "/v1/gifs/fichier"
    const val TEMPS_REEL = "/v1/temps-reel"
    const val NOTES = "/v1/notes"
    fun note(id: String) = "/v1/notes/$id"

    /** Notes au format 2 et dossiers (ADR 0006) : mêmes formes que [NOTES], table à part. */
    const val NOTES2 = "/v1/notes2"
    fun note2(id: String) = "/v1/notes2/$id"

    /** Calendrier partagé (EF-CAL-05) : mêmes formes que les notes ([ReleveNotes], [DepotNote]). */
    const val AGENDA = "/v1/agenda"
    fun evenement(id: String) = "/v1/agenda/$id"

    /**
     * Sauvegarde quotidienne chiffrée (EF-CPT-08) : `PUT` du fichier par un appareil inscrit, avec
     * l'en-tête [EN_TETE_LOCALISATEUR] ; relue sans compte par [RECUPERER_SAUVEGARDE].
     */
    const val SAUVEGARDE = "/v1/sauvegarde"
    const val RECUPERER_SAUVEGARDE = "/v1/sauvegarde/recuperer"
    const val EN_TETE_LOCALISATEUR = "Cocooning-Localisateur"

    /** Transfert direct par QR code (EF-CPT-09) : dépôt par l'ancien téléphone, retrait par le nouveau. */
    const val TRANSFERTS = "/v1/transferts"
    fun transfert(id: String) = "/v1/transferts/$id"
    fun etatTransfert(id: String) = "/v1/transferts/$id/etat"

    /**
     * Droits d'accès et d'effacement (ENF-RGPD-03) : `GET` rend ce que le serveur garde sur le
     * membre ([DonneesServeur]), `DELETE` efface son compte tout de suite.
     */
    const val MOI = "/v1/moi"

    /** Texte signé par l'appareil pour obtenir un jeton (séparation des usages de la clé). */
    const val CONTEXTE_SIGNATURE = "cocooning-auth-v1"
}

/**
 * Erreur renvoyée avec un statut HTTP 4xx ou 5xx. [code] est stable, [message] est lisible.
 * [appareils] accompagne le code `appareils_incoherents` (409) d'un envoi de message.
 */
@Serializable
data class ErreurApi(
    val code: String,
    val message: String,
    val appareils: AppareilsIncoherents? = null,
    /** Version actuelle d'une note, avec le code `version_depassee` (409) d'un dépôt de note. */
    val note: NoteChiffree? = null,
)

// Inscription et appareils

/**
 * Création d'un espace par son premier membre (EF-CPT-02).
 *
 * @param cleAuth clé publique d'authentification de l'appareil (EC P-256, format X.509), dont la
 *   clé privée reste dans l'Android Keystore.
 * @param empreinteRecuperation SHA-256 du secret de récupération rangé dans la sauvegarde
 *   (EF-CPT-08) : il permettra à un nouveau téléphone de remplacer celui-ci.
 */
@Serializable
class CreationEspace(val cleAuth: Octets, val empreinteRecuperation: Octets)

/** Arrivée d'un membre avec un code d'invitation (EF-CPT-03). */
@Serializable
class RejoindreEspace(val code: String, val cleAuth: Octets, val empreinteRecuperation: Octets)

/** Nouveau téléphone d'un membre, prouvé par le secret de récupération (EF-CPT-09). */
@Serializable
class RemplacerAppareil(
    val membre: String,
    val secretRecuperation: Octets,
    val cleAuth: Octets,
    val empreinteRecuperation: Octets,
)

@Serializable
data class Invitation(val code: String, val expireLe: Long)

/**
 * @param numero numéro Signal de l'appareil pour son membre (1 à 127).
 * @param invitation code à donner à l'autre membre, seulement à la création de l'espace.
 */
@Serializable
data class Inscription(
    val espace: String,
    val membre: String,
    val appareil: String,
    val numero: Int,
    val invitation: Invitation? = null,
)

@Serializable
data class AppareilApi(val id: String, val numero: Int)

@Serializable
data class MembreApi(val id: String, val appareils: List<AppareilApi>)

/** Membres de l'espace et leurs appareils actifs : ce sont les destinataires d'un message. */
@Serializable
data class EspaceApi(val id: String, val membres: List<MembreApi>)

/** Voie de réveil de l'appareil (ENF-EVO-03). La notification ne porte aucun contenu (ENF-SEC-07). */
@Serializable
data class ReveilApi(val type: TypeReveil, val cible: String = "")

@Serializable
enum class TypeReveil { Aucun, Fcm, Ntfy }

// Authentification

@Serializable
data class DemandeDefi(val appareil: String)

@Serializable
class Defi(val defi: Octets, val expireLe: Long)

/**
 * @param signature SHA256withECDSA, par la clé d'authentification, de
 *   [CheminsApi.CONTEXTE_SIGNATURE], de l'identifiant d'appareil puis du défi (voir `ContenuSigne`).
 */
@Serializable
class DemandeJeton(val appareil: String, val defi: Octets, val signature: Octets)

/** Jeton d'accès court (ENF-SEC-06), à envoyer dans `Authorization: Bearer`. */
@Serializable
data class Jeton(val jeton: String, val expireLe: Long)

/** Ce qu'un appareil signe pour s'authentifier : sans ambiguïté possible entre les champs. */
object ContenuSigne {
    fun pour(appareil: String, defi: ByteArray): ByteArray {
        val contexte = CheminsApi.CONTEXTE_SIGNATURE.toByteArray(Charsets.UTF_8)
        val id = appareil.toByteArray(Charsets.UTF_8)
        return java.nio.ByteBuffer.allocate(4 + contexte.size + 4 + id.size + defi.size)
            .putInt(contexte.size).put(contexte).putInt(id.size).put(id).put(defi).array()
    }
}

// Clés publiques Signal

@Serializable
class PreCleApi(val id: Int, val cle: Octets, val signature: Octets? = null)

/** Publication des clés publiques d'un appareil (correspond à `PublicationCles` du chiffrement). */
@Serializable
class PublicationClesApi(
    val idEnregistrement: Int,
    val identite: Octets,
    val preCleSignee: PreCleApi,
    val preCleKyber: PreCleApi,
    val preClesUniques: List<PreCleApi>,
)

@Serializable
data class EtatCles(val preClesUniquesRestantes: Int)

/** Paquet pour ouvrir une session avec un appareil (correspond à `PaquetDestinataire`). */
@Serializable
class PaquetApi(
    val appareil: String,
    val numero: Int,
    val idEnregistrement: Int,
    val identite: Octets,
    val preCleSignee: PreCleApi,
    val preCleKyber: PreCleApi,
    val preCleUnique: PreCleApi? = null,
)

@Serializable
class PaquetsMembre(val membre: String, val paquets: List<PaquetApi>)

// Messages

/** Type Signal de l'enveloppe : le serveur le transmet sans le comprendre. */
@Serializable
enum class TypeEnveloppeApi { OuvertureSession, Message }

@Serializable
class EnvoiAppareil(val appareil: String, val type: TypeEnveloppeApi, val contenu: Octets)

/**
 * Un message chiffré une fois par appareil destinataire (ADR 0003, section 4). Pour chaque membre
 * visé, tous ses appareils actifs doivent être servis ; sinon le serveur répond 409 avec
 * [AppareilsIncoherents] pour que l'appli mette à jour sa liste.
 *
 * @param id identifiant créé par le téléphone : un renvoi avec le même id ne crée pas de doublon.
 * @param urgent message d'une alerte S.O.S (EF-SOS-05) : le serveur réveille les destinataires
 *   par FCM ou ntfy même si leur WebSocket semble ouverte, car une connexion morte n'est repérée
 *   qu'au ping suivant. C'est la seule chose que le serveur apprend de l'alerte : il n'en lit
 *   ni le contenu, ni la position.
 */
@Serializable
class EnvoiMessage(val id: String, val envois: List<EnvoiAppareil>, val urgent: Boolean = false)

@Serializable
data class AppareilsIncoherents(val manquants: List<String>, val enTrop: List<String>)

/** Le serveur a accepté le message : c'est le statut « envoyé ». */
@Serializable
data class AccuseDepot(val id: String, val deposeLe: Long)

@Serializable
class MessageRecu(
    val seq: Long,
    val id: String,
    val expediteurMembre: String,
    val expediteurAppareil: String,
    val expediteurNumero: Int,
    val type: TypeEnveloppeApi,
    val contenu: Octets,
    val deposeLe: Long,
)

/**
 * @param suite vrai s'il reste des messages après ceux-ci.
 * @param reveilPerime vrai si Google a refusé le dernier jeton FCM de cet appareil (« jeton
 *   inconnu ») : le téléphone doit en demander un neuf et le redonner par PUT /v1/reveil.
 */
@Serializable
class Releve(val messages: List<MessageRecu>, val suite: Boolean, val reveilPerime: Boolean = false)

/** Messages bien enregistrés sur le téléphone : le serveur les efface. */
@Serializable
data class Acquittement(val seqs: List<Long>)

// Médias

/**
 * @param persistant média d'une note (ADR 0006) : gardé tant que la note le cite, sans la purge
 *   de 30 jours des messages ; tout appareil de l'espace peut le supprimer.
 * @param id identifiant choisi par le téléphone (UUID) : la note le cite avant même l'envoi,
 *   hors ligne compris. Sans lui, le serveur en tire un.
 */
@Serializable
data class CreationMedia(val taille: Long, val persistant: Boolean = false, val id: String? = null)

/** Média chiffré à envoyer en [nombreMorceaux] morceaux de [tailleMorceau] octets (le dernier plus court). */
@Serializable
data class MediaCree(val id: String, val tailleMorceau: Int, val nombreMorceaux: Int)

@Serializable
data class EtatMedia(
    val id: String,
    val taille: Long,
    val tailleMorceau: Int,
    val morceauxRecus: List<Int>,
    val termine: Boolean,
)

// Recherche de GIF (EF-MSG-04), relayée par le serveur

/**
 * @param apercu petite version animée, pour la grille de résultats.
 * @param url GIF à envoyer, téléchargé par [CheminsApi.FICHIER_GIF].
 */
@Serializable
data class GifApi(val id: String, val apercu: String, val url: String, val largeur: Int, val hauteur: Int, val taille: Long)

/** @param suite à repasser pour la page suivante ; nulle à la fin. */
@Serializable
data class ResultatsGifs(val gifs: List<GifApi>, val suite: String?)

// Notes partagées (EF-NOT-06, ENF-SEC-01)

/**
 * Dernière version d'une note, chiffrée par la clé de couple : le serveur ne la lit pas.
 *
 * @param seq numéro d'ordre dans l'espace, qui grandit à chaque dépôt : un téléphone relève les
 *   notes changées après le dernier numéro qu'il a vu.
 */
@Serializable
class NoteChiffree(val id: String, val seq: Long, val contenu: Octets, val modifieeLe: Long)

/** @param suite vrai s'il reste des notes après celles-ci. */
@Serializable
class ReleveNotes(val notes: List<NoteChiffree>, val suite: Boolean)

/**
 * Nouvelle version d'une note. [base] est le numéro de la version sur laquelle le téléphone a
 * travaillé (0 pour une note que le serveur n'a jamais vue) : si une autre version est arrivée
 * entre-temps, le serveur refuse (409, `version_depassee`) et renvoie la sienne, que le téléphone
 * fusionne avant de réessayer. Ainsi aucune écriture ne se perd.
 */
@Serializable
class DepotNote(val base: Long, val contenu: Octets)

@Serializable
data class NoteDeposee(val id: String, val seq: Long)

// Temps réel (WebSocket)

/** Trames JSON de la WebSocket. */
@Serializable
sealed interface TrameTempsReel {
    /** Serveur vers appareil : de nouveaux messages attendent dans la boîte. */
    @Serializable
    @kotlinx.serialization.SerialName("nouveaux")
    data object Nouveaux : TrameTempsReel

    /**
     * Éphémère chiffré (« en train d'écrire ») : de l'appareil vers le serveur avec [appareil]
     * destinataire, du serveur vers le destinataire avec [appareil] expéditeur. Jamais stocké.
     */
    @Serializable
    @kotlinx.serialization.SerialName("ephemere")
    class Ephemere(
        val appareil: String,
        val contenu: Octets,
        val type: TypeEnveloppeApi = TypeEnveloppeApi.Message,
    ) : TrameTempsReel
}

/** Sauvegarde rangée par le serveur : sa taille et son jour de dépôt (millisecondes depuis 1970). */
@Serializable
data class SauvegardeDeposee(val taille: Long, val deposeLe: Long)

/** Demande d'un nouveau téléphone qui n'a que la phrase : le localisateur qui en est dérivé. */
@Serializable
class RecupererSauvegarde(val localisateur: Octets)

/** Transfert déposé : [id] va dans le QR code avec la clé, il expire à [expireLe]. */
@Serializable
data class TransfertCree(val id: String, val expireLe: Long)

/** Où en est un transfert, vu par l'ancien téléphone qui attend. */
@Serializable
data class EtatTransfert(val recupere: Boolean, val expire: Boolean)

// Droits sur les données (ENF-RGPD-03)

/** Un téléphone du membre, tel que le serveur le connaît. [reveil] dit seulement quelle voie, jamais le jeton. */
@Serializable
data class AppareilDonnees(val numero: Int, val inscritLe: Long, val actif: Boolean, val reveil: TypeReveil)

/**
 * Tout ce que le serveur garde sur un membre. Le contenu (messages, médias, notes, calendrier,
 * sauvegarde) est chiffré par les téléphones : le serveur n'en connaît que le nombre et la taille.
 */
@Serializable
data class DonneesServeur(
    val membre: String,
    val inscritLe: Long,
    /** Membres de l'espace, soi compris. */
    val membresEspace: Int,
    val appareils: List<AppareilDonnees>,
    val sauvegarde: SauvegardeDeposee? = null,
    val transferts: Int = 0,
    /** Messages chiffrés qui attendent d'être relevés par ses téléphones. */
    val messagesEnAttente: Int = 0,
    /** Médias qu'il a envoyés, encore sur le serveur, et leur poids en octets. */
    val medias: Int = 0,
    val octetsMedias: Long = 0,
    /** Notes et évènements communs de l'espace, chiffrés par la clé de couple. */
    val notesCommunes: Int = 0,
    val evenementsCommuns: Int = 0,
)
