package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepository
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.protocole.api.ResultatsGifs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

/** Où en est ce téléphone avec le serveur. */
enum class EtatInscription {
    /** Aucun espace : créer ou rejoindre. */
    NonInscrit,

    /** Une sauvegarde a été restaurée : reprendre la place de l'ancien téléphone (EF-CPT-09). */
    AReprendre,
    Inscrit,
}

/** Ce dont l'onglet Messages a besoin, sans rien savoir du réseau ni du chiffrement. */
interface ServiceMessagerie {
    suspend fun etat(): EtatInscription

    /** Crée l'espace ; renvoie le code d'invitation et son expiration (millisecondes). */
    suspend fun creerEspace(): Pair<String, Long>
    suspend fun rejoindre(code: String)
    suspend fun reprendre()

    suspend fun moi(): IdMembre

    /** Messages visibles de la conversation du couple, à chaque changement. */
    fun conversation(): Flow<List<Message>>

    /** Écrit un texte pour les autres membres ; il part à la prochaine synchronisation. */
    suspend fun ecrire(texte: String, reponseA: IdMessage? = null): ResultatMessagerie
    /**
     * Écrit un message avec un média déjà compressé et chiffré dans le dossier des médias
     * (EF-MSG-02 à 05) ; il part à la prochaine synchronisation, après le dépôt du fichier.
     */
    suspend fun envoyerMedia(piece: PieceJointe, reponseA: IdMessage? = null): ResultatMessagerie

    /** Recherche de GIF (EF-MSG-04) ; lève [ErreurReseau] hors ligne ou si elle est désactivée. */
    suspend fun rechercherGifs(mots: String, suite: String? = null): ResultatsGifs = ResultatsGifs(emptyList(), null)

    /** Octets d'un GIF trouvé par [rechercherGifs]. */
    suspend fun fichierGif(url: String): ByteArray = throw ErreurReseau.Http(404, null)

    /** Relance le téléchargement d'un média reçu (sur demande à l'écran). */
    suspend fun telechargerMedias()
    suspend fun reessayer(id: IdMessage): ResultatMessagerie

    /** Supprime pour moi seulement (EF-MSG-09). */
    suspend fun supprimerPourMoi(id: IdMessage): ResultatMessagerie

    /** Supprime un de mes messages pour les deux (EF-MSG-09) ; la demande part à la synchronisation. */
    suspend fun supprimerPourTous(id: IdMessage): ResultatMessagerie =
        ResultatMessagerie.Refuse(ErreurMessagerie.MessageInconnu)

    /** Ma réaction sur un message, ou son retrait si [emoji] est nul (EF-MSG-08). */
    suspend fun reagir(id: IdMessage, emoji: String?): ResultatMessagerie =
        ResultatMessagerie.Refuse(ErreurMessagerie.MessageInconnu)

    /** Remplace le texte d'un de mes messages ; le nouveau part à la synchronisation. */
    suspend fun modifier(id: IdMessage, texte: String): ResultatMessagerie =
        ResultatMessagerie.Refuse(ErreurMessagerie.MessageInconnu)
    suspend fun synchroniser(): RapportSynchro
    suspend fun accuserLecture(messages: List<Message>)

    /** Nombre de messages non lus de la conversation du couple ; 0 tant que rien n'est inscrit. */
    fun nonLus(): Flow<Int>

    /** Les messages reçus [messages] sont à l'écran : ils ne comptent plus dans les non lus. */
    suspend fun marquerLus(messages: List<Message>)

    /** Code de sécurité avec le partenaire ; nul tant qu'il n'a pas rejoint l'espace. */
    suspend fun codeSecurite(): CodeSecuritePartenaire?
    suspend fun confirmerCode(membre: IdMembre)

    /** L'utilisateur a vu l'alerte « nouveau téléphone » et la met de côté. */
    suspend fun ignorerChangements()

    /** Vrai si un partenaire a changé de téléphone et que l'utilisateur ne l'a pas encore vu. */
    suspend fun codeAChange(): Boolean
}

