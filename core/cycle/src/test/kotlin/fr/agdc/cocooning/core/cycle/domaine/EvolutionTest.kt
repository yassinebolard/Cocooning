package fr.agdc.cocooning.core.cycle.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EvolutionTest {

    private val aujourdhui = LocalDate.of(2026, 11, 30)
    private fun jour(mois: Int, j: Int) = LocalDate.of(2026, mois, j)

    @Test
    fun `la periode finit aujourd'hui et compte ses jours`() {
        val e = Evolution.calculer(emptyList(), emptyList(), PeriodeGraphique.UnMois, aujourdhui)
        assertEquals(jour(11, 1), e.du)
        assertEquals(aujourdhui, e.au)
        assertTrue(e.humeur.vide && e.energie.vide && e.douleur.vide)
        assertTrue(e.durees.isEmpty())
        assertNull(e.moyenneDuree)
    }

    @Test
    fun `seuls les jours de la periode et les reponses donnees comptent`() {
        val journees = listOf(
            Journee(jour(10, 31), humeur = Humeur.TresMal, energie = 1),
            Journee(jour(11, 2), humeur = Humeur.Bien, energie = 4, intensiteDouleur = 0),
            Journee(jour(11, 3), douleurs = setOf(ZoneDouleur.Dos)),
            Journee(jour(11, 4), humeur = Humeur.TresBien, intensiteDouleur = 7),
            Journee(jour(12, 1), humeur = Humeur.TresMal),
        )
        val e = Evolution.calculer(emptyList(), journees.shuffled(), PeriodeGraphique.UnMois, aujourdhui)
        assertEquals(listOf(PointJour(jour(11, 2), 4), PointJour(jour(11, 4), 5)), e.humeur.points)
        assertEquals(listOf(PointJour(jour(11, 2), 4)), e.energie.points)
        // Une zone de douleur sans intensité ne fait pas de point ; une douleur à 0 en fait un.
        assertEquals(listOf(PointJour(jour(11, 2), 0), PointJour(jour(11, 4), 7)), e.douleur.points)
        assertEquals(4.5, e.humeur.moyenne!!, 0.0)
        assertEquals(3.5, e.douleur.moyenne!!, 0.0)
        assertEquals(0, e.douleur.minimum)
        assertEquals(7, e.douleur.maximum)
    }

    @Test
    fun `les jours trop eloignes ne sont pas relies`() {
        val serie = SerieJours(
            listOf(
                PointJour(jour(11, 1), 3),
                PointJour(jour(11, 4), 4),
                PointJour(jour(11, 8), 2),
                PointJour(jour(11, 9), 1),
            ),
            Evolution.ECHELLE_HUMEUR,
        )
        assertEquals(listOf(2, 2), serie.morceaux().map { it.size })
        assertEquals(jour(11, 8), serie.morceaux()[1].first().date)
    }

    @Test
    fun `duree des cycles termines avec moyenne des durees plausibles`() {
        val historique = listOf(
            CycleSaisi(1, jour(6, 1), jour(6, 5)),
            CycleSaisi(2, jour(6, 29), jour(7, 3)),
            CycleSaisi(3, jour(7, 29)),
            CycleSaisi(4, jour(8, 8)), // 10 jours après le précédent : saisie douteuse
            CycleSaisi(5, jour(9, 5)),
            CycleSaisi(6, jour(12, 20)), // dans le futur : ignoré
        )
        val e = Evolution.calculer(historique, emptyList(), PeriodeGraphique.TroisMois, aujourdhui)
        assertEquals(listOf(28, 30, 10, 28), e.durees.map { it.jours })
        assertEquals(listOf(true, true, false, true), e.durees.map { it.retenu })
        assertEquals(28.7, e.moyenneDuree!!, 0.0)
    }

    @Test
    fun `au plus douze cycles montres`() {
        val historique = (0..20).map { i -> CycleSaisi(i.toLong(), LocalDate.of(2025, 6, 1).plusDays(28L * i)) }
            .filter { !it.debut.isAfter(aujourdhui) }
        val e = Evolution.calculer(historique, emptyList(), PeriodeGraphique.SixMois, aujourdhui)
        assertEquals(Evolution.CYCLES_MONTRES, e.durees.size)
        assertEquals(historique[historique.size - 2].debut, e.durees.last().debut)
    }

    @Test
    fun `regles placees sur la periode, coupees a ses bords`() {
        val historique = listOf(
            CycleSaisi(1, jour(10, 29), jour(11, 2)),
            CycleSaisi(2, jour(11, 27)), // fin non saisie : durée habituelle, coupée à aujourd'hui
        )
        val e = Evolution.calculer(historique, emptyList(), PeriodeGraphique.UnMois, aujourdhui, dureeRegles = 5)
        assertEquals(listOf(jour(11, 1)..jour(11, 2), jour(11, 27)..aujourdhui), e.regles)
    }
}
