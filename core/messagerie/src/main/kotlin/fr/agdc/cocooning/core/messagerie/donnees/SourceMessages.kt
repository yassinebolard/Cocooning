package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.Accuse
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.OperationSortante
import fr.agdc.cocooning.core.messagerie.domaine.Reaction
import fr.agdc.cocooning.core.messagerie.domaine.TypeOperation
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** Lecture et écriture brutes des messages. Les règles sont dans [MessagerieRepositoryLocal]. */
interface SourceMessages {
    /** Tous les messages de la conversation, masqués compris, dans un ordre quelconque. */
    fun observerConversation(conversation: IdConversation): Flow<List<Message>>

    /** Un message, masqué ou non ; nul s'il n'existe pas. */
    suspend fun message(id: IdMessage): Message?

    /** Messages sortants en attente d'envoi, du plus ancien au plus récent. */
    suspend fun enAttente(): List<Message>

    /**
     * Nombre de non lus de chaque conversation (règle de [ReglesMessages.estNonLu]), à chaque
     * changement. Une conversation sans non lu n'apparaît pas.
     */
    fun observerNonLus(): Flow<Map<IdConversation, Int>>

    /** Marque lus ceux des [ids] qui sont des messages reçus pas encore lus ; renvoie leur nombre. */
    suspend fun marquerLus(ids: Collection<IdMessage>, le: Instant): Int

    /** Enregistre un nouveau message avec ses accusés et réactions. */
    suspend fun inserer(message: Message)

    suspend fun modifierEtatEnvoi(id: IdMessage, etat: EtatEnvoi)

    /** Remplace l'accusé du même destinataire. */
    suspend fun enregistrerAccuse(id: IdMessage, accuse: Accuse)

    /** Remplace toutes les réactions du message. */
    suspend fun remplacerReactions(id: IdMessage, reactions: List<Reaction>)

    /** Supprimé pour moi : contenu et réactions effacés, trace gardée. */
    suspend fun masquer(id: IdMessage)

    /** Supprimé pour les deux : contenu, citation et réactions effacés, mention gardée. */
    suspend fun effacerPourTous(id: IdMessage)

    /** Remplace le texte d'un message texte ; [modifieLe] nul : pas de mention « Modifié ». */
    suspend fun modifierTexte(id: IdMessage, corps: String, modifieLe: Instant?)

    /**
     * Efface des fichiers de la base ce qui reste d'un texte remplacé ou supprimé (pages libérées,
     * journal). À appeler hors transaction ; au mieux.
     */
    suspend fun oublierAnciensContenus() {}

    /** Change l'état et l'identifiant serveur de la pièce jointe du message. */
    suspend fun modifierPiece(id: IdMessage, etat: EtatPieceJointe, idServeur: String?)

    /** Messages dont la pièce jointe est dans l'état [etat], du plus ancien au plus récent. */
    suspend fun parEtatPiece(etat: EtatPieceJointe): List<Message>

    /** Noms des fichiers de pièces jointes encore utilisés : les autres peuvent être effacés. */
    suspend fun fichiersPieces(): Set<String>

    /**
     * Range une opération à envoyer. Une réaction ou une modification remplace celle du même type
     * encore en attente sur le même message : seul le dernier choix compte, les textes
     * intermédiaires ne partent pas. Une suppression retire la modification en attente.
     */
    suspend fun ajouterOperation(operation: OperationSortante)

    /** Opérations à envoyer, de la plus ancienne à la plus récente. */
    suspend fun operationsEnAttente(): List<OperationSortante>

    /** L'opération est partie : on l'oublie. */
    suspend fun retirerOperation(id: IdMessage)

    /** Exécute [bloc] d'un seul tenant. */
    suspend fun <R> enTransaction(bloc: suspend () -> R): R
}

/** Source en mémoire, pour les tests et les aperçus. Rien n'est conservé. */
class SourceMessagesMemoire(initial: List<Message> = emptyList()) : SourceMessages {
    private val etat = MutableStateFlow(initial.associateBy { it.id })
    private val verrou = Mutex()

    /** Si non nul, chaque écriture échoue avec cette exception (tests de la frontière d'erreur). */
    var panne: Exception? = null

    override fun observerConversation(conversation: IdConversation): Flow<List<Message>> =
        etat.map { tous -> tous.values.filter { it.conversation == conversation } }

