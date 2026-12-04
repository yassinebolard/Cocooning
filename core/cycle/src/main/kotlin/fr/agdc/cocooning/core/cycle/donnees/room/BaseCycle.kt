package fr.agdc.cocooning.core.cycle.donnees.room

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.Contraception
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.Sommeil
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.donnees.JournalCycle
import fr.agdc.cocooning.core.cycle.donnees.SourceCycles
import fr.agdc.cocooning.core.securite.BaseChiffree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/*
 * Stockage local du cycle avec Room et SQLCipher (ENF-SEC-04, cahier des charges section 7).
 * La base est chiffrée sur le téléphone de madame ; sa clé est protégée par l'Android Keystore
 * (voir [BaseChiffree]). Une base en clair laissée par une version précédente est chiffrée
 * à la première ouverture, sans perte.
 */

@Entity(tableName = "cycles", indices = [Index(value = ["debut"], unique = true)])
data class CycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debut: LocalDate,
    @ColumnInfo(name = "fin_regles") val finRegles: LocalDate?,
)

/** Une seule ligne, d'identifiant [UNIQUE]. */
@Entity(tableName = "parametres_cycle")
data class ParametresCycleEntity(
    @PrimaryKey val id: Int = UNIQUE,
    @ColumnInfo(name = "duree_cycle") val dureeCycle: Int,
    @ColumnInfo(name = "duree_regles") val dureeRegles: Int,
    /** Nom de la valeur de [Contraception], nul si madame n'a rien indiqué. Ajouté en version 2. */
    val contraception: String? = null,
    /** Nom de la valeur de [fr.agdc.cocooning.core.cycle.domaine.ModePause], nul hors pause. Ajouté en version 6. */
    val pause: String? = null,
    /** Premier jour de la pause, en jours depuis 1970. Ajouté en version 6. */
    @ColumnInfo(name = "pause_depuis") val pauseDepuis: Long? = null,
    /** Mode « projet bébé » (EF-CYC-15). Ajouté en version 7. */
    @ColumnInfo(name = "projet_bebe", defaultValue = "0") val projetBebe: Boolean = false,
) {
    companion object {
        const val UNIQUE = 0
    }
}

/**
 * Réponses d'un jour au questionnaire (EF-CYC-06). Les ensembles sont rangés en noms séparés par
 * des virgules : ils sont courts, et un nom inconnu (version plus récente) est ignoré à la lecture.
 * Ajoutée en version 3.
 */
@Entity(tableName = "journees")
data class JourneeEntity(
    @PrimaryKey val date: LocalDate,
    val humeur: Int?,
    val emotions: String,
    val energie: Int?,
    val sommeil: String?,
    val douleurs: String,
    @ColumnInfo(name = "intensite_douleur") val intensiteDouleur: Int?,
    /** Nom de la valeur d'[Antidouleur], nul sans réponse. Ajoutée en version 5. */
    val antidouleur: String? = null,
    val flux: String?,
    val caillots: Boolean,
    val corps: String,
    val concentration: String?,
    /** Centièmes de degré. */
    val temperature: Int?,
    val glaire: String?,
    @ColumnInfo(name = "test_lh") val testLh: String?,
    /** Codes des besoins du jour, séparés par des virgules. Ajoutée en version 4 (voir [BaseCycle.MIGRATION_3_4]). */
    @ColumnInfo(defaultValue = "''") val besoins: String,
    val passee: Boolean,
)

/** Réglages du questionnaire, une seule ligne d'identifiant [ParametresCycleEntity.UNIQUE]. Ajoutée en version 3. */
@Entity(tableName = "reglages_questionnaire")
data class ReglagesQuestionnaireEntity(
    @PrimaryKey val id: Int = ParametresCycleEntity.UNIQUE,
    val rappel: Boolean,
    @ColumnInfo(name = "heure_rappel") val heureRappel: Int,
    @ColumnInfo(name = "en_pause") val enPause: Boolean,
    @ColumnInfo(name = "signes_ovulation") val signesOvulation: Boolean,
)

/**
 * Mémoire des cartes des signaux médicaux (EF-CYC-11), une seule ligne d'identifiant
 * [ParametresCycleEntity.UNIQUE]. Ajoutée en version 5.
 *
 * @param signauxMasques noms des [SignalMedical] masqués, séparés par des virgules.
 * @param detresseVueLe jour où la carte du 3114 a été montrée pour la dernière fois.
 */
