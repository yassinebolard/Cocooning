package fr.agdc.cocooning.feature.humeur

import fr.agdc.cocooning.core.profil.EnvoiHumeur
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CartesHumeurTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun a(jour: Int, heure: Int) = ZonedDateTime.of(2026, 11, jour, heure, 0, 0, 0, paris).toInstant()

    @Test
    fun `carte recue accordee au sexe de l'expediteur puis eteinte le lendemain a 4 h`() {
        val etat = EtatProfils(
            moi = Profil("Myla", Sexe.Femme),
            autres = mapOf("h" to Profil("Yassine", Sexe.Homme)),
            humeursRecues = mapOf("h" to EnvoiHumeur(listOf("humeur.fatigue", "besoin.calme"), le = a(29, 18).toEpochMilli())),
        )
        val soir = CartesHumeurViewModel.cartes(etat, a(29, 20), paris)
        val carte = soir.recues.single()
        assertEquals("Yassine", carte.prenom)
        assertEquals("Fatigué, besoin de calme", carte.texte)
        assertEquals(18, carte.heure.hour)
        assertTrue(CartesHumeurViewModel.cartes(etat, a(30, 4), paris).recues.isEmpty())
    }

    @Test
    fun `ma carte resumee, en attente tant que rien n'est parti`() {
        val etat = EtatProfils(
            moi = Profil("Yassine", Sexe.Homme),
            maHumeur = EnvoiHumeur(listOf("humeur.joie"), le = a(29, 9).toEpochMilli()),
            humeurAEnvoyer = true,
        )
        val ui = CartesHumeurViewModel.cartes(etat, a(29, 10), paris)
        assertEquals("Joyeux", ui.mienne)
        assertTrue(ui.enAttente)
        assertNull(CartesHumeurViewModel.cartes(etat, a(30, 5), paris).mienne)
    }

    @Test
    fun `annonce apres l'envoi`() {
        assertEquals("C'est envoyé à Myla.", EnvoiHumeurViewModel.annonceEnvoi(listOf("Myla")))
        assertTrue(EnvoiHumeurViewModel.annonceEnvoi(emptyList()).contains("rejoint"))
    }

    @Test
    fun `chaque puce du catalogue a son emoji`() {
        fr.agdc.cocooning.core.profil.CatalogueHumeur.puces.forEach { puce ->
            assertTrue("Emoji manquant pour ${puce.code}", emojiPuce(puce.code) != null)
        }
        assertNull(emojiPuce("humeur.inconnue"))
    }
}
