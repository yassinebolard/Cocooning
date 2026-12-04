package fr.agdc.cocooning.core.messagerie.donnees.room

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.agdc.cocooning.core.messagerie.domaine.Accuse
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.OperationSortante
import fr.agdc.cocooning.core.messagerie.domaine.Reaction
import fr.agdc.cocooning.core.messagerie.domaine.TypeOperation
import fr.agdc.cocooning.core.messagerie.donnees.SourceMessages
import fr.agdc.cocooning.core.messagerie.donnees.SourceTranscriptions
import fr.agdc.cocooning.core.securite.BaseChiffree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant

/*
 * Historique local des messages avec Room et SQLCipher (ENF-SEC-04). Cette base fait partie de
 * la sauvegarde EF-CPT-08 ; les clés de chiffrement de bout en bout n'y sont pas (ADR 0003).
 * Les messages y sont en clair, protégés par le chiffrement de la base.
 */

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversation", "cree_le"]), Index(value = ["sortant", "etat_envoi"])],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversation: String,
    val auteur: String,
    val sortant: Boolean,
    /** Type de contenu (« texte »), nul quand le contenu a été effacé. */
    val type: String?,
    val corps: String?,
    @ColumnInfo(name = "reponse_a") val reponseA: String?,
    @ColumnInfo(name = "cree_le") val creeLe: Instant,
    @ColumnInfo(name = "arrive_le") val arriveLe: Instant,
    @ColumnInfo(name = "etat_envoi") val etatEnvoi: String,
    @ColumnInfo(name = "supprime_pour_tous") val supprimePourTous: Boolean,
    val masque: Boolean,
    /** Message reçu : heure de son affichage ici, nulle tant qu'il n'est pas lu (version 2). */
    @ColumnInfo(name = "lu_le") val luLe: Instant? = null,
    /** Pièce jointe d'un message de type « media » (version 3). */
    @Embedded(prefix = "piece_") val piece: PieceJointeEntity? = null,
    /** Heure de l'auteur à la dernière modification du texte, nulle sinon (version 5). */
    @ColumnInfo(name = "modifie_le") val modifieLe: Instant? = null,
) {
    companion object {
        const val TYPE_TEXTE = "texte"
        const val TYPE_MEDIA = "media"
    }
}

/** Colonnes de la pièce jointe, toutes nulles pour un texte. */
data class PieceJointeEntity(
    val type: String?,
    val mime: String?,
    val taille: Long?,
    val cle: ByteArray?,
    val empreinte: ByteArray?,
    val fichier: String?,
    val etat: String?,
    @ColumnInfo(name = "id_serveur") val idServeur: String?,
    @ColumnInfo(name = "duree_ms") val dureeMs: Long?,
    val largeur: Int?,
    val hauteur: Int?,
    val vignette: ByteArray?,
    val onde: ByteArray?,
)

/** Un par destinataire d'un message sortant. */
@Entity(
    tableName = "accuses",
    primaryKeys = ["message", "destinataire"],
    foreignKeys = [
        ForeignKey(entity = MessageEntity::class, parentColumns = ["id"], childColumns = ["message"], onDelete = ForeignKey.CASCADE),
    ],
)
data class AccuseEntity(
    val message: String,
    val destinataire: String,
    @ColumnInfo(name = "recu_le") val recuLe: Instant?,
    @ColumnInfo(name = "lu_le") val luLe: Instant?,
)

