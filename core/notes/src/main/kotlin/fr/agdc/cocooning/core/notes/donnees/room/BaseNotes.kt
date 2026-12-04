package fr.agdc.cocooning.core.notes.donnees.room

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.agdc.cocooning.core.notes.domaine.DocumentDossier
import fr.agdc.cocooning.core.notes.domaine.DocumentNote
import fr.agdc.cocooning.core.notes.donnees.Flux
import fr.agdc.cocooning.core.notes.donnees.FormatCarnet
import fr.agdc.cocooning.core.notes.donnees.Rangee
import fr.agdc.cocooning.core.notes.donnees.SourceNotes
import fr.agdc.cocooning.core.securite.BaseChiffree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/*
 * Stockage local des notes avec Room et SQLCipher (ENF-SEC-04). Depuis la version 3, notes et
 * dossiers vivent dans la table `carnet` au format 2 (ADR 0006), un document JSON fusionnable par
 * ligne ; quelques colonnes en sont tirées pour trier sans tout relire, deux autres servent la
 * synchro. L'ancienne table `notes` (format 1) n'est plus écrite : elle reste telle qu'elle était
 * avant la migration, en secours, jusqu'à un lot suivant.
 */

/** Ancienne table du format 1, gardée en secours. */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    /** DocumentNoteV1 en JSON. */
    val document: String,
    val supprimee: Boolean,
    @ColumnInfo(name = "modifiee_le") val modifieeLe: Long,
    @ColumnInfo(name = "a_envoyer", defaultValue = "1") val aEnvoyer: Boolean = true,
    @ColumnInfo(name = "seq_serveur", defaultValue = "0") val seqServeur: Long = 0,
)

/** Version 3. Une note ou un dossier du carnet partagé (format 2). */
@Entity(tableName = "carnet", indices = [Index("genre")])
data class CarnetEntity(
    @PrimaryKey val id: String,
    /** « note » ou « dossier ». */
    val genre: String,
    /** ObjetCarnet en JSON. */
    val document: String,
    val supprimee: Boolean,
    @ColumnInfo(name = "modifiee_le") val modifieeLe: Long,
    @ColumnInfo(name = "a_envoyer") val aEnvoyer: Boolean,
    /** Numéro de la version du serveur (`/v1/notes2`) sur laquelle repose l'objet, 0 si aucune. */
    @ColumnInfo(name = "seq_serveur") val seqServeur: Long,
)

/** Une ligne par flux relevé sur le serveur : 0 pour l'ancienne table, 1 pour le carnet. */
@Entity(tableName = "etat_synchro_notes")
data class EtatSynchroEntity(
    @PrimaryKey val id: Int,
    val curseur: Long,
)

private val Flux.ligne: Int get() = when (this) {
    Flux.Ancien -> 0
    Flux.Carnet -> 1
}

@Dao
interface NotesDao {
    @Query("SELECT * FROM carnet WHERE genre = '${FormatCarnet.GENRE_NOTE}' ORDER BY modifiee_le DESC")
    fun observerNotes(): Flow<List<CarnetEntity>>

    @Query("SELECT * FROM carnet WHERE genre = '${FormatCarnet.GENRE_NOTE}'")
    suspend fun notes(): List<CarnetEntity>

    @Query("SELECT * FROM carnet WHERE genre = '${FormatCarnet.GENRE_DOSSIER}'")
    fun observerDossiers(): Flow<List<CarnetEntity>>

    @Query("SELECT * FROM carnet WHERE id = :id")
    fun observerObjet(id: String): Flow<CarnetEntity?>

    @Query("SELECT * FROM carnet WHERE id = :id")
    suspend fun objet(id: String): CarnetEntity?

    @Query("SELECT * FROM carnet WHERE a_envoyer = 1 ORDER BY modifiee_le")
    suspend fun aEnvoyer(): List<CarnetEntity>

    @Upsert
    suspend fun enregistrer(objet: CarnetEntity)

    @Query("SELECT curseur FROM etat_synchro_notes WHERE id = :ligne")
    suspend fun curseur(ligne: Int): Long?