@Entity(tableName = "memo_signaux")
data class MemoSignauxEntity(
    @PrimaryKey val id: Int = ParametresCycleEntity.UNIQUE,
    @ColumnInfo(name = "signaux_masques") val signauxMasques: String?,
    @ColumnInfo(name = "detresse_vue_le") val detresseVueLe: LocalDate?,
)

/** Les dates sont stockées en nombre de jours depuis le 1er janvier 1970 : pas de fuseau, tri naturel. */
class ConvertisseursDate {
    @TypeConverter
    fun versJours(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun depuisJours(jours: Long?): LocalDate? = jours?.let(LocalDate::ofEpochDay)
}

@Dao
interface CycleDao {
    @Query("SELECT * FROM cycles ORDER BY debut")
    fun observerCycles(): Flow<List<CycleEntity>>

    @Query("SELECT * FROM cycles ORDER BY debut")
    suspend fun cycles(): List<CycleEntity>

    @Insert
    suspend fun inserer(cycle: CycleEntity): Long

    @Update
    suspend fun modifier(cycle: CycleEntity)

    @Query("DELETE FROM cycles WHERE id = :id")
    suspend fun supprimer(id: Long)

    @Query("SELECT * FROM parametres_cycle WHERE id = ${ParametresCycleEntity.UNIQUE}")
    fun observerParametres(): Flow<ParametresCycleEntity?>

    @Query("SELECT * FROM parametres_cycle WHERE id = ${ParametresCycleEntity.UNIQUE}")
    suspend fun parametres(): ParametresCycleEntity?

    @Upsert
    suspend fun enregistrerParametres(parametres: ParametresCycleEntity)

    @Query("SELECT * FROM journees ORDER BY date")
    fun observerJournees(): Flow<List<JourneeEntity>>

    @Query("SELECT * FROM journees WHERE date = :date")
    fun observerJournee(date: LocalDate): Flow<JourneeEntity?>

    @Query("SELECT * FROM journees WHERE date = :date")
    suspend fun journee(date: LocalDate): JourneeEntity?

    @Upsert
    suspend fun enregistrerJournee(journee: JourneeEntity)

    @Query("DELETE FROM journees WHERE date = :date")
    suspend fun effacerJournee(date: LocalDate)

    @Query("SELECT * FROM reglages_questionnaire WHERE id = ${ParametresCycleEntity.UNIQUE}")
    fun observerReglagesQuestionnaire(): Flow<ReglagesQuestionnaireEntity?>

    @Query("SELECT * FROM reglages_questionnaire WHERE id = ${ParametresCycleEntity.UNIQUE}")
    suspend fun reglagesQuestionnaire(): ReglagesQuestionnaireEntity?

    @Upsert
    suspend fun enregistrerReglagesQuestionnaire(reglages: ReglagesQuestionnaireEntity)

    @Query("SELECT * FROM memo_signaux WHERE id = ${ParametresCycleEntity.UNIQUE}")
    fun observerMemoSignaux(): Flow<MemoSignauxEntity?>

    @Query("SELECT * FROM memo_signaux WHERE id = ${ParametresCycleEntity.UNIQUE}")
    suspend fun memoSignaux(): MemoSignauxEntity?

    @Upsert
    suspend fun enregistrerMemoSignaux(memo: MemoSignauxEntity)
}

@Database(
    entities = [
        CycleEntity::class, ParametresCycleEntity::class, JourneeEntity::class, ReglagesQuestionnaireEntity::class,
        MemoSignauxEntity::class,
    ],
    version = 7,
    exportSchema = true,
    // 3 vers 4 : migration écrite à la main ([MIGRATION_3_4]). 4 vers 5 : signaux médicaux (EF-CYC-11).
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7)],
)
@TypeConverters(ConvertisseursDate::class)
abstract class BaseCycle : RoomDatabase() {
    abstract fun cycleDao(): CycleDao

