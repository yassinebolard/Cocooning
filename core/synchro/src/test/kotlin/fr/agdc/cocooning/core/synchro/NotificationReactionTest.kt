package fr.agdc.cocooning.core.synchro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationReactionTest {

    @Test
    fun `texte comme sur Instagram`() {
        assertEquals("Alex a réagi ❤️ à votre message", NotificationsSynchro.texteReaction("Alex", "❤️"))
    }

    @Test
    fun `une notification par message et par membre, hors des autres plages`() {
        val id = NotificationsSynchro.idReaction("message-1" + "alex")
        assertEquals(id, NotificationsSynchro.idReaction("message-1" + "alex"))
        assertTrue(id in 100_000 until 101_000)
    }
}
