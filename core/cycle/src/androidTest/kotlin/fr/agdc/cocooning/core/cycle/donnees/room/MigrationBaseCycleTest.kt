package fr.agdc.cocooning.core.cycle.donnees.room

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Migrations de la base du cycle. Sans SQLCipher : le chiffrement ne change rien au schéma.
 *
 * La version 3 existe sous deux formes sur les téléphones : celle du questionnaire (sans `besoins`)
 * et celle où le schéma 3 a été régénéré avec `besoins` au lieu de passer en 4. Les deux doivent
 * arriver à la même version 4 en gardant leurs données.
 * La version 5 (signaux médicaux) ajoute la réponse à l'antidouleur et la mémoire des cartes.
 */
@RunWith(AndroidJUnit4::class)
class MigrationBaseCycleTest {

    private val nom = "migration-cycle-test.db"
    private val jour = LocalDate.of(2026, 11, 12)

    @get:Rule
    val aide = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), BaseCycle::class.java)

    private fun ouvrirAvecRoom(): BaseCycle =
        Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, BaseCycle::class.java, nom)
            .addMigrations(BaseCycle.MIGRATION_3_4)
            .build()

    /** Une journée du questionnaire, avec les colonnes communes aux deux formes de la version 3. */
    private fun SupportSQLiteDatabase.insererJournee(besoins: String? = null) {
        val colonneBesoins = if (besoins != null) ", besoins" else ""
        val valeurBesoins = if (besoins != null) ", '$besoins'" else ""
        execSQL(
            "INSERT INTO journees (date, humeur, emotions, energie, sommeil, douleurs, intensite_douleur, flux, " +
                "caillots, corps, concentration, temperature, glaire, test_lh, passee$colonneBesoins) VALUES " +
                "(${jour.toEpochDay()}, ${Humeur.Bien.niveau}, '', 3, NULL, '', NULL, NULL, 0, '', NULL, 3665, NULL, " +
                "'Positif', 0$valeurBesoins)",
        )
    }

    private fun SupportSQLiteDatabase.besoinsDuJour(): String =
        query("SELECT besoins FROM journees WHERE date = ${jour.toEpochDay()}").use { curseur ->
            check(curseur.moveToFirst()) { "journée perdue" }
            curseur.getString(0)
        }

    @Test
    fun version2_vers_4_garde_les_cycles() {
        aide.createDatabase(nom, 2).apply {
            execSQL("INSERT INTO cycles (id, debut, fin_regles) VALUES (1, ${LocalDate.of(2026, 11, 1).toEpochDay()}, NULL)")
            execSQL("INSERT INTO parametres_cycle (id, duree_cycle, duree_regles, contraception) VALUES (0, 29, 5, NULL)")
            close()
        }
        aide.runMigrationsAndValidate(nom, 3, true).close()
        aide.runMigrationsAndValidate(nom, 4, true, BaseCycle.MIGRATION_3_4).close()

        val base = ouvrirAvecRoom()
        runBlocking {
            assertEquals(LocalDate.of(2026, 11, 1), base.cycleDao().cycles().single().debut)
            val journal = JournalCycleRoom(base)
            assertFalse(journal.reglagesActuels().signesOvulation)
            val saisie = Journee(jour, humeur = Humeur.Bien, testLh = TestLh.Positif, temperature = 3665, besoins = setOf("calme"))
            journal.enregistrer(saisie)
            assertEquals(saisie, journal.journees().first().single())
            journal.enregistrer(Journee(jour))
            assertEquals(emptyList<Journee>(), journal.journees().first())
        }
        base.close()
    }

    @Test
    fun version3_sans_besoins_vers_4() {
        aide.createDatabase(nom, 3).apply {
            insererJournee()
            close()
        }
        aide.runMigrationsAndValidate(nom, 4, true, BaseCycle.MIGRATION_3_4).apply {
            assertEquals("", besoinsDuJour())
            close()
        }

        val base = ouvrirAvecRoom()
        runBlocking {
            val lue = JournalCycleRoom(base).journees().first().single()
            assertEquals(Journee(jour, humeur = Humeur.Bien, testLh = TestLh.Positif, temperature = 3665, energie = 3), lue)
        }
        base.close()
    }

    /** Base créée avec le schéma 3 régénéré (empreinte cfd725a6) : `besoins` NOT NULL sans valeur par défaut. */
    @Test
    fun version3_avec_besoins_vers_4_garde_les_besoins() {
        aide.createDatabase(nom, 3).apply {
            execSQL("DROP TABLE journees")
            execSQL(
                "CREATE TABLE IF NOT EXISTS `journees` (`date` INTEGER NOT NULL, `humeur` INTEGER, `emotions` TEXT NOT NULL, " +
                    "`energie` INTEGER, `sommeil` TEXT, `douleurs` TEXT NOT NULL, `intensite_douleur` INTEGER, `flux` TEXT, " +
                    "`caillots` INTEGER NOT NULL, `corps` TEXT NOT NULL, `concentration` TEXT, `temperature` INTEGER, " +
                    "`glaire` TEXT, `test_lh` TEXT, `besoins` TEXT NOT NULL, `passee` INTEGER NOT NULL, PRIMARY KEY(`date`))",
            )
            insererJournee(besoins = "calme,ecoute")
            close()
        }
        aide.runMigrationsAndValidate(nom, 4, true, BaseCycle.MIGRATION_3_4).apply {
            assertEquals("calme,ecoute", besoinsDuJour())
            close()
        }

        val base = ouvrirAvecRoom()
        runBlocking {
            val lue = JournalCycleRoom(base).journees().first().single()
            assertEquals(setOf("calme", "ecoute"), lue.besoins)
            assertEquals(Humeur.Bien, lue.humeur)
        }
        base.close()
    }

    /** Version 5 : réponse à l'antidouleur et mémoire des cartes des signaux, en partant de la 4. */
    @Test
    fun version4_vers_5_garde_les_journees() {
        val nom5 = "migration-cycle-test-5.db"
        val jour = LocalDate.of(2026, 11, 20)
        aide.createDatabase(nom5, 4).apply {
            execSQL("INSERT INTO cycles (id, debut, fin_regles) VALUES (1, ${LocalDate.of(2026, 11, 18).toEpochDay()}, NULL)")
            execSQL(
                "INSERT INTO journees (date, humeur, emotions, energie, sommeil, douleurs, intensite_douleur, flux, caillots, corps, " +
                    "concentration, temperature, glaire, test_lh, besoins, passee) VALUES " +
                    "(${jour.toEpochDay()}, 2, 'Triste', NULL, NULL, 'Ventre', 6, 'Abondant', 0, '', NULL, NULL, NULL, NULL, '', 0)",
            )
            close()
        }
        aide.runMigrationsAndValidate(nom5, 5, true).close()

        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        val base = Room.databaseBuilder(contexte, BaseCycle::class.java, nom5).build()
        runBlocking {
            val journal = JournalCycleRoom(base)
            val ancienne = journal.journees().first().single()
            assertEquals(Humeur.Mal, ancienne.humeur)
            assertEquals(6, ancienne.intensiteDouleur)
            assertNull(ancienne.antidouleur)
            assertNull(journal.signauxMasques().first())
            assertNull(journal.detresseVueLe())

            journal.enregistrer(ancienne.copy(antidouleur = Antidouleur.Non))
            assertEquals(Antidouleur.Non, journal.journeeDu(jour)?.antidouleur)
            journal.masquerSignaux(setOf(SignalMedical.CyclesIrreguliers, SignalMedical.RetardDeRegles))
            journal.noterDetresseVue(jour)
            assertEquals(setOf(SignalMedical.CyclesIrreguliers, SignalMedical.RetardDeRegles), journal.signauxMasques().first())
            assertEquals(jour, journal.detresseVueLe())
        }
        base.close()
    }
}
