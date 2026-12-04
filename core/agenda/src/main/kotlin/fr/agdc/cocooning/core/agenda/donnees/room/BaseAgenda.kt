package fr.agdc.cocooning.core.agenda.donnees.room

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.agdc.cocooning.core.agenda.domaine.DocumentEvenement
import fr.agdc.cocooning.core.agenda.donnees.EvenementRange
import fr.agdc.cocooning.core.agenda.donnees.SourceAgenda
import fr.agdc.cocooning.core.securite.BaseChiffree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/*
 * Stockage local du calendrier avec Room et SQLCipher (ENF-SEC-04), comme les notes : chaque
 * évènement est rangé tel qu'il s'échange (document JSON fusionnable), plus ce que la synchro
 * et le partage en savent.
 */

@Entity(tableName = "evenements")
data class EvenementEntity(
    @PrimaryKey val id: String,
    /** [DocumentEvenement] en JSON. */
    val document: String,
    val supprime: Boolean,
    @ColumnInfo(name = "modifie_le") val modifieLe: Long,
    @ColumnInfo(name = "a_envoyer") val aEnvoyer: Boolean,
    @ColumnInfo(name = "seq_serveur") val seqServeur: Long,
    /** Gardé sur ce téléphone, jamais envoyé. */
    val prive: Boolean,
)

/** Une seule ligne : où en est la relève du calendrier sur le serveur. */
@Entity(tableName = "etat_synchro_agenda")
data class EtatSynchroAgendaEntity(
    @PrimaryKey val id: Int = UNIQUE,
    val curseur: Long,
) {
    companion object {
        const val UNIQUE = 0
    }
}

@Dao
interface AgendaDao {
    @Query("SELECT * FROM evenements")
    fun observer(): Flow<List<EvenementEntity>>

    @Query("SELECT * FROM evenements WHERE id = :id")
    fun observer(id: String): Flow<EvenementEntity?>

    @Query("SELECT * FROM evenements WHERE id = :id")
    suspend fun evenement(id: String): EvenementEntity?

    @Query("SELECT * FROM evenements WHERE a_envoyer = 1 AND prive = 0 ORDER BY modifie_le")
    suspend fun aEnvoyer(): List<EvenementEntity>

    @Upsert
    suspend fun enregistrer(evenement: EvenementEntity)

    @Query("SELECT curseur FROM etat_synchro_agenda WHERE id = ${EtatSynchroAgendaEntity.UNIQUE}")
    suspend fun curseur(): Long?

    @Upsert
    suspend fun ecrireEtat(etat: EtatSynchroAgendaEntity)
}

@Database(entities = [EvenementEntity::class, EtatSynchroAgendaEntity::class], version = 1, exportSchema = true)
abstract class BaseAgenda : RoomDatabase() {
    abstract fun agendaDao(): AgendaDao

    companion object {
        const val NOM = "cocooning_agenda.db"

        fun creer(context: Context): BaseAgenda =
            Room.databaseBuilder(context.applicationContext, BaseAgenda::class.java, NOM)
                .openHelperFactory(BaseChiffree.fabrique(context, NOM))
                .build()

        /** Accès à la base ouverte pour la sauvegarde (EF-CPT-08). */
        fun pourSauvegarde(base: BaseAgenda): () -> SupportSQLiteDatabase = { base.openHelper.writableDatabase }
    }
}

/** [SourceAgenda] adossée à Room. */
class SourceAgendaRoom(private val base: BaseAgenda) : SourceAgenda {
    private val dao = base.agendaDao()

    override fun observerDocuments(): Flow<List<EvenementRange>> = dao.observer().map { liste -> liste.mapNotNull { it.rangee() } }
    override fun observerDocument(id: String): Flow<EvenementRange?> = dao.observer(id).map { it?.rangee() }
    override suspend fun evenement(id: String): EvenementRange? = dao.evenement(id)?.rangee()
    override suspend fun aEnvoyer(): List<EvenementRange> = dao.aEnvoyer().mapNotNull { it.rangee() }

    override suspend fun enregistrer(evenement: EvenementRange) = dao.enregistrer(
        EvenementEntity(
            id = evenement.document.id,
            document = json.encodeToString(DocumentEvenement.serializer(), evenement.document),
            supprime = evenement.document.supprime.valeur,
            modifieLe = evenement.document.derniereModification.temps,
            aEnvoyer = evenement.aEnvoyer,
            seqServeur = evenement.seqServeur,
            prive = evenement.prive,
        ),
    )

    override suspend fun curseur(): Long = dao.curseur() ?: 0L
    override suspend fun ecrireCurseur(curseur: Long) = dao.ecrireEtat(EtatSynchroAgendaEntity(curseur = curseur))
    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = base.withTransaction { bloc() }

    private fun EvenementEntity.rangee(): EvenementRange? =
        runCatching { json.decodeFromString(DocumentEvenement.serializer(), document) }.getOrNull()
            ?.let { EvenementRange(it, seqServeur, aEnvoyer, prive) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
