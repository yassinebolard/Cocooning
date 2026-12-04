package fr.agdc.cocooning.core.cycle.domaine

import fr.agdc.cocooning.core.cycle.domaine.CalendrierCycle.Regles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendrierCycleTest {

    private fun d(mois: Int, jour: Int) = LocalDate.of(2026, mois, jour)

    private fun temperatures(debut: LocalDate, vararg valeurs: Int) =
        valeurs.mapIndexed { i, t -> Journee(debut.plusDays(i.toLong()), temperature = t) }

    @Test
    fun `montee de temperature, la veille du premier releve haut`() {
        // Six relevés bas du 10 au 15, puis trois hauts du 16 au 18 (le dernier 0,25 °C au-dessus).
        val journees = temperatures(d(11, 10), 3640, 3650, 3645, 3655, 3650, 3640, 3670, 3675, 3680)
        val ov = DetectionOvulation.detecter(journees, d(11, 1), null)
        assertEquals(DetectionOvulation.Ovulation(d(11, 15), DetectionOvulation.Indice.Temperature), ov)
    }

    @Test
    fun `montee trop faible ou trop courte, pas d'ovulation par la temperature`() {
        assertNull(DetectionOvulation.detecter(temperatures(d(11, 10), 3640, 3650, 3645, 3655, 3650, 3640, 3660, 3665, 3670), d(11, 1), null))
        assertNull(DetectionOvulation.detecter(temperatures(d(11, 10), 3640, 3650, 3680, 3690), d(11, 1), null))
    }

    @Test
    fun `test LH positif, le lendemain, hors du cycle ignore`() {
        val journees = listOf(
            Journee(d(10, 20), testLh = TestLh.Positif),
            Journee(d(11, 12), testLh = TestLh.Negatif),
            Journee(d(11, 13), testLh = TestLh.Positif),
        )
        assertEquals(
            DetectionOvulation.Ovulation(d(11, 14), DetectionOvulation.Indice.TestLh),
            DetectionOvulation.detecter(journees, d(11, 1), null),
        )
    }

    @Test
    fun `regles passees, fenetre fertile et previsions`() {
        val historique = listOf(
            CycleSaisi(1, d(10, 4), d(10, 8)),
            CycleSaisi(2, d(11, 1), d(11, 5)),
        )
        val marques = CalendrierCycle.marques(historique, ParametresCycle(), emptyList(), false, d(11, 20))
        // Règles saisies.
        assertEquals(Regles.Saisies, marques[d(10, 4)]?.regles)
        assertEquals(Regles.Saisies, marques[d(11, 5)]?.regles)
        assertNull(marques[d(11, 6)]?.regles)
        // Cycle d'octobre de 28 jours : ovulation au 16e jour, le 19 octobre.
        assertTrue(marques[d(10, 19)]!!.ovulation)
        assertTrue(marques[d(10, 14)]!!.fertile)
        // Cycle en cours (28 jours) : ovulation le 16 novembre, règles prévues à partir du 29.
        assertTrue(marques[d(11, 16)]!!.ovulation)
        assertEquals(Regles.Prevues, marques[d(11, 29)]?.regles)
        assertEquals(Regles.Prevues, marques[d(12, 3)]?.regles)
        assertNull(marques[d(12, 4)]?.regles)
        // Cycle suivant prévu : ovulation le 14 décembre.
        assertTrue(marques[d(12, 14)]!!.ovulation && marques[d(12, 14)]!!.prevue)
    }

    @Test
    fun `l'ovulation reperee par les signes remplace le calcul, seulement avec le reglage`() {
        val historique = listOf(CycleSaisi(1, d(11, 1), d(11, 5)))
        val journees = listOf(Journee(d(11, 12), testLh = TestLh.Positif))
        val avec = CalendrierCycle.marques(historique, ParametresCycle(), journees, true, d(11, 20))
        assertTrue(avec[d(11, 13)]!!.ovulationParSignes)
        assertFalse(avec[d(11, 16)]?.ovulation ?: false)
        val sans = CalendrierCycle.marques(historique, ParametresCycle(), journees, false, d(11, 20))
        assertTrue(sans[d(11, 16)]!!.ovulation)
        assertTrue(sans[d(11, 12)]!!.notee)
    }

    @Test
    fun `en retard, aucune prevision`() {
        val historique = listOf(CycleSaisi(1, d(9, 1), d(9, 5)))
        val marques = CalendrierCycle.marques(historique, ParametresCycle(), emptyList(), false, d(11, 20))
        assertTrue(marques.values.none { it.prevue })
    }
}
