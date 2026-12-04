package fr.agdc.cocooning.core.messagerie.donnees.room

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Texte des notes vocales (version 6) : gardé à part, effacé avec le message. */
@RunWith(AndroidJUnit4::class)
class SourceTranscriptionsRoomTest {

    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-12-03T22:00:00Z")

    private val base = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        BaseMessagerie::class.java,
    ).build()
    private val messages = SourceMessagesRoom(base)
    private val transcriptions = SourceTranscriptionsRoom(base)

    @After
    fun fermer() = base.close()

    private suspend fun vocal(id: String) = IdMessage(id).also {
        messages.inserer(
            Message(
                id = it,
                conversation = couple,
                auteur = IdMembre("alex"),
                sortant = false,
                contenu = ContenuMessage.Media(
                    PieceJointe(
                        type = TypeMedia.Vocal,
                        mime = "audio/ogg",
                        taille = 1000,
                        cle = ByteArray(32),
                        empreinte = ByteArray(32),
                        fichier = "blob-$id",
                        etat = EtatPieceJointe.Prete,
                        dureeMs = 4000,
                    ),
                ),
                reponseA = null,
                creeLe = t0,
                arriveLe = t0,
                etatEnvoi = EtatEnvoi.Envoye,
            ),
        )
    }

    @Test
    fun gardeLeTexteParMessage() = runTest {
        val v1 = vocal("v1")
        vocal("v2")
        transcriptions.enregistrer(v1, "Je rentre vers 19 h.", t0)
        assertEquals(mapOf(v1 to "Je rentre vers 19 h."), transcriptions.observer(couple).first())
    }

    @Test
    fun ignoreUnMessageDisparu() = runTest {
        transcriptions.enregistrer(IdMessage("inconnu"), "Rien", t0)
        assertTrue(transcriptions.observer(couple).first().isEmpty())
    }

    @Test
    fun effaceLeTexteAvecLeMessage() = runTest {
        val v1 = vocal("v1")
        val v2 = vocal("v2")
        transcriptions.enregistrer(v1, "Un", t0)
        transcriptions.enregistrer(v2, "Deux", t0)
        messages.masquer(v1)
        messages.effacerPourTous(v2)
        assertTrue(transcriptions.observer(couple).first().isEmpty())
    }
}