@Entity(
    tableName = "reactions",
    primaryKeys = ["message", "membre"],
    foreignKeys = [
        ForeignKey(entity = MessageEntity::class, parentColumns = ["id"], childColumns = ["message"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ReactionEntity(
    val message: String,
    val membre: String,
    val emoji: String,
)

/**
 * Réaction, suppression (version 4) ou modification (version 5) pas encore envoyée. Pas de clé
 * étrangère : la cible peut disparaître.
 */
@Entity(tableName = "operations_sortantes", indices = [Index(value = ["cible", "type"])])
data class OperationEntity(
    @PrimaryKey val id: String,
    val conversation: String,
    val cible: String,
    val type: String,
    val emoji: String?,
    @ColumnInfo(name = "cree_le") val creeLe: Instant,
    /** Nouveau texte d'une modification (version 5). */
    val texte: String? = null,
)

/**
 * Texte d'une note vocale, tiré sur ce téléphone à la demande (version 6). Jamais envoyé : il
 * reste dans cette base chiffrée et disparaît avec le message.
 */
@Entity(
    tableName = "transcriptions",
    foreignKeys = [
        ForeignKey(entity = MessageEntity::class, parentColumns = ["id"], childColumns = ["message"], onDelete = ForeignKey.CASCADE),
    ],
)
data class TranscriptionEntity(
    @PrimaryKey val message: String,
    val texte: String,
    @ColumnInfo(name = "cree_le") val creeLe: Instant,
)

/** Ligne des transcriptions d'une conversation. */
data class LigneTranscription(val message: String, val texte: String)

data class MessageComplet(
    @Embedded val message: MessageEntity,
    @Relation(parentColumn = "id", entityColumn = "message") val accuses: List<AccuseEntity>,
    @Relation(parentColumn = "id", entityColumn = "message") val reactions: List<ReactionEntity>,
)

/** Heures stockées en millisecondes depuis le 1er janvier 1970 (UTC). */
class ConvertisseursHeure {
    @TypeConverter
    fun versMillis(heure: Instant?): Long? = heure?.toEpochMilli()

    @TypeConverter
    fun depuisMillis(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}

/** Ligne du décompte des non lus. */
data class NonLusConversation(val conversation: String, val nombre: Int)

@Dao
interface MessageDao {
    @Transaction
    @Query("SELECT * FROM messages WHERE conversation = :conversation")
    fun observerConversation(conversation: String): Flow<List<MessageComplet>>

    @Transaction
    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun message(id: String): MessageComplet?

    @Transaction
    @Query("SELECT * FROM messages WHERE sortant = 1 AND etat_envoi = :etat ORDER BY cree_le")
    suspend fun parEtat(etat: String): List<MessageComplet>

    @Insert
    suspend fun inserer(message: MessageEntity)

    @Insert
    suspend fun insererAccuses(accuses: List<AccuseEntity>)

    @Upsert
    suspend fun enregistrerAccuse(accuse: AccuseEntity)

    @Insert
    suspend fun insererReactions(reactions: List<ReactionEntity>)

    @Query("DELETE FROM reactions WHERE message = :id")
    suspend fun supprimerReactions(id: String)

    @Query("UPDATE messages SET etat_envoi = :etat WHERE id = :id")
    suspend fun modifierEtatEnvoi(id: String, etat: String): Int

    @Query("UPDATE messages SET masque = 1, type = NULL, corps = NULL, reponse_a = NULL, $SANS_PIECE WHERE id = :id")
    suspend fun masquer(id: String): Int

    @Query("UPDATE messages SET corps = :corps, modifie_le = :modifieLe WHERE id = :id AND type = '${MessageEntity.TYPE_TEXTE}'")
    suspend fun modifierTexte(id: String, corps: String, modifieLe: Instant?): Int

    @Query("UPDATE messages SET piece_etat = :etat, piece_id_serveur = :idServeur WHERE id = :id AND piece_fichier IS NOT NULL")
    suspend fun modifierPiece(id: String, etat: String, idServeur: String?): Int

    @Transaction
    @Query("SELECT * FROM messages WHERE piece_etat = :etat ORDER BY cree_le")
    suspend fun parEtatPiece(etat: String): List<MessageComplet>

    @Query("SELECT piece_fichier FROM messages WHERE piece_fichier IS NOT NULL")
    suspend fun fichiersPieces(): List<String>

    @Query(
        "SELECT conversation, COUNT(*) AS nombre FROM messages " +
            "WHERE sortant = 0 AND lu_le IS NULL AND masque = 0 AND supprime_pour_tous = 0 GROUP BY conversation",
    )
    fun observerNonLus(): Flow<List<NonLusConversation>>

    @Query("UPDATE messages SET lu_le = :le WHERE id IN (:ids) AND sortant = 0 AND lu_le IS NULL")
    suspend fun marquerLus(ids: List<String>, le: Instant): Int

    @Query("UPDATE messages SET supprime_pour_tous = 1, type = NULL, corps = NULL, reponse_a = NULL, $SANS_PIECE WHERE id = :id")
    suspend fun effacerPourTous(id: String): Int

    @Insert
    suspend fun insererOperation(operation: OperationEntity)

    @Query("DELETE FROM operations_sortantes WHERE cible = :cible AND type = :type")
    suspend fun retirerOperations(cible: String, type: String)

    @Query("DELETE FROM operations_sortantes WHERE id = :id")
    suspend fun retirerOperation(id: String)

    @Query("SELECT * FROM operations_sortantes ORDER BY cree_le, id")
    suspend fun operations(): List<OperationEntity>

    @Query(
        "SELECT t.message, t.texte FROM transcriptions t JOIN messages m ON m.id = t.message " +
            "WHERE m.conversation = :conversation",
    )
    fun observerTranscriptions(conversation: String): Flow<List<LigneTranscription>>

    @Upsert
    suspend fun enregistrerTranscription(transcription: TranscriptionEntity)

    @Query("DELETE FROM transcriptions WHERE message = :id")
    suspend fun effacerTranscription(id: String)
}

/** Efface la pièce jointe d'un message supprimé ; le fichier part au prochain ménage. */
private const val SANS_PIECE = "piece_type = NULL, piece_mime = NULL, piece_taille = NULL, piece_cle = NULL, " +
    "piece_empreinte = NULL, piece_fichier = NULL, piece_etat = NULL, piece_id_serveur = NULL, " +
    "piece_duree_ms = NULL, piece_largeur = NULL, piece_hauteur = NULL, piece_vignette = NULL, piece_onde = NULL"

@Database(
    entities = [MessageEntity::class, AccuseEntity::class, ReactionEntity::class, OperationEntity::class, TranscriptionEntity::class],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = MigrationLecture::class),
        // Version 3 : colonnes de la pièce jointe, nulles pour les messages existants.
        AutoMigration(from = 2, to = 3),
        // Version 4 : file des réactions et suppressions à envoyer, vide au départ.
        AutoMigration(from = 3, to = 4),
        // Version 5 : modification d'un texte (date sur le message, nouveau texte dans la file).
        AutoMigration(from = 4, to = 5),
        // Version 6 : texte des notes vocales, tiré sur ce téléphone (table vide au départ).
        AutoMigration(from = 5, to = 6),
    ],
)
@TypeConverters(ConvertisseursHeure::class)
abstract class BaseMessagerie : RoomDatabase() {
    abstract fun messageDao(): MessageDao

    companion object {
        const val NOM = "cocooning_messagerie.db"

        /** Base chiffrée. La clé est préparée à la première ouverture, hors du fil principal. */
        fun creer(context: Context): BaseMessagerie =
            Room.databaseBuilder(context.applicationContext, BaseMessagerie::class.java, NOM)
                .openHelperFactory(BaseChiffree.fabrique(context, NOM))
                .addCallback(EffacementSur)
                .build()

        /** Accès à la base ouverte pour la sauvegarde (EF-CPT-08), sans exposer Room aux appelants. */
        fun pourSauvegarde(base: BaseMessagerie): () -> SupportSQLiteDatabase = { base.openHelper.writableDatabase }
    }
}

/**
 * Un texte remplacé ou supprimé est écrasé par des zéros dans le fichier de la base, au lieu de
 * rester dans une page libérée (`secure_delete`). Le réglage vaut par connexion : posé dans une
 * transaction, il touche la connexion d'écriture, la seule qui modifie des messages.
 */
internal object EffacementSur : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.beginTransaction()
        try {
            db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

/**
 * Version 2 : colonne `lu_le` des messages reçus. Les messages déjà là avant la mise à jour
 * sont tenus pour lus, à leur heure d'arrivée : la pastille ne s'allume pas sur tout l'historique.
 */
class MigrationLecture : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE messages SET lu_le = arrive_le WHERE sortant = 0")
    }
}

/** [SourceMessages] adossée à Room. */
class SourceMessagesRoom(private val base: BaseMessagerie) : SourceMessages {
    private val dao = base.messageDao()

    override fun observerConversation(conversation: IdConversation): Flow<List<Message>> =
        dao.observerConversation(conversation.valeur).map { liste -> liste.map { it.versDomaine() } }

    override suspend fun message(id: IdMessage): Message? = dao.message(id.valeur)?.versDomaine()

    override suspend fun enAttente(): List<Message> = dao.parEtat(EtatEnvoi.EnAttente.name).map { it.versDomaine() }

    override fun observerNonLus(): Flow<Map<IdConversation, Int>> =
        dao.observerNonLus().map { lignes -> lignes.associate { IdConversation(it.conversation) to it.nombre } }
            .distinctUntilChanged()

    override suspend fun marquerLus(ids: Collection<IdMessage>, le: Instant): Int =
        // SQLite limite le nombre de paramètres d'une requête : par lots de 500.
        ids.map { it.valeur }.distinct().chunked(500).sumOf { dao.marquerLus(it, le) }

    override suspend fun inserer(message: Message) = base.withTransaction {
        dao.inserer(message.versEntite())
        dao.insererAccuses(message.accuses.map { it.versEntite(message.id) })
        dao.insererReactions(message.reactions.map { it.versEntite(message.id) })
    }

    override suspend fun modifierEtatEnvoi(id: IdMessage, etat: EtatEnvoi) =
        verifier(dao.modifierEtatEnvoi(id.valeur, etat.name), id)

    override suspend fun enregistrerAccuse(id: IdMessage, accuse: Accuse) = dao.enregistrerAccuse(accuse.versEntite(id))

    override suspend fun remplacerReactions(id: IdMessage, reactions: List<Reaction>) = base.withTransaction {
        dao.supprimerReactions(id.valeur)
        dao.insererReactions(reactions.map { it.versEntite(id) })
    }

    override suspend fun masquer(id: IdMessage) = base.withTransaction {
        verifier(dao.masquer(id.valeur), id)
        dao.supprimerReactions(id.valeur)
        dao.effacerTranscription(id.valeur)
    }

    override suspend fun effacerPourTous(id: IdMessage) = base.withTransaction {
        verifier(dao.effacerPourTous(id.valeur), id)
        dao.supprimerReactions(id.valeur)
        dao.effacerTranscription(id.valeur)
    }

    override suspend fun modifierTexte(id: IdMessage, corps: String, modifieLe: Instant?) =
        verifier(dao.modifierTexte(id.valeur, corps, modifieLe), id)

    /** Recopie le journal dans la base et le vide : les anciennes pages n'y restent pas. */
    override suspend fun oublierAnciensContenus() {
        base.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    }

    override suspend fun modifierPiece(id: IdMessage, etat: EtatPieceJointe, idServeur: String?) =
        verifier(dao.modifierPiece(id.valeur, etat.name, idServeur), id)

    override suspend fun parEtatPiece(etat: EtatPieceJointe): List<Message> = dao.parEtatPiece(etat.name).map { it.versDomaine() }

    override suspend fun fichiersPieces(): Set<String> = dao.fichiersPieces().toSet()

    override suspend fun ajouterOperation(operation: OperationSortante) = base.withTransaction {
        if (operation.type == TypeOperation.Suppression) {
            // Supprimé pour les deux : un nouveau texte en attente n'a plus à partir.
            dao.retirerOperations(operation.cible.valeur, TypeOperation.Modification.name)
        } else {
            dao.retirerOperations(operation.cible.valeur, operation.type.name)
        }
        dao.insererOperation(
            OperationEntity(
                operation.id.valeur, operation.conversation.valeur, operation.cible.valeur,
                operation.type.name, operation.emoji, operation.creeLe, operation.texte,
            ),
        )
    }

    override suspend fun operationsEnAttente(): List<OperationSortante> = dao.operations().mapNotNull { o ->
        val type = TypeOperation.entries.firstOrNull { it.name == o.type } ?: return@mapNotNull null
        OperationSortante(IdMessage(o.id), IdConversation(o.conversation), IdMessage(o.cible), type, o.emoji, o.creeLe, o.texte)
    }

    override suspend fun retirerOperation(id: IdMessage) = dao.retirerOperation(id.valeur)

    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = base.withTransaction { bloc() }

    private fun verifier(lignes: Int, id: IdMessage) = check(lignes == 1) { "Message inconnu : ${id.valeur}" }
}

private fun MessageComplet.versDomaine() = Message(
    id = IdMessage(message.id),
    conversation = IdConversation(message.conversation),
    auteur = IdMembre(message.auteur),
    sortant = message.sortant,
    contenu = when (message.type) {
        MessageEntity.TYPE_TEXTE -> ContenuMessage.Texte(message.corps.orEmpty())
        MessageEntity.TYPE_MEDIA -> message.piece?.versDomaine()?.let(ContenuMessage::Media)
        else -> null
    },
    reponseA = message.reponseA?.let(::IdMessage),
    creeLe = message.creeLe,
    arriveLe = message.arriveLe,
    etatEnvoi = EtatEnvoi.valueOf(message.etatEnvoi),
    accuses = accuses.sortedBy { it.destinataire }.map { Accuse(IdMembre(it.destinataire), it.recuLe, it.luLe) },
    reactions = reactions.sortedBy { it.membre }.map { Reaction(IdMembre(it.membre), it.emoji) },
    supprimePourTous = message.supprimePourTous,
    masque = message.masque,
    luLe = message.luLe,
    modifieLe = message.modifieLe,
)

private fun Message.versEntite() = MessageEntity(
    id = id.valeur,
    conversation = conversation.valeur,
    auteur = auteur.valeur,
    sortant = sortant,
    type = when (contenu) {
        is ContenuMessage.Texte -> MessageEntity.TYPE_TEXTE
        is ContenuMessage.Media -> MessageEntity.TYPE_MEDIA
        null -> null
    },
    corps = (contenu as? ContenuMessage.Texte)?.corps,
    piece = (contenu as? ContenuMessage.Media)?.piece?.versEntite(),
    reponseA = reponseA?.valeur,
    creeLe = creeLe,
    arriveLe = arriveLe,
    etatEnvoi = etatEnvoi.name,
    supprimePourTous = supprimePourTous,
    masque = masque,
    luLe = luLe,
    modifieLe = modifieLe,
)

private fun PieceJointeEntity.versDomaine(): PieceJointe? {
    val genre = type?.let { t -> TypeMedia.entries.firstOrNull { it.name == t } } ?: return null
    return PieceJointe(
        type = genre,
        mime = mime ?: return null,
        taille = taille ?: return null,
        cle = cle ?: return null,
        empreinte = empreinte ?: return null,
        fichier = fichier ?: return null,
        etat = etat?.let { e -> EtatPieceJointe.entries.firstOrNull { it.name == e } } ?: EtatPieceJointe.Indisponible,
        idServeur = idServeur,
        dureeMs = dureeMs ?: 0,
        largeur = largeur ?: 0,
        hauteur = hauteur ?: 0,
        vignette = vignette,
        onde = onde,
    )
}

private fun PieceJointe.versEntite() = PieceJointeEntity(
    type.name, mime, taille, cle, empreinte, fichier, etat.name, idServeur, dureeMs, largeur, hauteur, vignette, onde,
)

private fun Accuse.versEntite(message: IdMessage) = AccuseEntity(message.valeur, destinataire.valeur, recuLe, luLe)

private fun Reaction.versEntite(message: IdMessage) = ReactionEntity(message.valeur, membre.valeur, emoji)

/** [SourceTranscriptions] adossée à la même base Room que les messages. */
class SourceTranscriptionsRoom(base: BaseMessagerie) : SourceTranscriptions {
    private val dao = base.messageDao()

    override fun observer(conversation: IdConversation): Flow<Map<IdMessage, String>> =
        dao.observerTranscriptions(conversation.valeur)
            .map { lignes -> lignes.associate { IdMessage(it.message) to it.texte } }
            .distinctUntilChanged()

    override suspend fun enregistrer(id: IdMessage, texte: String, le: Instant) {
        // Le message a pu être supprimé pendant la transcription : la clé étrangère refuse alors la ligne.
        if (dao.message(id.valeur)?.message?.type != MessageEntity.TYPE_MEDIA) return
        dao.enregistrerTranscription(TranscriptionEntity(id.valeur, texte, le))
    }

    override suspend fun effacer(id: IdMessage) = dao.effacerTranscription(id.valeur)
}