    companion object {
        const val NOM = "cocooning_cycle.db"

        /** Table `journees` de la version 4, identique à celle que Room crée sur une installation neuve. */
        private const val CREATION_JOURNEES_V4 =
            "CREATE TABLE IF NOT EXISTS `journees_v4` (`date` INTEGER NOT NULL, `humeur` INTEGER, " +
                "`emotions` TEXT NOT NULL, `energie` INTEGER, `sommeil` TEXT, `douleurs` TEXT NOT NULL, " +
                "`intensite_douleur` INTEGER, `flux` TEXT, `caillots` INTEGER NOT NULL, `corps` TEXT NOT NULL, " +
                "`concentration` TEXT, `temperature` INTEGER, `glaire` TEXT, `test_lh` TEXT, " +
                "`besoins` TEXT NOT NULL DEFAULT '', `passee` INTEGER NOT NULL, PRIMARY KEY(`date`))"

        private const val COLONNES_COMMUNES =
            "`date`, `humeur`, `emotions`, `energie`, `sommeil`, `douleurs`, `intensite_douleur`, `flux`, " +
                "`caillots`, `corps`, `concentration`, `temperature`, `glaire`, `test_lh`, `passee`"

        /**
         * Colonne `besoins` de la table `journees`. Deux bases différentes portent le numéro 3 : celle du
         * questionnaire (sans `besoins`) et celle installée après l'ajout des besoins, quand le schéma 3 a été
         * régénéré au lieu de passer en 4 (avec `besoins`, sans valeur par défaut). La table est refaite dans
         * les deux cas, en gardant les besoins s'ils existent : le résultat est le même partout.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val aBesoins = db.query("PRAGMA table_info(`journees`)").use { curseur ->
                    val nom = curseur.getColumnIndexOrThrow("name")
                    generateSequence { if (curseur.moveToNext()) curseur.getString(nom) else null }.any { it == "besoins" }
                }
                val besoins = if (aBesoins) "COALESCE(`besoins`, '')" else "''"
                db.execSQL(CREATION_JOURNEES_V4)
                db.execSQL(
                    "INSERT INTO `journees_v4` ($COLONNES_COMMUNES, `besoins`) " +
                        "SELECT $COLONNES_COMMUNES, $besoins FROM `journees`",
                )
                db.execSQL("DROP TABLE `journees`")
                db.execSQL("ALTER TABLE `journees_v4` RENAME TO `journees`")
            }
        }

        /** Base chiffrée. La clé est préparée à la première ouverture, hors du fil principal. */
        fun creer(context: Context): BaseCycle =
            Room.databaseBuilder(context.applicationContext, BaseCycle::class.java, NOM)
                .openHelperFactory(BaseChiffree.fabrique(context, NOM))
                .addMigrations(MIGRATION_3_4)
                .build()

        /** Accès à la base ouverte pour la sauvegarde (EF-CPT-08), sans exposer Room aux appelants. */
        fun pourSauvegarde(base: BaseCycle): () -> SupportSQLiteDatabase = { base.openHelper.writableDatabase }
    }
}

/** [SourceCycles] adossée à Room. */
class SourceCyclesRoom(private val base: BaseCycle) : SourceCycles {
    private val dao = base.cycleDao()

    override fun observerCycles(): Flow<List<CycleSaisi>> = dao.observerCycles().map { liste -> liste.map { it.versDomaine() } }
    override fun observerParametres(): Flow<ParametresCycle?> = dao.observerParametres().map { it?.versDomaine() }
    override suspend fun cycles(): List<CycleSaisi> = dao.cycles().map { it.versDomaine() }
    override suspend fun parametres(): ParametresCycle? = dao.parametres()?.versDomaine()
    override suspend fun ajouter(debut: LocalDate): Long = dao.inserer(CycleEntity(debut = debut, finRegles = null))
    override suspend fun modifier(cycle: CycleSaisi) = dao.modifier(CycleEntity(cycle.id, cycle.debut, cycle.finRegles))
    override suspend fun supprimer(cycleId: Long) = dao.supprimer(cycleId)

    override suspend fun enregistrerParametres(parametres: ParametresCycle) =
        dao.enregistrerParametres(
            ParametresCycleEntity(
                dureeCycle = parametres.dureeCycle,
                dureeRegles = parametres.dureeRegles,
                contraception = parametres.contraception?.name,
                pause = parametres.pause?.mode?.name,
                pauseDepuis = parametres.pause?.depuis?.toEpochDay(),
                projetBebe = parametres.projetBebe,
            ),
        )

    override suspend fun <R> enTransaction(bloc: suspend () -> R): R = base.withTransaction { bloc() }
}

private fun CycleEntity.versDomaine() = CycleSaisi(id, debut, finRegles)

private fun ParametresCycleEntity.versDomaine() = ParametresCycle(
    dureeCycle = dureeCycle,
    dureeRegles = dureeRegles,
    contraception = Contraception.entries.firstOrNull { it.name == contraception },
    pause = ModePause.entries.firstOrNull { it.name == pause }?.let { mode ->
        PauseSuivi(mode, pauseDepuis?.let(LocalDate::ofEpochDay) ?: LocalDate.now())
    },
    projetBebe = projetBebe,
)

