package fr.agdc.cocooning.feature.notes

import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

/** Terminer valide le dessin avec ses traits ; sa zone de toucher fait 48 dp (bouton de 40 dp élargi). */
class EditeurDessinTest {

    @get:Rule
    val regle = createComposeRule()

    @Test
    fun terminerValideLeDessin() {
        var valide: Dessin? = null
        regle.setContent {
            CocooningTheme(sombre = false) {
                EditeurDessin(initial = Dessin(), onValider = { valide = it }, onFermer = {})
            }
        }
        regle.onNodeWithContentDescription("Feuille de dessin", substring = true)
            .performTouchInput { swipe(topLeft + center / 2f, center, durationMillis = 300) }
        regle.onNodeWithContentDescription("Terminer")
            .assertTouchHeightIsEqualTo(Dimens.MinTouchTarget)
            .assertTouchWidthIsEqualTo(Dimens.MinTouchTarget)
            .performClick()
        regle.waitForIdle()
        assertNotNull(valide)
        assertEquals(1, valide!!.traits.size)
    }
}