    override suspend fun message(id: IdMessage): Message? = etat.value[id]

    override suspend fun enAttente(): List<Message> =
        etat.value.values.filter { it.sortant && it.etatEnvoi == EtatEnvoi.EnAttente }.sortedBy { it.creeLe }

    override fun observerNonLus(): Flow<Map<IdConversation, Int>> = etat.map { tous ->
        tous.values.filter(ReglesMessages::estNonLu).groupingBy { it.conversation }.eachCount()
    }.distinctUntilChanged()

    override suspend fun marquerLus(ids: Collection<IdMessage>, le: Instant): Int {
        panne?.let { throw it }
        val aMarquer = ids.toSet().mapNotNull { etat.value[it] }.filter { !it.sortant && it.luLe == null }
        etat.update { tous -> tous + aMarquer.associate { it.id to it.copy(luLe = le) } }
        return aMarquer.size
    }

    override suspend fun inserer(message: Message) {
        panne?.let { throw it }
        check(message.id !in etat.value) { "Message déjà présent : ${message.id}" }
        etat.update { it + (message.id to message) }
    }

    override suspend fun modifierEtatEnvoi(id: IdMessage, etat: EtatEnvoi) = changer(id) { it.copy(etatEnvoi = etat) }

    override suspend fun enregistrerAccuse(id: IdMessage, accuse: Accuse) = changer(id) { message ->
        message.copy(accuses = message.accuses.filterNot { it.destinataire == accuse.destinataire } + accuse)
    }

    override suspend fun remplacerReactions(id: IdMessage, reactions: List<Reaction>) =
        changer(id) { it.copy(reactions = reactions) }

    override suspend fun masquer(id: IdMessage) =
        changer(id) { it.copy(masque = true, contenu = null, reponseA = null, reactions = emptyList()) }

    override suspend fun effacerPourTous(id: IdMessage) =
        changer(id) { it.copy(supprimePourTous = true, contenu = null, reponseA = null, reactions = emptyList()) }

    override suspend fun modifierTexte(id: IdMessage, corps: String, modifieLe: Instant?) = changer(id) { message ->
        check(message.contenu is ContenuMessage.Texte) { "Pas un texte : $id" }
        message.copy(contenu = ContenuMessage.Texte(corps), modifieLe = modifieLe)
    }

    override suspend fun modifierPiece(id: IdMessage, etat: EtatPieceJointe, idServeur: String?) = changer(id) { message ->
        val media = checkNotNull(message.contenu as? ContenuMessage.Media) { "Pas de pièce jointe : $id" }
        message.copy(contenu = ContenuMessage.Media(media.piece.copy(etat = etat, idServeur = idServeur)))
    }

    override suspend fun parEtatPiece(etat: EtatPieceJointe): List<Message> =
        this.etat.value.values.filter { (it.contenu as? ContenuMessage.Media)?.piece?.etat == etat }.sortedBy { it.creeLe }

    override suspend fun fichiersPieces(): Set<String> =
        etat.value.values.mapNotNull { (it.contenu as? ContenuMessage.Media)?.piece?.fichier }.toSet()

    private val operations = MutableStateFlow<List<OperationSortante>>(emptyList())

    override suspend fun ajouterOperation(operation: OperationSortante) {
        panne?.let { throw it }
        operations.update { liste ->
            val gardees = if (operation.type != TypeOperation.Suppression) {
                liste.filterNot { it.type == operation.type && it.cible == operation.cible }
            } else {
                // Supprimé pour les deux : un nouveau texte en attente n'a plus à partir.
                liste.filterNot { it.type == TypeOperation.Modification && it.cible == operation.cible }
            }
            gardees + operation
        }
    }

    override suspend fun operationsEnAttente(): List<OperationSortante> = operations.value.sortedBy { it.creeLe }

    override suspend fun retirerOperation(id: IdMessage) = operations.update { liste -> liste.filterNot { it.id == id } }

    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = verrou.withLock { bloc() }

    private fun changer(id: IdMessage, transformation: (Message) -> Message) {
        panne?.let { throw it }
        etat.update { tous ->
            val message = checkNotNull(tous[id]) { "Message inconnu : $id" }
            tous + (id to transformation(message))
        }
    }
}
