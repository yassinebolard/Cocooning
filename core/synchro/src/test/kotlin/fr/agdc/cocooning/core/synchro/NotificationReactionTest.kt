package fr.agdc.cocooning.core.synchro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationReactionTest {

    @Test
    fun `texte comme sur Instagram`() {
        assertEquals("Myla a réagi ❤️ à votre message", NotificationsSynchro.texteReaction("Myla", "❤️"))
    }

    @Test
    fun `une notification par message et par membre, hors des autres plages`() {
        val id = NotificationsSynchro.idReaction("message-1" + "myla")
        assertEquals(id, NotificationsSynchro.idReaction("message-1" + "myla"))
        assertTrue(id in 100_000 until 101_000)
    }
}
