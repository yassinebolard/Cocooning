package fr.agdc.cocooning.feature.configuration

import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartenaireTest {

    private val etat = EtatProfils(
        moi = Profil("Alex", Sexe.Femme),
        autres = mapOf("m-yassine" to Profil("Yassine", Sexe.Homme, couleur = "ciel")),
    )

    @Test
    fun `sans partenaire, rien a nommer`() {
        val ui = partenaireDe(EtatProfils(moi = Profil("Alex", Sexe.Femme)))
        assertTrue(ui.charge)
        assertNull(ui.membre)
    }

    @Test
    fun `sans surnom, le prenom est le nom affiche`() {
        val ui = partenaireDe(etat)
        assertEquals("m-yassine", ui.membre)
        assertEquals("Yassine", ui.nom)
        assertEquals("", ui.surnom)
        assertEquals(CouleurProfil.Ciel, ui.couleur)
    }

    @Test
    fun `avec un surnom, le prenom reste connu`() {
        val ui = partenaireDe(etat.copy(surnoms = mapOf("m-yassine" to "Mon cœur")))
        assertEquals("Mon cœur", ui.nom)
        assertEquals("Yassine", ui.prenom)
    }

    @Test
    fun `l'aide nomme le partenaire et dit que rien ne part`() {
        val aide = aideSurnom("Yassine").joinToString(" ")
        assertTrue("Yassine" in aide)
        assertTrue("ne part jamais" in aide)
    }
}
