package fr.agdc.cocooning.core.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientTempsReelTest {

    @Test
    fun `l'adresse du serveur donne celle de la WebSocket`() {
        assertEquals("ws://localhost:8080/v1/temps-reel", ClientTempsReel.adresseWebSocket("http://localhost:8080"))
        assertEquals("wss://cocooning.example/v1/temps-reel", ClientTempsReel.adresseWebSocket("https://cocooning.example/"))
    }

    @Test
    fun `seule l'annonce nouveaux declenche une releve`() {
        assertTrue(ClientTempsReel.estAnnonceNouveaux("""{"trame":"nouveaux"}"""))
        assertFalse(ClientTempsReel.estAnnonceNouveaux("""{"trame":"ephemere","appareil":"a","contenu":"AA=="}"""))
        assertFalse(ClientTempsReel.estAnnonceNouveaux("pas du json"))
    }
}
