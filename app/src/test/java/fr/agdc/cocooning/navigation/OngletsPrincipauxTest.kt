package fr.agdc.cocooning.navigation

import fr.agdc.cocooning.feature.calendrier.CalendrierCle
import fr.agdc.cocooning.feature.cycle.CycleCle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OngletsPrincipauxTest {

    @Test
    fun `le calendrier est de retour, a sa place`() {
        assertTrue(OngletsPrincipaux.CALENDRIER_PRET)
        assertEquals(CalendrierCle, OngletsPrincipaux.visibles(avecCycle = true).last())
        assertEquals(5, OngletsPrincipaux.destinations(nonLus = 0, avecCycle = true).size)
    }

    @Test
    fun `sans cycle, trois onglets dans le meme ordre que leurs destinations`() {
        val visibles = OngletsPrincipaux.visibles(avecCycle = false)
        assertFalse(CycleCle in visibles)
        assertEquals(visibles.size, OngletsPrincipaux.destinations(nonLus = 0, avecCycle = false).size)
        assertEquals(listOf("Accueil", "Messages", "Notes", "Calendrier"), OngletsPrincipaux.destinations(0, false).map { it.libelle })
    }
}
