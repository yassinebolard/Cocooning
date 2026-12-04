package fr.agdc.cocooning.core.cycle.domaine

import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.donnees.SourceCyclesMemoire
import fr.agdc.cocooning.core.cycle.partage.ResumePartage
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Mode « projet bébé » (EF-CYC-15). */
class ProjetBebeTest {
    private val debut = LocalDate.of(2026, 11, 1)
    private val historique = listOf(CycleSaisi(1, debut, debut.plusDays(4)))
    private val parametres = ParametresCycle()

    private fun etat(jour: LocalDate) = CalculateurCycle.etat(historique, parametres, jour) as EtatCycle.Suivi

    @Test
    fun `fenetre de six jours finissant a l'ovulation, trois jours favorables`() {
        val aujourdhui = debut.plusDays(5)
        val suivi = etat(aujourdhui)
        val jours = ProjetBebe.jours(suivi, aujourdhui)!!
        assertEquals(suivi.fenetreFertile, jours.fenetre)
        assertEquals(suivi.ovulationEstimee.minusDays(2)..suivi.ovulationEstimee, jours.favorables)
        assertEquals(5L, jours.fenetre.endInclusive.toEpochDay() - jours.fenetre.start.toEpochDay())
    }

    @Test
    fun `fenetre passee, celle du cycle suivant`() {
        val aujourdhui = debut.plusDays(20)
        val suivi = etat(aujourdhui)
        val jours = ProjetBebe.jours(suivi, aujourdhui)!!
        assertEquals(suivi.ovulationEstimee.plusDays(suivi.dureeCycle.jours.toLong()), jours.favorables.endInclusive)
        assertTrue(jours.fenetre.start.isAfter(aujourdhui))
    }

    @Test
    fun `rien en retard, en pause ou sans donnees`() {
        val tard = debut.plusDays(45)
        assertNull(ProjetBebe.jours(etat(tard), tard))
        assertNull(ProjetBebe.jours(EtatCycle.EnPause(PauseSuivi(ModePause.Pause, debut)), debut))
        assertNull(ProjetBebe.jours(EtatCycle.SansDonnees, debut))
    }

    @Test
    fun `la fenetre ne part chez monsieur que si madame la partage en projet bebe`() {
        val aujourdhui = debut.plusDays(5)
        val partage = ReglagesPartageCycle(fertilite = true)
        val avec = ResumePartage.construire(etat(aujourdhui), partage, projetBebe = true, aujourdhui = aujourdhui)!!
        assertEquals(ProjetBebe.jours(etat(aujourdhui), aujourdhui)!!.fenetre, avec.fenetreFertile)
        assertFalse(avec.vide)
        assertNull(avec.phase)
        // Projet bébé coupé : rien, même si l'interrupteur du partage était resté.
        assertNull(ResumePartage.construire(etat(aujourdhui), partage, projetBebe = false, aujourdhui = aujourdhui)!!.fenetreFertile)
        // Partage de la phase seule : pas de fenêtre.
        assertNull(ResumePartage.construire(etat(aujourdhui), ReglagesPartageCycle(phase = true), projetBebe = true, aujourdhui = aujourdhui)!!.fenetreFertile)
    }

    @Test
    fun `coupe par defaut, garde par les reglages des durees`() = runTest {
        val depot = CycleRepositoryLocal(SourceCyclesMemoire(historique))
        assertFalse(depot.parametres().first().projetBebe)
        depot.changerProjetBebe(true)
        depot.enregistrerParametres(ParametresCycle(dureeCycle = 30))
        assertTrue(depot.parametres().first().projetBebe)
        depot.changerProjetBebe(false)
        assertFalse(depot.parametres().first().projetBebe)
    }
}