/** [JournalCycle] adossé à Room, dans la même base chiffrée que les cycles. */
class JournalCycleRoom(base: BaseCycle) : JournalCycle {
    private val dao = base.cycleDao()

    override fun journees(): Flow<List<Journee>> = dao.observerJournees().map { liste -> liste.map { it.versDomaine() } }
    override fun journee(date: LocalDate): Flow<Journee?> = dao.observerJournee(date).map { it?.versDomaine() }
    override suspend fun journeeDu(date: LocalDate): Journee? = dao.journee(date)?.versDomaine()

    override suspend fun enregistrer(journee: Journee) {
        val bornee = journee.bornee()
        if (bornee.remplie || bornee.passee) dao.enregistrerJournee(bornee.versEntite()) else dao.effacerJournee(bornee.date)
    }

    override fun reglages(): Flow<ReglagesQuestionnaire> =
        dao.observerReglagesQuestionnaire().map { it?.versDomaine() ?: ReglagesQuestionnaire() }

    override suspend fun reglagesActuels(): ReglagesQuestionnaire =
        dao.reglagesQuestionnaire()?.versDomaine() ?: ReglagesQuestionnaire()

    override suspend fun enregistrerReglages(reglages: ReglagesQuestionnaire) =
        dao.enregistrerReglagesQuestionnaire(
            ReglagesQuestionnaireEntity(
                rappel = reglages.rappel,
                heureRappel = reglages.heureRappel,
                enPause = reglages.enPause,
                signesOvulation = reglages.signesOvulation,
            ),
        )

    override fun signauxMasques(): Flow<Set<SignalMedical>?> =
        dao.observerMemoSignaux().map { memo -> memo?.signauxMasques?.let { ensemble<SignalMedical>(it) } }

    override suspend fun masquerSignaux(signaux: Set<SignalMedical>) {
        val memo = dao.memoSignaux()
        dao.enregistrerMemoSignaux(MemoSignauxEntity(signauxMasques = signaux.enTexte(), detresseVueLe = memo?.detresseVueLe))
    }

    override suspend fun detresseVueLe(): LocalDate? = dao.memoSignaux()?.detresseVueLe

    override suspend fun noterDetresseVue(le: LocalDate) {
        val memo = dao.memoSignaux()
        dao.enregistrerMemoSignaux(MemoSignauxEntity(signauxMasques = memo?.signauxMasques, detresseVueLe = le))
    }
}

private fun ReglagesQuestionnaireEntity.versDomaine() = ReglagesQuestionnaire(rappel, heureRappel, enPause, signesOvulation)

private fun Set<Enum<*>>.enTexte(): String = joinToString(",") { it.name }

private inline fun <reified E : Enum<E>> enumOuNul(nom: String?): E? = nom?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

private inline fun <reified E : Enum<E>> ensemble(texte: String): Set<E> =
    texte.split(',').mapNotNull { enumOuNul<E>(it) }.toSet()

private fun Journee.versEntite() = JourneeEntity(
    date = date,
    humeur = humeur?.niveau,
    emotions = emotions.enTexte(),
    energie = energie,
    sommeil = sommeil?.name,
    douleurs = douleurs.enTexte(),
    intensiteDouleur = intensiteDouleur,
    antidouleur = antidouleur?.name,
    flux = flux?.name,
    caillots = caillots,
    corps = corps.enTexte(),
    concentration = concentration?.name,
    temperature = temperature,
    glaire = glaire?.name,
    testLh = testLh?.name,
    besoins = besoins.joinToString(","),
    passee = passee,
)

private fun JourneeEntity.versDomaine() = Journee(
    date = date,
    humeur = Humeur.entries.firstOrNull { it.niveau == humeur },
    emotions = ensemble<Emotion>(emotions),
    energie = energie,
    sommeil = enumOuNul<Sommeil>(sommeil),
    douleurs = ensemble<ZoneDouleur>(douleurs),
    intensiteDouleur = intensiteDouleur,
    antidouleur = enumOuNul<Antidouleur>(antidouleur),
    flux = enumOuNul<Flux>(flux),
    caillots = caillots,
    corps = ensemble<SigneCorps>(corps),
    concentration = enumOuNul<Concentration>(concentration),
    temperature = temperature,
    glaire = enumOuNul<Glaire>(glaire),
    testLh = enumOuNul<TestLh>(testLh),
    besoins = besoins.split(',').filter { it.isNotBlank() }.toSet(),
    passee = passee,
)
