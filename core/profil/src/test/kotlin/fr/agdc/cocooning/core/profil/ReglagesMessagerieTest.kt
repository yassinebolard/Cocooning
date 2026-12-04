package fr.agdc.cocooning.core.profil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglagesMessagerieTest {

    @Test
    fun `double tap avec un emoji de la palette complete`() {
        assertEquals("🍣", ReglagesMessagerie(reactionRapide = "🍣").reaction)
        assertEquals("👍🏽", ReglagesMessagerie(reactionRapide = "👍🏽").reaction)
        assertEquals("🇫🇷", ReglagesMessagerie(reactionRapide = "🇫🇷").reaction)
    }

    @Test
    fun `texte ou vide ramene a la reaction par defaut`() {
        assertEquals(ReglagesMessagerie.REACTION_PAR_DEFAUT, ReglagesMessagerie(reactionRapide = "ok").reaction)
        assertEquals(ReglagesMessagerie.REACTION_PAR_DEFAUT, ReglagesMessagerie(reactionRapide = "").reaction)
        assertFalse(ReglagesMessagerie.estReaction("❤️ ❤️"))
        assertTrue(ReglagesMessagerie.estReaction("😂"))
    }
}
