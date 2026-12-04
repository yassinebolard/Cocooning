package fr.agdc.cocooning.core.profil

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglagesNotificationsTest {
    private fun a(heure: Int, minute: Int = 0) = heure * 60 + minute

    @Test
    fun `la plage est coupee par defaut (EF-NTF-05)`() {
        assertFalse(ReglagesNotifications().silence.active)
        assertFalse(PlageSilence().couvre(a(23)))
    }

    @Test
    fun `plage qui passe minuit`() {
        val nuit = PlageSilence(active = true, debut = a(22), fin = a(7))
        assertTrue(nuit.couvre(a(22)))
        assertTrue(nuit.couvre(a(0)))
        assertTrue(nuit.couvre(a(6, 59)))
        assertFalse(nuit.couvre(a(7)))
        assertFalse(nuit.couvre(a(21, 59)))
    }

    @Test
    fun `plage dans la journee`() {
        val sieste = PlageSilence(active = true, debut = a(13), fin = a(15))
        assertTrue(sieste.couvre(a(13)))
        assertFalse(sieste.couvre(a(15)))
        assertFalse(sieste.couvre(a(2)))
    }

    @Test
    fun `debut egal a la fin, toute la journee`() {
        val toujours = PlageSilence(active = true, debut = a(8), fin = a(8))
        assertTrue(toujours.couvre(a(8)))
        assertTrue(toujours.couvre(a(7, 59)))
    }

    @Test
    fun `des reglages enregistres avant cette version gardent les choix et les defauts`() {
        val lus = Json.decodeFromString(ReglagesNotifications.serializer(), """{"humeur":false}""")
        assertEquals(ReglagesNotifications(humeur = false), lus)
        assertTrue(lus.calendrier)
        assertEquals(a(6), lus.heureCycle)
        assertTrue(lus.notes)
        assertEquals(EcranVerrouille.Discret, lus.ecranVerrouille)
    }

    @Test
    fun `rien de personnel sur l'ecran verrouille par defaut, et le choix se relit`() {
        assertEquals(EcranVerrouille.Discret, ReglagesNotifications().ecranVerrouille)
        val ecrit = Json.encodeToString(ReglagesNotifications.serializer(), ReglagesNotifications(ecranVerrouille = EcranVerrouille.Rien))
        assertEquals(EcranVerrouille.Rien, Json.decodeFromString(ReglagesNotifications.serializer(), ecrit).ecranVerrouille)
    }

    @Test
    fun `changer un reglage ne touche pas les autres`() = runBlocking {
        val magasin = MagasinProfilsMemoire()
        magasin.changerNotifications { it.copy(calendrier = false) }
        magasin.changerNotifications { it.copy(silence = it.silence.copy(active = true)) }
        assertEquals(ReglagesNotifications(calendrier = false, silence = PlageSilence(active = true)), magasin.lire().notifications)
    }
}
