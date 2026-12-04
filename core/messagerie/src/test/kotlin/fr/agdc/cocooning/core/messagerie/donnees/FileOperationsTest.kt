package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.domaine.TypeOperation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** File des réactions et suppressions à envoyer (EF-MSG-08, 09, 10). */
class FileOperationsTest {

    private val yassine = IdMembre("yassine")
    private val myla = IdMembre("myla")
    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-12-03T07:00:00Z")
    private var compteur = 0
    private val depot = MessagerieRepositoryLocal(
        source = SourceMessagesMemoire(),
        moi = yassine,
        horloge = Clock.fixed(t0, ZoneOffset.UTC),
        nouvelId = { IdMessage("id-${++compteur}") },
    )

    private suspend fun ecrire() = (depot.ecrire(couple, listOf(myla), "Coucou") as ResultatMessagerie.Fait).message

    @Test
    fun `une reaction attend son envoi et seule la derniere compte`() = runTest {
        depot.recevoir(MessageEntrant(IdMessage("m"), couple, myla, "Bonne nuit", null, t0))
        depot.reagir(IdMessage("m"), "❤️")
        depot.reagir(IdMessage("m"), "😂")
        val ops = depot.operationsAEnvoyer()
        assertEquals(1, ops.size)
        assertEquals(TypeOperation.Reaction, ops.single().type)
        assertEquals("😂", ops.single().emoji)

        depot.reagir(IdMessage("m"), null)
        assertNull(depot.operationsAEnvoyer().single().emoji)

        depot.operationEnvoyee(depot.operationsAEnvoyer().single().id)
        assertTrue(depot.operationsAEnvoyer().isEmpty())
    }

    @Test
    fun `la meme reaction deux fois ne repart pas`() = runTest {
        depot.recevoir(MessageEntrant(IdMessage("m"), couple, myla, "Bonne nuit", null, t0))
        depot.reagir(IdMessage("m"), "❤️")
        depot.operationEnvoyee(depot.operationsAEnvoyer().single().id)
        depot.reagir(IdMessage("m"), "❤️")
        assertTrue(depot.operationsAEnvoyer().isEmpty())
    }

    @Test
    fun `supprimer pour les deux met la demande en file`() = runTest {
        val message = ecrire()
        depot.marquerEnvoye(message.id)
        depot.supprimerPourTous(message.id)
        val op = depot.operationsAEnvoyer().single()
        assertEquals(TypeOperation.Suppression, op.type)
        assertEquals(message.id, op.cible)
    }

    @Test
    fun `un message supprime avant son envoi ne part plus`() = runTest {
        val message = ecrire()
        assertEquals(listOf(message.id), depot.aEnvoyer().map { it.id })
        val supprime = (depot.supprimerPourTous(message.id) as ResultatMessagerie.Fait).message
        assertTrue(depot.aEnvoyer().isEmpty())
        assertEquals(EtatEnvoi.Envoye, supprime.etatEnvoi)
        assertEquals(1, depot.operationsAEnvoyer().size)
    }

    @Test
    fun `supprimer pour moi ne previent personne`() = runTest {
        depot.recevoir(MessageEntrant(IdMessage("m"), couple, myla, "Bonne nuit", null, t0))
        depot.supprimerPourMoi(IdMessage("m"))
        assertTrue(depot.operationsAEnvoyer().isEmpty())
    }
}
