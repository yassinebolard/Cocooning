package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Reaction
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import fr.agdc.cocooning.core.messagerie.domaine.StatutMessage
import fr.agdc.cocooning.core.messagerie.domaine.TypeAccuse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Deux téléphones qui s'échangent des contenus en clair (le chiffrement est testé à part). */
class FormatMessagesTest {

    private val yassine = IdMembre("yassine")
    private val alex = IdMembre("alex")
    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-11-27T20:00:00.250Z")

    private var ids = 0
    private fun depot(moi: IdMembre) = MessagerieRepositoryLocal(
        SourceMessagesMemoire(), moi, Clock.fixed(t0, ZoneOffset.UTC), { IdMessage("${moi.valeur}-${++ids}") },
    )

    private val chezYassine = depot(yassine)
    private val chezAlex = depot(alex)

    @Test
    fun `un texte cite arrive tel quel chez Alex`() = runTest {
        val premier = (chezYassine.ecrire(couple, listOf(alex), "Tu rentres ?") as ResultatMessagerie.Fait).message
        chezAlex.appliquer(FormatMessages.lire(FormatMessages.texte(premier), yassine))
        val reponse = (chezAlex.ecrire(couple, listOf(yassine), "Oui, 19 h", reponseA = premier.id) as ResultatMessagerie.Fait).message
        chezYassine.appliquer(FormatMessages.lire(FormatMessages.texte(reponse), alex))

        val recu = chezYassine.conversation(couple).first().single { it.id == reponse.id }
        assertEquals(ContenuMessage.Texte("Oui, 19 h"), recu.contenu)
        assertEquals(premier.id, recu.reponseA)
        assertEquals(alex, recu.auteur)
        assertEquals(t0, recu.creeLe)
    }

    @Test
    fun `accuses recu puis lu en un seul contenu pour plusieurs messages`() = runTest {
        val a = (chezYassine.ecrire(couple, listOf(alex), "Un") as ResultatMessagerie.Fait).message
        val b = (chezYassine.ecrire(couple, listOf(alex), "Deux") as ResultatMessagerie.Fait).message
        val lu = FormatMessages.accuse(IdMessage("acc-1"), couple, TypeAccuse.Lu, listOf(a.id, b.id), t0)
        val resultats = chezYassine.appliquer(FormatMessages.lire(lu, alex))
        assertEquals(2, resultats.size)
        assertTrue(chezYassine.conversation(couple).first().all { ReglesMessages.statut(it) == StatutMessage.Lu })
    }

    @Test
    fun `reaction puis retrait`() = runTest {
        val a = (chezYassine.ecrire(couple, listOf(alex), "Bisous") as ResultatMessagerie.Fait).message
        chezYassine.appliquer(FormatMessages.lire(FormatMessages.reaction(IdMessage("r1"), couple, a.id, "❤️", t0), alex))
        assertEquals(listOf(Reaction(alex, "❤️")), chezYassine.conversation(couple).first().single().reactions)
        chezYassine.appliquer(FormatMessages.lire(FormatMessages.reaction(IdMessage("r2"), couple, a.id, null, t0), alex))
        assertTrue(chezYassine.conversation(couple).first().single().reactions.isEmpty())
    }

    @Test
    fun `suppression pour tous, refusee si elle ne vient pas de l'auteur`() = runTest {
        val a = (chezYassine.ecrire(couple, listOf(alex), "Oups") as ResultatMessagerie.Fait).message
        chezAlex.appliquer(FormatMessages.lire(FormatMessages.texte(a), yassine))
        val suppression = FormatMessages.suppression(IdMessage("s1"), couple, a.id, t0)

        // Un contenu de suppression qui arrive par la session de Alex ne vaut pas pour le message de Yassine.
        val usurpee = FormatMessages.lire(suppression, alex)
        assertEquals(listOf(ResultatMessagerie.Refuse(ErreurMessagerie.PasAuteur)), chezAlex.appliquer(usurpee))

        chezAlex.appliquer(FormatMessages.lire(suppression, yassine))
        assertNull(chezAlex.conversation(couple).first().single().contenu)
    }

    @Test
    fun `l'indicateur d'ecriture ne touche pas l'historique`() = runTest {
        val evenement = FormatMessages.lire(FormatMessages.ecriture(IdMessage("e1"), couple, true, t0), alex)
        assertEquals(EvenementRecu.Ecriture(couple, alex, true), evenement)
        assertTrue(chezYassine.appliquer(evenement).isEmpty())
        assertTrue(chezYassine.conversation(couple).first().isEmpty())
    }

    @Test
    fun `un contenu illisible est ignore sans erreur`() = runTest {
        val evenement = FormatMessages.lire(byteArrayOf(1, 2, 3), alex)
        assertTrue(evenement is EvenementRecu.Ignore)
        assertTrue(chezYassine.appliquer(evenement).isEmpty())
    }
}