    @Upsert
    suspend fun ecrireEtat(etat: EtatSynchroEntity)
}

/**
 * Passage au format 2 (version 2 vers 3) : chaque note de l'ancienne table est convertie dans
 * `carnet`, dans la même transaction que la création de la table, de façon déterministe
 * (FormatCarnet.convertirAnciennes) : les deux téléphones obtiennent les mêmes documents. Tout
 * part au serveur à la synchro suivante ; l'ancienne table n'est pas touchée.
 */
class ConversionFormat2 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        val documents = buildList {
            db.query("SELECT document FROM notes").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        for (ligne in FormatCarnet.convertirAnciennes(documents)) {
            db.execSQL(
                "INSERT OR IGNORE INTO carnet(id, genre, document, supprimee, modifiee_le, a_envoyer, seq_serveur) VALUES (?, ?, ?, ?, ?, 1, 0)",
                arrayOf<Any>(ligne.id, ligne.genre, ligne.document, if (ligne.supprimee) 1 else 0, ligne.modifieeLe),
            )
        }
    }
}

@Database(
    entities = [NoteEntity::class, CarnetEntity::class, EtatSynchroEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = ConversionFormat2::class),
    ],
)
abstract class BaseNotes : RoomDatabase() {
    abstract fun notesDao(): NotesDao

    companion object {
        const val NOM = "cocooning_notes.db"

        /** Base chiffrée. La clé est préparée à la première ouverture, hors du fil principal. */
        fun creer(context: Context): BaseNotes =
            Room.databaseBuilder(context.applicationContext, BaseNotes::class.java, NOM)
                .openHelperFactory(BaseChiffree.fabrique(context, NOM))
                .build()

        /** Accès à la base ouverte pour la sauvegarde (EF-CPT-08), sans exposer Room aux appelants. */
        fun pourSauvegarde(base: BaseNotes): () -> SupportSQLiteDatabase = { base.openHelper.writableDatabase }
    }
}

/** [SourceNotes] adossée à Room. */
class SourceNotesRoom(private val base: BaseNotes) : SourceNotes {
    private val dao = base.notesDao()

    override fun observerNotes(): Flow<List<DocumentNote>> =
        dao.observerNotes().map { liste -> liste.mapNotNull { it.lire() as? DocumentNote } }

    override fun observerNote(id: String): Flow<DocumentNote?> = dao.observerObjet(id).map { it?.lire() as? DocumentNote }

    override fun observerDossiers(): Flow<List<DocumentDossier>> =
        dao.observerDossiers().map { liste -> liste.mapNotNull { it.lire() as? DocumentDossier } }

    override suspend fun objet(id: String): Rangee? = dao.objet(id)?.rangee()

    override suspend fun aEnvoyer(): List<Rangee> = dao.aEnvoyer().mapNotNull { it.rangee() }

    override suspend fun notes(): List<DocumentNote> = dao.notes().mapNotNull { it.lire() as? DocumentNote }

    override suspend fun enregistrer(rangee: Rangee) {
        val ligne = FormatCarnet.ligne(rangee.objet)
        dao.enregistrer(
            CarnetEntity(
                id = ligne.id,
                genre = ligne.genre,
                document = ligne.document,
                supprimee = ligne.supprimee,
                modifieeLe = ligne.modifieeLe,
                aEnvoyer = rangee.aEnvoyer,
                seqServeur = rangee.seqServeur,
            ),
        )
    }

    override suspend fun curseur(flux: Flux): Long = dao.curseur(flux.ligne) ?: 0L

    override suspend fun ecrireCurseur(flux: Flux, curseur: Long) = dao.ecrireEtat(EtatSynchroEntity(flux.ligne, curseur))

    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = base.withTransaction { bloc() }

    private fun CarnetEntity.lire() = FormatCarnet.decoder(document)

    private fun CarnetEntity.rangee(): Rangee? = lire()?.let { Rangee(it, seqServeur, aEnvoyer) }
}
