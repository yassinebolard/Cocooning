package fr.agdc.cocooning.core.cycle.domaine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DetresseTest {

    private val jour = LocalDate.of(2026, 12, 1)

    private fun humeurs(vararg h: Humeur?): List<Journee> =
        h.mapIndexedNotNull { i, humeur -> humeur?.let { Journee(jour.minusDays((h.size - 1 - i).toLong()), humeur = it) } }

    @Test
    fun `tres mal le jour meme suffit`() {
        assertTrue(Detresse.declenchee(humeurs(Humeur.TresMal), jour))
    }

    @Test
    fun `mal trois jours de suite`() {
        assertTrue(Detresse.declenchee(humeurs(Humeur.Mal, Humeur.Mal, Humeur.Mal), jour))
        assertTrue(Detresse.declenchee(humeurs(Humeur.TresMal, Humeur.Mal, Humeur.Mal), jour))
    }

    @Test
    fun `deux jours ou un trou ne suffisent pas`() {
        assertFalse(Detresse.declenchee(humeurs(Humeur.Mal, Humeur.Mal), jour))
        assertFalse(Detresse.declenchee(humeurs(Humeur.Mal, null, Humeur.Mal), jour))
        assertFalse(Detresse.declenchee(humeurs(Humeur.Mal, Humeur.Moyen, Humeur.Mal), jour))
        // Très mal hier, mieux aujourd'hui.
        assertFalse(Detresse.declenchee(humeurs(Humeur.TresMal, Humeur.Bien), jour))
    }

    @Test
    fun `texte libre inquietant`() {
        assertTrue(Detresse.declenchee(emptyList(), jour, "Je n'en peux plus"))
        assertFalse(Detresse.declenchee(emptyList(), jour, "Besoin d'un câlin"))
    }

    @Test
    fun `une fois par jour au plus`() {
        assertTrue(Detresse.aMontrer(true, null, jour))
        assertTrue(Detresse.aMontrer(true, jour.minusDays(1), jour))
        assertFalse(Detresse.aMontrer(true, jour, jour))
        assertFalse(Detresse.aMontrer(false, null, jour))
    }
}
