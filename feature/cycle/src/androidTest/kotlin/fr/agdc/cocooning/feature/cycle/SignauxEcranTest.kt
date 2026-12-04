package fr.agdc.cocooning.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.donnees.SourceCyclesMemoire
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Données qui donnent les cinq signaux médicaux (EF-CYC-11), partagées avec les captures. */
internal object DonneesSignaux {
    private val depart = LocalDate.of(2026, 8, 1)
    val historique: List<CycleSaisi> = (0..3).map { i ->
        val debut = depart.plusDays(22L * i)
        CycleSaisi(i + 1L, debut, debut.plusDays(if (i == 0) 8 else 4))
    }
    private val debuts = historique.map { it.debut }

    val aujourdhui: LocalDate =
        (CalculateurCycle.etat(historique, ParametresCycle(), debuts.last()) as EtatCycle.Suivi)
            .prochainesRegles.endInclusive.plusDays(8)

    private fun finDifficile(regles: LocalDate) = listOf(
        Journee(regles.minusDays(3), humeur = Humeur.Mal, emotions = setOf(Emotion.Irritable), concentration = Concentration.Oui),
        Journee(regles.minusDays(2), humeur = Humeur.TresMal, emotions = setOf(Emotion.Triste)),
        Journee(regles.plusDays(2), humeur = Humeur.Bien),
    )

    val journees: List<Journee> = listOf(3, 5, 7).mapIndexed { i, n ->
        Journee(debuts[i].plusDays(1), intensiteDouleur = n, antidouleur = if (i == 2) Antidouleur.Non else null)
    } + finDifficile(debuts[2]) + finDifficile(debuts[3])

    fun dependances(
        journal: JournalCycleMemoire = JournalCycleMemoire(journees),
        cycles: List<CycleSaisi> = historique,
        jour: LocalDate = aujourdhui,
    ) = DependancesCycle(
        CycleRepositoryLocal(SourceCyclesMemoire(cycles, ParametresCycle())),
        Clock.fixed(jour.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()),
        flowOf(jour),
        journal,
    )
}

/** Carte des signaux à montrer à un médecin et carte du 3114, à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class SignauxEcranTest {

    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    private fun signaux(echelle: Float) {
        val journal = JournalCycleMemoire(DonneesSignaux.journees)
        val dependances = DonneesSignaux.dependances(journal)
        val vm = CycleViewModel(dependances)
        compose.setContent {
            Police(echelle) {
                CycleRoute(vm, configuration = { error("déjà configuré") }, actions = ActionsCycle())
            }
        }
        compose.waitUntil(5_000) { (vm.etat.value as? CycleUiState.Pret)?.signaux?.size == SignalMedical.entries.size }
        // Interface allégée : la pastille « 🩺 N à voir » ouvre la carte dans une feuille.
        compose.onNodeWithContentDescription("$TITRE_SIGNAUX :", substring = true).performScrollTo().performClick()
        compose.onNodeWithText(TITRE_SIGNAUX).performScrollTo()
        compose.onNodeWithContentDescription("Aide : $TITRE_SIGNAUX").assertExists()
        SignalMedical.entries.forEach { signal ->
            compose.onNodeWithText(libelle(signal)).performScrollTo()
            compose.onNodeWithContentDescription("Aide : ${libelle(signal)}").assertExists()
        }
        compose.onNodeWithContentDescription("Aide : ${libelle(SignalMedical.RetardDeRegles)}").performScrollTo().performClick()
        compose.onNodeWithText(aide(SignalMedical.RetardDeRegles)).assertExists()
        compose.onNodeWithText("Compris").performClick()

        compose.onNodeWithText("Masquer").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTextCount(TITRE_SIGNAUX) == 0 }
        assertEquals(SignalMedical.entries.toSet(), runBlocking { journal.signauxMasques().first() })
    }

    @Test
    fun signaux_a_100_pourcent() = signaux(1f)

    @Test
    fun signaux_a_200_pourcent() = signaux(2f)

    @Test
    fun besoin_de_parler_depuis_l_aide() {
        val vm = CycleViewModel(DonneesSignaux.dependances())
        compose.setContent { Police(2f) { CycleRoute(vm, configuration = { error("déjà configuré") }, actions = ActionsCycle()) } }
        compose.onNodeWithContentDescription("Aide : Mon cycle").performClick()
        compose.onNodeWithText("Besoin de parler ?").performClick()
        compose.onNodeWithContentDescription("Appeler le 3114").performScrollTo()
        compose.onNodeWithContentDescription("Appeler le 15").performScrollTo()
        compose.onNodeWithContentDescription("Appeler le 112").performScrollTo()
        compose.onNodeWithContentDescription("Fermer").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescriptionCount("Appeler le 3114") == 0 }
    }

    private fun detresse(echelle: Float) {
        val jour = LocalDate.of(2026, 11, 12)
        val cycles = listOf(CycleSaisi(1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5)))
        val journal = JournalCycleMemoire(listOf(Journee(jour, humeur = Humeur.TresMal)))
        val dependances = DonneesSignaux.dependances(journal, cycles, jour)
        var fermetures = 0
        // Un seul setContent par test : le second ViewModel remplace le premier dans le même écran.
        var vm by mutableStateOf(QuestionnaireViewModel(dependances, null))
        compose.setContent { Police(echelle) { QuestionnaireRoute(vm, onFermer = { fermetures++ }, onReglages = {}) } }
        compose.onNodeWithText("Terminé").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Appeler le 3114").performScrollTo()
        compose.onNodeWithText("Ça a l'air dur en ce moment.").assertExists()
        compose.onNodeWithContentDescription("Aide : Le 3114").assertExists()
        assertEquals(0, fermetures)
        assertEquals(jour, runBlocking { journal.detresseVueLe() })
        compose.onNodeWithText("Fermer").performScrollTo().performClick()
        compose.waitUntil(5_000) { fermetures == 1 }

        // Une fois par jour : le même jour, « Terminé » ferme directement.
        compose.runOnIdle { vm = QuestionnaireViewModel(dependances, null) }
        compose.onNodeWithText("Terminé").performScrollTo().performClick()
        compose.waitUntil(5_000) { fermetures == 2 }
        assertTrue(compose.onAllNodesWithContentDescriptionCount("Appeler le 3114") == 0)
    }

    @Test
    fun detresse_a_100_pourcent() = detresse(1f)

    @Test
    fun detresse_a_200_pourcent() = detresse(2f)

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(texte: String) =
        onAllNodes(androidx.compose.ui.test.hasText(texte)).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCount(texte: String) =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(texte)).fetchSemanticsNodes().size
}
