package fr.agdc.cocooning.feature.cycle

import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.DureeCycleGraphique
import fr.agdc.cocooning.core.cycle.domaine.Evolution
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.PeriodeGraphique
import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.donnees.SourceCyclesMemoire
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class GraphiquesCycleTest {

    private val horloge = Clock.fixed(Instant.parse("2026-11-30T08:00:00Z"), ZoneId.of("Europe/Paris"))
    private val aujourdhui = LocalDate.of(2026, 11, 30)

    private val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 9)),
        CycleSaisi(2, LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 7)),
        CycleSaisi(3, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5)),
    )
    private val journees = listOf(
        Journee(LocalDate.of(2026, 9, 10), humeur = Humeur.Mal),
        Journee(LocalDate.of(2026, 11, 20), humeur = Humeur.Bien, energie = 3, intensiteDouleur = 2),
    )
    private val journal = JournalCycleMemoire(journees)

    @Before
    fun preparer() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun nettoyer() = Dispatchers.resetMain()

    @Test
    fun `trois mois par defaut, la periode se change d'une touche`() = runTest {
        val vm = GraphiquesCycleViewModel(
            DependancesCycle(CycleRepositoryLocal(SourceCyclesMemoire(historique, ParametresCycle())), horloge, flowOf(aujourdhui), journal),
        )
        backgroundScope.launch { vm.etat.collect {} }
        advanceUntilIdle()
        val trois = (vm.etat.value as GraphiquesCycleUi.Pret).evolution
        assertEquals(PeriodeGraphique.TroisMois, trois.periode)
        assertEquals(2, trois.humeur.points.size)
        assertEquals(listOf(28, 29), trois.durees.map { it.jours })

        vm.choisirPeriode(PeriodeGraphique.UnMois)
        advanceUntilIdle()
        val un = (vm.etat.value as GraphiquesCycleUi.Pret).evolution
        assertEquals(PeriodeGraphique.UnMois, un.periode)
        assertEquals(1, un.humeur.points.size)
        // Les durées ne dépendent pas de la période.
        assertEquals(trois.durees, un.durees)
    }

    @Test
    fun `nombres a la francaise`() {
        assertEquals("28", nombre(28.0))
        assertEquals("3,4", nombre(3.4))
    }

    @Test
    fun `talkback lit la courbe sans graphique a voir`() {
        val e = Evolution.calculer(historique, journees, PeriodeGraphique.UnMois, aujourdhui)
        assertEquals(
            "Humeur du 1 novembre au 30 novembre. 1 jour noté. Moyenne 4 sur 5, de 4 à 4.",
            descriptionSerie("Humeur", e.humeur, e),
        )
        assertEquals(
            "Énergie du 1 novembre au 30 novembre. 1 jour noté. Moyenne 3 sur 5, de 3 à 3.",
            descriptionSerie("Énergie", e.energie, e),
        )
        val vide = Evolution.calculer(historique, emptyList(), PeriodeGraphique.UnMois, aujourdhui)
        assertTrue(descriptionSerie("Douleur", vide.douleur, vide).endsWith("Rien de noté."))
    }

    @Test
    fun `talkback lit chaque duree et la moyenne`() {
        val durees = listOf(
            DureeCycleGraphique(LocalDate.of(2026, 9, 5), 28, true),
            DureeCycleGraphique(LocalDate.of(2026, 10, 3), 10, false),
        )
        assertEquals(
            "Durée des cycles. Cycle de septembre : 28 jours. Cycle d'octobre : 10 jours, hors moyenne. Moyenne 28 jours.",
            descriptionDurees(durees, 28.0),
        )
    }
}