/**
 * [ServiceMessagerie] de l'appli : [Synchroniseur] pour le serveur, et un dépôt local créé dès
 * que le membre est connu ([depot] n'est appelé qu'après l'inscription).
 */
class ServiceMessagerieReseau(
    private val synchro: Synchroniseur,
    private val compte: MagasinCompte,
    private val depot: suspend () -> MessagerieRepository,
) : ServiceMessagerie {

    override suspend fun etat(): EtatInscription = when {
        compte.lire() == null -> EtatInscription.NonInscrit
        synchro.doitReprendre() -> EtatInscription.AReprendre
        else -> EtatInscription.Inscrit
    }

    override suspend fun creerEspace(): Pair<String, Long> = synchro.creerEspace().let { it.code to it.expireLe }
    override suspend fun rejoindre(code: String) = synchro.rejoindre(code)
    override suspend fun reprendre() = synchro.reprendreApresRestauration()
    override suspend fun moi(): IdMembre = checkNotNull(synchro.moi()) { "Téléphone pas encore inscrit" }

    override fun conversation(): Flow<List<Message>> = flow {
        val conversation = synchro.conversation() ?: return@flow emitAll(emptyFlow())
        emitAll(depot().conversation(conversation))
    }

    override suspend fun ecrire(texte: String, reponseA: IdMessage?): ResultatMessagerie {
        val conversation = synchro.conversation() ?: return ResultatMessagerie.Refuse(ErreurMessagerie.AucunDestinataire)
        val partenaires = try {
            synchro.partenaires()
        } catch (e: ErreurReseau) {
            emptyList()
        }
        return depot().ecrire(conversation, partenaires, texte, reponseA)
    }

    override suspend fun envoyerMedia(piece: PieceJointe, reponseA: IdMessage?): ResultatMessagerie {
        val conversation = synchro.conversation() ?: return ResultatMessagerie.Refuse(ErreurMessagerie.AucunDestinataire)
        val partenaires = try {
            synchro.partenaires()
        } catch (e: ErreurReseau) {
            emptyList()
        }
        return depot().ecrireMedia(conversation, partenaires, piece, reponseA)
    }

    override suspend fun telechargerMedias() = synchro.telechargerMedias()
    override suspend fun rechercherGifs(mots: String, suite: String?): ResultatsGifs = synchro.rechercherGifs(mots, suite)
    override suspend fun fichierGif(url: String): ByteArray = synchro.fichierGif(url)

    override suspend fun supprimerPourMoi(id: IdMessage): ResultatMessagerie = depot().supprimerPourMoi(id)
    override suspend fun supprimerPourTous(id: IdMessage): ResultatMessagerie = depot().supprimerPourTous(id)
    override suspend fun reagir(id: IdMessage, emoji: String?): ResultatMessagerie = depot().reagir(id, emoji)
    override suspend fun modifier(id: IdMessage, texte: String): ResultatMessagerie = depot().modifier(id, texte)

    override suspend fun reessayer(id: IdMessage): ResultatMessagerie = depot().reessayer(id)
    override suspend fun synchroniser(): RapportSynchro = synchro.synchroniser()
    override suspend fun accuserLecture(messages: List<Message>) = synchro.accuserLecture(messages)

    override fun nonLus(): Flow<Int> = flow {
        val conversation = synchro.conversation() ?: return@flow emit(0)
        emitAll(depot().nonLus(conversation))
    }

    override suspend fun marquerLus(messages: List<Message>) {
        if (messages.isEmpty() || synchro.conversation() == null) return
        depot().marquerLus(messages.map { it.id })
    }

    override suspend fun codeSecurite(): CodeSecuritePartenaire? = synchro.codeSecurite()
    override suspend fun confirmerCode(membre: IdMembre) = synchro.confirmerCode(membre)
    override suspend fun ignorerChangements() = synchro.codesChanges().forEach { synchro.ignorerChangement(it) }
    override suspend fun codeAChange(): Boolean = compte.lire() != null && synchro.codesChanges().isNotEmpty()
}
