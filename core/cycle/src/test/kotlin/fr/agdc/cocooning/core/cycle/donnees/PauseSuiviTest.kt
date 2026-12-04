package fr.agdc.cocooning.core.cycle.donnees

import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.ConfigurationInitiale
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.OperationCycle
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.domaine.SignauxMedicaux
import fr.agdc.cocooning.core.cycle.partage.ResumePartage
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Pause du suivi (EF-CYC-14). */
class PauseSuiviTest {
    private val d0: LocalDate = LocalDate.of(2026, 9, 1)
    private val historique = listOf(CycleSaisi(1, d0, d0.plusDays(4)), CycleSaisi(2, d0.plusDays(28), d0.plusDays(32)))
    private val pause = PauseSuivi(ModePause.Grossesse, d0.plusDays(40))

    @Test
    fun `en pause, aucune prediction`() {
        val etat = CalculateurCycle.etat(historique, ParametresCycle(pause = pause), d0.plusDays(50))
        assertEquals(EtatCycle.EnPause(pause), etat)
        // Sans aucune saisie non plus.
        assertEquals(EtatCycle.EnPause(pause), CalculateurCycle.etat(emptyList(), ParametresCycle(pause = pause), d0))
    }

    @Test
    fun `en pause, rien ne part chez monsieur et aucun signal medical`() {
        val etat = CalculateurCycle.etat(historique, ParametresCycle(pause = pause), d0.plusDays(120))
        assertEquals(ResumeCycle(), ResumePartage.construire(etat, ReglagesPartageCycle(phase = true, regles = true, ovulation = true)))
        assertTrue(SignauxMedicaux.detecter(historique, emptyList(), etat, d0.plusDays(120)).isEmpty())
    }

    @Test
    fun `la pause se met, survit aux reglages et se reprend`() = runTest {
        val depot = CycleRepositoryLocal(SourceCyclesMemoire(historique))
        depot.changerPause(pause)
        assertEquals(pause, depot.parametres().first().pause)

        // Changer ses durées ne reprend pas le suivi.
        depot.enregistrerParametres(ParametresCycle(dureeCycle = 30))
        depot.configurer(ConfigurationInitiale(null, null, ParametresCycle(dureeCycle = 31)), d0.plusDays(45))
        assertEquals(31, depot.parametres().first().dureeCycle)
        assertEquals(pause, depot.parametres().first().pause)

        depot.changerPause(null)
        assertNull(depot.parametres().first().pause)
        assertTrue(CalculateurCycle.etat(depot.historique().first(), depot.parametres().first(), d0.plusDays(45)) is EtatCycle.Suivi)
    }

    @Test
    fun `en pause, le bouton note encore les regles`() = runTest {
        val depot = CycleRepositoryLocal(SourceCyclesMemoire(historique))
        depot.changerPause(PauseSuivi(ModePause.Pause, d0.plusDays(40)))
        val resultat = depot.basculerRegles(d0.plusDays(60)) as ResultatSaisie.Enregistree
        assertTrue(resultat.operation is OperationCycle.Commencer)
    }

    @Test
    fun `apres une longue pause, le cycle qui l'enjambe ne fausse pas les moyennes`() {
        val retour = d0.plusDays(28 + 330)
        val apres = historique + CycleSaisi(3, retour)
        val etat = CalculateurCycle.etat(apres, ParametresCycle(), retour) as EtatCycle.Suivi
        assertEquals(28, etat.dureeCycle.jours)
    }
}
