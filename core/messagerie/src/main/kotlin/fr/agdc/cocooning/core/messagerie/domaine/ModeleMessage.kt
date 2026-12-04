package fr.agdc.cocooning.core.messagerie.domaine

import java.time.Instant

/*
 * Modèle des messages tels que le téléphone les conserve (EF-MSG-01, 07, 08, 09).
 * Rien ici ne dépend d'Android, du réseau ni du chiffrement : ce sont les messages en clair,
 * stockés dans la base locale chiffrée. Le format envoyé sur le réseau est décrit dans l'ADR 0003.
 */

/** Identifiant d'un message, créé par le téléphone de l'auteur avant tout envoi (clé d'idempotence). */
@JvmInline
value class IdMessage(val valeur: String)

/** Conversation d'un espace. En V1, un espace a une seule conversation, celle du couple. */
@JvmInline
value class IdConversation(val valeur: String)

/** Membre d'un espace (ENF-EVO-01 : N membres, même si la V1 n'en montre que deux). */
@JvmInline
value class IdMembre(val valeur: String)

/** Ce que contient un message. */
sealed interface ContenuMessage {
    data class Texte(val corps: String) : ContenuMessage

    /** Photo, GIF, vidéo ou note vocale (EF-MSG-02 à 05). */
    data class Media(val piece: PieceJointe) : ContenuMessage
}

enum class TypeMedia { Image, Gif, Video, Vocal }

/** Où en est le fichier d'une pièce jointe sur ce téléphone. */
enum class EtatPieceJointe {
    /** Sortant : chiffré ici, pas encore déposé sur le serveur. */
    ATeleverser,

    /** Le fichier chiffré est sur ce téléphone (et, pour un sortant, sur le serveur). */
    Prete,

    /** Entrant : la vignette est là, le fichier est encore sur le serveur. */
    ATelecharger,

    /** Le fichier ne viendra plus : purgé du serveur, falsifié, ou trop gros. */
    Indisponible,
}

/**
 * Média joint à un message, chiffré par `ChiffreurMedia` avec sa propre clé (ENF-SEC-03).
 * Sur le téléphone, le fichier reste chiffré ; seule la base, chiffrée elle aussi, garde la clé.
 *
 * @param taille taille du blob chiffré.
 * @param empreinte SHA-256 du blob chiffré.
 * @param fichier nom du blob dans le dossier des médias de l'appli.
 * @param idServeur identifiant du blob sur le serveur, nul tant qu'il n'y est pas déposé.
 */
class PieceJointe(
    val type: TypeMedia,
    val mime: String,
    val taille: Long,
    val cle: ByteArray,
    val empreinte: ByteArray,
    val fichier: String,
    val etat: EtatPieceJointe,
    val idServeur: String? = null,
    val dureeMs: Long = 0,
    val largeur: Int = 0,
    val hauteur: Int = 0,
    val vignette: ByteArray? = null,
    /** Note vocale : un volume de 0 à 255 par octet, pour dessiner la forme d'onde. */
    val onde: ByteArray? = null,
) {
    fun copy(etat: EtatPieceJointe = this.etat, idServeur: String? = this.idServeur) = PieceJointe(
        type, mime, taille, cle, empreinte, fichier, etat, idServeur, dureeMs, largeur, hauteur, vignette, onde,
    )

    override fun equals(other: Any?) = other is PieceJointe && type == other.type && mime == other.mime &&
        taille == other.taille && cle.contentEquals(other.cle) && empreinte.contentEquals(other.empreinte) &&
        fichier == other.fichier && etat == other.etat && idServeur == other.idServeur && dureeMs == other.dureeMs &&
        largeur == other.largeur && hauteur == other.hauteur && (vignette?.contentHashCode() == other.vignette?.contentHashCode())

    override fun hashCode() = fichier.hashCode() * 31 + etat.hashCode()

    override fun toString() = "PieceJointe($type, $mime, $taille octets, $etat)"
}

/** Où en est l'envoi d'un message écrit sur ce téléphone. */
enum class EtatEnvoi {
    /** Écrit, en file d'attente : il partira dès que le réseau le permet (EF-MSG-10). */
    EnAttente,

    /** Accepté par le serveur. */
    Envoye,

    /** Le serveur l'a refusé ou les essais sont épuisés ; l'utilisateur peut réessayer. */
    Echec,
}

/** Statut affiché sous une bulle (EF-MSG-07), du plus faible au plus fort après l'envoi. */
enum class StatutMessage { EnAttente, Echec, Envoye, Recu, Lu }

/** Accusés d'un destinataire pour un message sortant. Une date nulle : pas encore. */
data class Accuse(
    val destinataire: IdMembre,
    val recuLe: Instant? = null,
    val luLe: Instant? = null,
)

/** Réaction d'un membre (une seule par membre et par message, EF-MSG-08). */
data class Reaction(val membre: IdMembre, val emoji: String)

