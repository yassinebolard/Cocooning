package fr.agdc.cocooning.designsystem.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import org.junit.Rule
import org.junit.Test

/** Barre flottante : onglets lus comme tels, cibles de 48 dp, libellés à 100 et 200 %. */
class CocoNavigationBarTest {

    @get:Rule
    val regle = createComposeRule()

    private val estUnOnglet = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun ongletsSelectionnablesAvecCiblesDe48dp() {
        regle.setContent {
            var selection by remember { mutableIntStateOf(0) }
            CocooningTheme(sombre = false) {
                CocoNavigationBar(destinationsPrincipales(nonLus = 3), selection, { selection = it })
            }
        }
        regle.onAllNodes(estUnOnglet).assertCountEquals(5)
        onglet("Accueil").assertIsSelected()
        onglet("Notes").assertIsNotSelected().performClick()
        onglet("Notes").assertIsSelected()
        onglet("Accueil").assertIsNotSelected()
        listOf("Accueil", "Messages", "Cycle", "Notes", "Calendrier").forEach {
            onglet(it).assertHeightIsAtLeast(Dimens.MinTouchTarget).assertWidthIsAtLeast(Dimens.MinTouchTarget)
        }
    }

    /** Un onglet par son libellé, affiché ou seulement lu par TalkBack (icône seule). */
    private fun onglet(libelle: String) =
        regle.onNode(estUnOnglet and (hasText(libelle) or hasContentDescription(libelle)))

    @Test
    fun a200PourCentSeulLOngletActifGardeSonLibelle() {
        regle.setContent {
            val densite = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densite.density, 2f)) {
                CocooningTheme(sombre = true) {
                    CocoNavigationBar(destinationsPrincipales(nonLus = 3), selection = 2, onSelection = {})
                }
            }
        }
        regle.onAllNodesWithText("Cycle").assertCountEquals(1)
        regle.onAllNodesWithText("Accueil").assertCountEquals(0)
        // TalkBack lit quand même chaque onglet, et le nombre de non lus.
        regle.onNodeWithContentDescription("Accueil").assertIsNotSelected()
        regle.onNodeWithContentDescription("Messages")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "3 non lus"))
        regle.onNodeWithText("Cycle").assertIsSelected()
    }
}
