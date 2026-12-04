package fr.agdc.cocooning.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.export.FormatExport
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Écran « Pour le médecin » (EF-CYC-13), à 100 et 200 % de police, et ses deux entrées. */
@RunWith(AndroidJUnit4::class)
class ExportEcranTest {

    @get:Rule
    val compose = createComposeRule()

    private val dossier = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "exports-test")

    @After
    fun vider() {
        dossier.deleteRecursively()
    }

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    private fun ecran(echelle: Float) {
        val vm = ExportCycleViewModel(DonneesSignaux.dependances(), dossier)
        // L'écran sans état : le partage d'Android ne s'ouvre pas pendant le test.
        compose.setContent {
            Police(echelle) {
                val etat by vm.etat.collectAsState()
                EcranExportCycle(
                    etat = etat,
                    onPeriode = vm::choisirPeriode,
                    onFormat = vm::choisirFormat,
                    onHumeur = vm::inclureHumeur,
                    onPrenom = vm::changerPrenom,
                    onPartager = vm::partager,
                    onRetour = {},
                )
            }
        }
        compose.waitUntil(5_000) { vm.etat.value is ExportCycleUi.Pret }

        compose.onNodeWithText("6 mois").assertIsSelected()
        compose.onNodeWithText("PDF").assertIsSelected()
        compose.onNodeWithText("Tout").performScrollTo().performClick()
        compose.onNodeWithText("4 cycles").performScrollTo()
        compose.onNodeWithText("CSV").performScrollTo().performClick()
        compose.onNodeWithText("Inclure l'humeur").performScrollTo()
        compose.onNodeWithContentDescription("Prénom (facultatif)").performScrollTo()
        compose.onNodeWithText("Partager").performScrollTo()

        compose.onNodeWithContentDescription("Aide : $TITRE_EXPORT").performScrollTo().performClick()
        compose.onNodeWithText(AIDE_EXPORT[1]).assertExists()
        compose.onNodeWithText("Compris").performClick()

        // Le fichier est préparé sans ouvrir le partage (le ViewModel seul).
        vm.partager()
        val pret = runBlocking { withTimeout(10_000) { vm.fichiers.first() } }
        assertEquals(FormatExport.Csv, pret.format)
        assertTrue(pret.fichier.exists())
        assertEquals(dossier, pret.fichier.parentFile)
    }

    @Test
    fun export_a_100_pourcent() = ecran(1f)

    @Test
    fun export_a_200_pourcent() = ecran(2f)

    @Test
    fun etat_vide() {
        val vm = ExportCycleViewModel(DonneesSignaux.dependances(JournalCycleMemoire(), cycles = emptyList()), dossier)
        compose.setContent { Police(2f) { ExportCycleRoute(vm, onRetour = {}) } }
        compose.waitUntil(5_000) { vm.etat.value is ExportCycleUi.Pret }
        compose.onNodeWithText("Rien à exporter").performScrollTo()
        assertEquals(0, compose.onAllNodesWithTextCount("Partager"))
    }

    @Test
    fun entrees_depuis_l_onglet_cycle() {
        var ouvertures = 0
        val vm = CycleViewModel(DonneesSignaux.dependances())
        compose.setContent {
            Police(1f) {
                CycleRoute(vm, configuration = { error("déjà configuré") }, actions = ActionsCycle(onExport = { ouvertures++ }))
            }
        }
        compose.waitUntil(5_000) { (vm.etat.value as? CycleUiState.Pret)?.signaux?.isNotEmpty() == true }
        compose.onNodeWithContentDescription(TITRE_EXPORT).performClick()
        compose.onNodeWithContentDescription("$TITRE_SIGNAUX :", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Préparer le rendez-vous").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2, ouvertures) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(texte: String) =
        onAllNodes(androidx.compose.ui.test.hasText(texte)).fetchSemanticsNodes().size
}
