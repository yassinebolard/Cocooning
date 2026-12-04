package fr.agdc.cocooning.feature.configuration

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.core.profil.ModeCycle
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.designsystem.CocooningTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Réglages > Notifications (EF-NTF-04 et 05), à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class NotificationsEcranTest {

    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    private fun capturer(nom: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val dossier = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "captures").apply { mkdirs() }
        File(dossier, "$nom.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun chezMonsieur(echelle: Float) {
        var reglages by mutableStateOf(ReglagesNotifications())
        var sos = 0
        compose.setContent {
            Police(echelle) {
                EcranNotifications(
                    notifications = reglages,
                    modeCycle = ModeCycle.ResumesPartages(mapOf("m" to "Alex")),
                    actions = ActionsNotifications(
                        onCalendrier = { reglages = reglages.copy(calendrier = it) },
                        onNotes = { reglages = reglages.copy(notes = it) },
                        onEcranVerrouille = { reglages = reglages.copy(ecranVerrouille = it) },
                        onSilence = { reglages = reglages.copy(silence = it(reglages.silence)) },
                        onSos = { sos++ },
                    ),
                )
            }
        }
        capturer("notifications-${(echelle * 100).toInt()}-haut")
        compose.onNodeWithText("Calendrier").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Calendrier").assertIsOff()
        compose.onNodeWithContentDescription("Heure d'envoi des alertes du cycle : 06:00. Changer")
            .performScrollTo().assertIsDisplayed()

        // Plage coupée : aucune heure à régler.
        compose.onNodeWithContentDescription("Début de la plage : 22:00. Changer").assertDoesNotExist()
        compose.onNodeWithText("Ne pas déranger").performScrollTo().assertIsOff().performClick()
        compose.onNodeWithContentDescription("Début de la plage : 22:00. Changer").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Fin de la plage : 07:00. Changer").performScrollTo().assertIsDisplayed()
        capturer("notifications-${(echelle * 100).toInt()}-plage")

        // Le cadran s'ouvre et se valide.
        compose.onNodeWithContentDescription("Fin de la plage : 07:00. Changer").performClick()
        compose.onNodeWithText("Choisir").assertIsDisplayed().performClick()

        compose.onNodeWithText("S.O.S").performScrollTo().performClick()
        assertEquals(1, sos)
        compose.onNodeWithText("Son et vibration").performScrollTo().assertIsDisplayed()
        capturer("notifications-${(echelle * 100).toInt()}-bas")

        compose.onNodeWithContentDescription("Aide : Ne pas déranger").performScrollTo().performClick()
        compose.onNodeWithText("Le S.O.S sonne quand même.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Compris").assertIsDisplayed().performClick()
    }

    @Test
    fun chez_monsieur_a_100_pourcent() = chezMonsieur(1f)

    @Test
    fun chez_monsieur_a_200_pourcent() = chezMonsieur(2f)

    @Test
    fun chez_madame_le_point_du_jour_remplace_les_alertes_du_cycle() {
        compose.setContent {
            Police(2f) {
                EcranNotifications(
                    notifications = ReglagesNotifications(),
                    modeCycle = ModeCycle.SuiviPersonnel,
                    actions = ActionsNotifications(),
                    pointDuJour = { androidx.compose.material3.Text("Point du jour") },
                )
            }
        }
        compose.onNodeWithText("Point du jour").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Heure d'envoi des alertes du cycle : 06:00. Changer").assertDoesNotExist()
    }
}