/**
 * Un message de la conversation.
 *
 * @param sortant écrit sur ce téléphone.
 * @param contenu nul quand le message a été supprimé pour les deux (EF-MSG-09) : il ne reste que
 *   la mention « Message supprimé ».
 * @param reponseA message cité (EF-MSG-08). Il peut manquer chez le destinataire (supprimé pour
 *   lui, ou pas encore arrivé) : l'écran affiche alors « Message indisponible ».
 * @param creeLe heure de l'auteur au moment de l'écriture.
 * @param arriveLe heure où ce téléphone l'a enregistré (égale à [creeLe] pour un message sortant).
 * @param etatEnvoi pour un message reçu, toujours [EtatEnvoi.Envoye].
 * @param accuses un par destinataire pour un message sortant, vide pour un message reçu.
 * @param masque supprimé pour moi seulement : gardé comme trace pour qu'un renvoi ne le fasse
 *   pas réapparaître, mais jamais affiché.
 * @param luLe pour un message reçu, heure où il a été affiché sur ce téléphone ; nul tant qu'il
 *   n'a pas été lu. Toujours nul pour un message sortant (ses lectures sont dans [accuses]).
 * @param modifieLe heure de l'auteur à la dernière modification du texte, nulle s'il n'a jamais
 *   été modifié après son envoi. L'ancien texte n'est gardé nulle part : l'écran affiche « Modifié ».
 */
data class Message(
    val id: IdMessage,
    val conversation: IdConversation,
    val auteur: IdMembre,
    val sortant: Boolean,
    val contenu: ContenuMessage?,
    val reponseA: IdMessage?,
    val creeLe: Instant,
    val arriveLe: Instant,
    val etatEnvoi: EtatEnvoi,
    val accuses: List<Accuse> = emptyList(),
    val reactions: List<Reaction> = emptyList(),
    val supprimePourTous: Boolean = false,
    val masque: Boolean = false,
    val luLe: Instant? = null,
    val modifieLe: Instant? = null,
)

/**
 * Message arrivé d'un autre téléphone, déjà déchiffré.
 *
 * @param piece pièce jointe à télécharger ; [texte] est alors ignoré.
 */
data class MessageEntrant(
    val id: IdMessage,
    val conversation: IdConversation,
    val auteur: IdMembre,
    val texte: String,
    val reponseA: IdMessage?,
    val creeLe: Instant,
    val piece: PieceJointe? = null,
)

enum class TypeAccuse { Recu, Lu }

/** Pourquoi une opération sur les messages est refusée. */
sealed interface ErreurMessagerie {
    data object TexteVide : ErreurMessagerie

    /** Média au-delà des limites de la section 10 du cahier (EF-MSG-06). */
    data object MediaTropGros : ErreurMessagerie
    data class TexteTropLong(val maximum: Int) : ErreurMessagerie
    data object AucunDestinataire : ErreurMessagerie
    data object MessageInconnu : ErreurMessagerie

    /** Le message cité n'existe pas, est supprimé ou appartient à une autre conversation. */
    data object CitationImpossible : ErreurMessagerie

    /** Seul l'auteur peut supprimer un message pour les deux. */
    data object PasAuteur : ErreurMessagerie
    data object DejaSupprime : ErreurMessagerie
    data object ReactionInvalide : ErreurMessagerie

    /** Seul un texte de l'auteur se modifie, et seulement pendant [ReglesMessages.DELAI_MODIFICATION]. */
    data object ModificationImpossible : ErreurMessagerie

    /** Un accusé vient d'un membre à qui le message n'était pas destiné, ou porte sur un message reçu. */
    data object AccuseInattendu : ErreurMessagerie

    /** Un message reçu porte l'identifiant d'un message existant d'un autre auteur ou d'une autre conversation. */
    data object Incoherent : ErreurMessagerie

    /** L'opération demande un autre état d'envoi (réessayer un message déjà parti, par exemple). */
    data object EtatInattendu : ErreurMessagerie
}

/** Ce qu'une opération sortante change chez les autres membres. */
enum class TypeOperation { Reaction, Suppression, Modification }

/**
 * Réaction, suppression pour les deux ou modification, écrite ici et pas encore partie (EF-MSG-08,
 * 09). Gardée en base pour partir au retour du réseau, comme un message (EF-MSG-10).
 *
 * @param id identifiant du contenu envoyé, clé d'idempotence chez le destinataire.
 * @param emoji réaction posée, ou nulle quand elle est retirée ; toujours nul pour une suppression.
 * @param texte nouveau texte d'une modification, nul sinon.
 */
data class OperationSortante(
    val id: IdMessage,
    val conversation: IdConversation,
    val cible: IdMessage,
    val type: TypeOperation,
    val emoji: String?,
    val creeLe: Instant,
    val texte: String? = null,
)
