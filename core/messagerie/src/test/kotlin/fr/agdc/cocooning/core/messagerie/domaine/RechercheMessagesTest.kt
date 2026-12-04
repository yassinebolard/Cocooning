package fr.agdc.cocooning.core.messagerie.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Recherche locale dans l'historique (EF-MSG-11). */
class RechercheMessagesTest {

    private val t0 = Instant.parse("2026-12-03T07:00:00Z")

    private fun message(id: String, texte: String?, minutes: Long, supprime: Boolean = false, masque: Boolean = false) = Message(
        id = IdMessage(id),
        conversation = IdConversation("c"),
        auteur = IdMembre("moi"),
        sortant = true,
        contenu = texte?.let(ContenuMessage::Texte),
        reponseA = null,
        creeLe = t0.plusSeconds(minutes * 60),
        arriveLe = t0.plusSeconds(minutes * 60),
        etatEnvoi = EtatEnvoi.Envoye,
        supprimePourTous = supprime,
        masque = masque,
    )

    @Test
    fun `sans accents ni majuscules, du plus recent au plus ancien`() {
        val messages = listOf(
            message("1", "On mange des crêpes ?", 1),
            message("2", "Rien à voir", 2),
            message("3", "CREPES ce soir alors", 3),
        )
        assertEquals(listOf("3", "1"), ReglesMessages.rechercher(messages, "crépes").map { it.id.valeur })
    }

    @Test
    fun `une lettre seule ne cherche rien`() {
        assertTrue(ReglesMessages.rechercher(listOf(message("1", "abc", 1)), " a ").isEmpty())
    }

    @Test
    fun `les messages supprimes et les medias sont ignores`() {
        val messages = listOf(
            message("1", "pain", 1, supprime = true),
            message("2", "pain", 2, masque = true),
            message("3", null, 3),
            message("4", "du pain", 4),
        )
        assertEquals(listOf("4"), ReglesMessages.rechercher(messages, "pain").map { it.id.valeur })
    }

    @Test
    fun `position du mot trouve dans le texte d'origine`() {
        assertEquals(3 until 9, ReglesMessages.positionTrouvee("Un Été chaud", "ete ch"))
        assertEquals(3 until 6, ReglesMessages.positionTrouvee("Un Été chaud", "ete"))
        assertNull(ReglesMessages.positionTrouvee("Un été", "hiver"))
    }
}
