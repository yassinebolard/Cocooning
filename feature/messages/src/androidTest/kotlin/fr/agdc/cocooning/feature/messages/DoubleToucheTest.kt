package fr.agdc.cocooning.feature.messages

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Double tap et appui long sur un message quand l'écran se recompose pendant le geste (sur appareil).
 * Régression du 03/12 : chaque recomposition relançait l'écoute du geste, le premier toucher
 * était oublié et le double tap ne posait plus la réaction.
 */
@RunWith(AndroidJUnit4::class)
class DoubleToucheTest {

    @get:Rule
    val regle = createComposeRule()

    /** Une bulle dont l'écran se recompose à chaque appui, avec de nouveaux rappels chaque fois. */
    private fun bulle(onDoubleTouche: () -> Unit = {}, onAppuiLong: () -> Unit = {}, recompositions: () -> Unit = {}) {
        regle.setContent {
            var appuis by remember { mutableIntStateOf(0) }
            // Vu avant la bulle : compte chaque appui, ce qui recompose l'écran entre les deux touchers.
            Box(
                Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        appuis++
                    }
                },
            ) {
                val vu = appuis
                recompositions()
                Box(
                    Modifier
                        .size(200.dp)
                        .testTag(BULLE)
                        .appuiLong { if (vu >= 0) onAppuiLong() }
                        .doubleTouche(actif = true) { if (vu >= 0) onDoubleTouche() },
                )
            }
        }
    }

    @Test
    fun leDoubleTapPoseLaReactionMalgreLesRecompositions() {
        var reactions = 0
        var recompositions = 0
        bulle(onDoubleTouche = { reactions++ }, recompositions = { recompositions++ })

        regle.onNodeWithTag(BULLE).performTouchInput { doubleClick() }
        regle.waitForIdle()

        assertTrue("l'écran doit s'être recomposé pendant le geste", recompositions > 1)
        assertEquals(1, reactions)
    }

    @Test
    fun lAppuiLongOuvreToujoursLeMenu() {
        var menus = 0
        bulle(onAppuiLong = { menus++ })

        regle.onNodeWithTag(BULLE).performTouchInput { longClick() }
        regle.waitForIdle()

        assertEquals(1, menus)
    }

    private companion object {
        const val BULLE = "bulle"
    }
}
