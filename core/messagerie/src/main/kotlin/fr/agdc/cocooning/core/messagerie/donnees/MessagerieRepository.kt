package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.domaine.OperationSortante
import fr.agdc.cocooning.core.messagerie.domaine.TypeAccuse
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Résultat d'une opération. Les exceptions du stockage ne sortent jamais du dépôt. */
sealed interface ResultatMessagerie {
    /** @param message le message dans son nouvel état. */
    data class Fait(val message: Message) : ResultatMessagerie

    data class Refuse(val erreur: ErreurMessagerie) : ResultatMessagerie

    data class Echec(val cause: Throwable) : ResultatMessagerie
}

/** Résultat de [MessagerieRepository.marquerLus]. */
sealed interface ResultatLecture {
    data class Fait(val marques: Int) : ResultatLecture

    data class Echec(val cause: Throwable) : ResultatLecture
}

/**
 * Historique des messages sur ce téléphone, du point de vue de [moi].
 *
 * Ce dépôt ne parle pas au réseau : la couche de transport (à venir) lit [aEnvoyer], chiffre et
 * envoie, puis rapporte le résultat par [marquerEnvoye] ou [marquerEchec] ; elle livre ce qui
 * arrive par [recevoir], [appliquerAccuse], [recevoirReaction] et [recevoirSuppression].
 * Toutes les opérations venues du réseau sont idempotentes : rejouer un événement ne change rien.
 */
interface MessagerieRepository {
    val moi: IdMembre

    /** Messages visibles de la conversation, dans l'ordre d'affichage, à chaque changement. */
    fun conversation(conversation: IdConversation): Flow<List<Message>>

    /**
     * Écrit un texte (EF-MSG-01), éventuellement en citant [reponseA] (EF-MSG-08). Le message est
     * enregistré tout de suite en attente d'envoi, même sans réseau (EF-MSG-10).
     */
    suspend fun ecrire(
        conversation: IdConversation,
        destinataires: Collection<IdMembre>,
        texte: String,
        reponseA: IdMessage? = null,
    ): ResultatMessagerie

    /**
     * Écrit un message avec un média déjà compressé et chiffré sur ce téléphone (EF-MSG-02 à 05).
     * La pièce doit être dans l'état [EtatPieceJointe.ATeleverser] : le transport la dépose sur le
     * serveur avant d'envoyer le message.
     */
    suspend fun ecrireMedia(
        conversation: IdConversation,
        destinataires: Collection<IdMembre>,
        piece: PieceJointe,
        reponseA: IdMessage? = null,
    ): ResultatMessagerie

    /** Nouvel état du fichier joint au message [id] (déposé, téléchargé, perdu). */
    suspend fun modifierPiece(id: IdMessage, etat: EtatPieceJointe, idServeur: String? = null): ResultatMessagerie

    /** Messages dont la pièce jointe est dans l'état [etat], du plus ancien au plus récent. */
    suspend fun piecesDansEtat(etat: EtatPieceJointe): List<Message>

    /** Noms des fichiers de pièces jointes encore utilisés par un message. */
    suspend fun fichiersUtilises(): Set<String>

    /** Nombre de messages non lus de chaque conversation ; absente quand tout est lu. */
    fun nonLusParConversation(): Flow<Map<IdConversation, Int>>

    /** Nombre de messages non lus de [conversation], à chaque changement. */
    fun nonLus(conversation: IdConversation): Flow<Int>

    /** Nombre total de messages non lus, pour la pastille de l'onglet Messages. */
    fun nonLusTotal(): Flow<Int>

    /**
     * Les messages reçus [ids] ont été affichés : ils ne comptent plus dans les non lus. Les
     * messages sortants, inconnus ou déjà lus sont ignorés. Ne touche pas au réseau : l'accusé
     * « lu » pour l'auteur part à part.
     *
     * Les exceptions du stockage deviennent un [ResultatLecture.Echec].
     */
    suspend fun marquerLus(ids: Collection<IdMessage>): ResultatLecture

    /** Messages à envoyer, du plus ancien au plus récent. */
    suspend fun aEnvoyer(): List<Message>

    suspend fun marquerEnvoye(id: IdMessage): ResultatMessagerie
    suspend fun marquerEchec(id: IdMessage): ResultatMessagerie

    /** Remet en file d'attente un message en échec. */
    suspend fun reessayer(id: IdMessage): ResultatMessagerie

    /** Message arrivé d'un autre téléphone, déjà déchiffré. */
    suspend fun recevoir(entrant: MessageEntrant): ResultatMessagerie

    /** Accusé reçu ou lu d'un destinataire pour un de mes messages (EF-MSG-07). */
    suspend fun appliquerAccuse(id: IdMessage, destinataire: IdMembre, type: TypeAccuse, le: Instant): ResultatMessagerie

    /** Réactions et suppressions à envoyer aux autres membres, de la plus ancienne à la plus récente. */
    suspend fun operationsAEnvoyer(): List<OperationSortante>

    /** L'opération [id] est partie (ou refusée pour de bon) : elle sort de la file. */
    suspend fun operationEnvoyee(id: IdMessage)

    /** Ma réaction : pose, remplace, ou retire si [emoji] est nul. Elle part à la synchronisation suivante. */
    suspend fun reagir(id: IdMessage, emoji: String?): ResultatMessagerie

    /** Réaction d'un autre membre. */
    suspend fun recevoirReaction(id: IdMessage, membre: IdMembre, emoji: String?): ResultatMessagerie

    /** Supprime pour moi seulement (EF-MSG-09). */
    suspend fun supprimerPourMoi(id: IdMessage): ResultatMessagerie

    /**
     * Supprime un de mes messages pour les deux (EF-MSG-09). La demande part à la synchronisation
     * suivante ; un message pas encore parti ne partira plus.
     */
    suspend fun supprimerPourTous(id: IdMessage): ResultatMessagerie

    /** Demande de suppression pour tous envoyée par l'auteur d'un message. */
    suspend fun recevoirSuppression(id: IdMessage, auteur: IdMembre): ResultatMessagerie

    /**
     * Remplace le texte d'un de mes messages (règles de [fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages.refusModification]).
     * Un message déjà parti est marqué modifié et le nouveau texte part à la synchronisation
     * suivante ; un message pas encore parti partira directement avec le nouveau texte.
     */
    suspend fun modifier(id: IdMessage, texte: String): ResultatMessagerie

    /**
     * Nouveau texte envoyé par l'auteur d'un message, daté [le] par son horloge. L'ancien texte est
     * remplacé sans être gardé. Une modification plus ancienne que celle déjà appliquée, ou identique
     * au texte actuel, ne change rien.
     */
    suspend fun recevoirModification(id: IdMessage, auteur: IdMembre, texte: String, le: Instant): ResultatMessagerie
}
