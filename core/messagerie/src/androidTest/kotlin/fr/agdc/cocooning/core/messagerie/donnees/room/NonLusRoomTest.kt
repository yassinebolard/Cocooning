package fr.agdc.cocooning.core.messagerie.donnees.room

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepositoryLocal
import fr.agdc.cocooning.core.messagerie.donnees.ResultatLecture
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Non lus sur la vraie base Room, et passage de la version 1 à la version 2. */
@RunWith(AndroidJUnit4::class)
class NonLusRoomTest {

    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val yassine = IdMembre("yassine")
    private val alex = IdMembre("alex")
    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-11-29T08:00:00.123Z")

    @Test
    fun compterEtMarquerLus() = runTest {
        val base = Room.inMemoryDatabaseBuilder(contexte, BaseMessagerie::class.java).build()
        val depot = MessagerieRepositoryLocal(SourceMessagesRoom(base), yassine, Clock.fixed(t0, ZoneOffset.UTC))
        depot.recevoir(MessageEntrant(IdMessage("e1"), couple, alex, "Coucou", null, t0))
        depot.recevoir(MessageEntrant(IdMessage("e2"), couple, alex, "Tu es là ?", null, t0))
        depot.recevoir(MessageEntrant(IdMessage("e3"), couple, alex, "Oublie", null, t0))
        depot.recevoirSuppression(IdMessage("e3"), alex)
        depot.ecrire(couple, listOf(alex), "Oui")
        assertEquals(mapOf(couple to 2), depot.nonLusParConversation().first())

        assertEquals(ResultatLecture.Fait(1), depot.marquerLus(listOf(IdMessage("e1"))))
        assertEquals(1, depot.nonLusTotal().first())
        assertEquals(t0, depot.conversation(couple).first().first { it.id == IdMessage("e1") }.luLe)
        base.close()
    }

    @Test
    fun migrationVersion2TientLesAnciensMessagesPourLus() = runTest {
        val nom = "migration-non-lus.db"
        contexte.deleteDatabase(nom)
        // Base telle que la version 1 l'écrivait (schéma exporté dans schemas/…/1.json).
        SQLiteDatabase.openOrCreateDatabase(contexte.getDatabasePath(nom), null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `messages` (`id` TEXT NOT NULL, `conversation` TEXT NOT NULL, `auteur` TEXT NOT NULL, " +
                    "`sortant` INTEGER NOT NULL, `type` TEXT, `corps` TEXT, `reponse_a` TEXT, `cree_le` INTEGER NOT NULL, " +
                    "`arrive_le` INTEGER NOT NULL, `etat_envoi` TEXT NOT NULL, `supprime_pour_tous` INTEGER NOT NULL, " +
                    "`masque` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversation_cree_le` ON `messages` (`conversation`, `cree_le`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_sortant_etat_envoi` ON `messages` (`sortant`, `etat_envoi`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `accuses` (`message` TEXT NOT NULL, `destinataire` TEXT NOT NULL, `recu_le` INTEGER, " +
                    "`lu_le` INTEGER, PRIMARY KEY(`message`, `destinataire`), FOREIGN KEY(`message`) REFERENCES `messages`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `reactions` (`message` TEXT NOT NULL, `membre` TEXT NOT NULL, `emoji` TEXT NOT NULL, " +
                    "PRIMARY KEY(`message`, `membre`), FOREIGN KEY(`message`) REFERENCES `messages`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '6722c393c8afc933a80e30c420f54ec9')")
            db.execSQL(
                "INSERT INTO messages VALUES ('ancien', 'couple', 'alex', 0, 'texte', 'Avant la mise à jour', NULL, " +
                    "${t0.toEpochMilli()}, ${t0.toEpochMilli()}, 'Envoye', 0, 0)",
            )
            db.version = 1
        }

        val base = Room.databaseBuilder(contexte, BaseMessagerie::class.java, nom).build()
        val depot = MessagerieRepositoryLocal(SourceMessagesRoom(base), yassine, Clock.fixed(t0, ZoneOffset.UTC))
        assertEquals(0, depot.nonLusTotal().first())
        assertEquals(t0, depot.conversation(couple).first().single().luLe)
        depot.recevoir(MessageEntrant(IdMessage("nouveau"), couple, alex, "Après", null, t0))
        assertEquals(1, depot.nonLusTotal().first())
        base.close()
        contexte.deleteDatabase(nom)
    }
}
