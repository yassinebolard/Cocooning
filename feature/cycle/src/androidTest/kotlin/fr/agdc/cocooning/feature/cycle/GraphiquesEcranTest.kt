package fr.agdc.cocooning.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.donnees.SourceCyclesMemoire
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Écran des graphiques du cycle (EF-CYC-10), à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class GraphiquesEcranTest {

    @get:Rule
    val compose = createComposeRule()

    private val aujourdhui = LocalDate.of(2026, 11, 30)
    private val historique = (0..7).map { i ->
        val debut = LocalDate.of(2026, 4, 10).plusDays(28L * i + (i % 3))
        CycleSaisi(i.toLong(), debut, debut.plusDays(4))
    }
    private val journees = (0 until 90 step 3).map { i ->
        Journee(
            aujourdhui.minusDays(i.toLong()),
            humeur = Humeur.entries[i % 5],
            energie = 1 + i % 5,
            intensiteDouleur = i % 11,
        )
    }

    private fun vm() = GraphiquesCycleViewModel(
        DependancesCycle(
            CycleRepositoryLocal(SourceCyclesMemoire(historique, ParametresCycle())),
            Clock.fixed(aujourdhui.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()),
            flowOf(aujourdhui),
            JournalCycleMemoire(journees),
        ),
    )

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    private fun verifier(echelle: Float) {
        val vm = vm()
        compose.setContent { Police(echelle) { GraphiquesCycleRoute(vm, onRetour = {}) } }
        compose.onNodeWithText("Durée des cycles").assertExists()
        compose.onNodeWithContentDescription("Durée des cycles.", substring = true).assertExists()
        compose.onNodeWithText("3 mois").assertIsSelected()
        compose.onNodeWithContentDescription("Humeur du 2 septembre", substring = true).performScrollTo()
        compose.onNodeWithContentDescription("Douleur du 2 septembre", substring = true).performScrollTo()
        compose.onNodeWithText("1 mois").performScrollTo().performClick()
        compose.onNodeWithText("1 mois").assertIsSelected()
        compose.onNodeWithContentDescription("Énergie du 1 novembre", substring = true).performScrollTo()
        compose.onNodeWithContentDescription("Revenir à mon cycle").assertExists()
    }

    @Test
    fun graphiques_a_100_pourcent() = verifier(1f)

    @Test
    fun graphiques_a_200_pourcent() = verifier(2f)
}
