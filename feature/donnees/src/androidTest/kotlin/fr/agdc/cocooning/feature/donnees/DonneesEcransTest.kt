package fr.agdc.cocooning.feature.donnees

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Écrans « Mes données », effacement, confidentialité et accord du cycle, à 100 et 200 % de police. */
@RunWith(AndroidJUnit4::class)
class DonneesEcransTest {

    @get:Rule
    val compose = createComposeRule()

    private class Faux(
        var code: String = "2468",
        var resultat: ResultatEffacement = ResultatEffacement.Fait,
        codeActif: Boolean = true,
    ) : DonneesPersonnelles {
        val effacements = mutableListOf<Effacement>()
        override val cycleEffacable: Flow<Boolean> = flowOf(true)
        override val codeExige = MutableStateFlow(codeActif)
        override val partenaire: Flow<String?> = flowOf("Yassine")
        override suspend fun telephone() = listOf(Quantite("Messages", 1240), Quantite("Notes", 14), Quantite("Jours notés", 212))
        override suspend fun serveur(): EtatServeur = EtatServeur.Connu(DonneesApercu)
        override suspend fun exporter(cible: Uri) = Unit
        override suspend fun verifierCode(code: String): VerificationCode =
            if (code == this.code) VerificationCode.Bon else VerificationCode.Faux(3)
        override suspend fun effacer(quoi: Effacement): ResultatEffacement {
            effacements += quoi
            return resultat
        }
    }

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

    private fun pourcent(echelle: Float) = (echelle * 100).toInt()

    private fun mesDonnees(echelle: Float) {
        val vm = MesDonneesViewModel(Faux())
        var effacer: Effacement? = null
        compose.setContent {
            Police(echelle) {
                val etat by vm.etat.collectAsStateWithLifecycle()
                EcranMesDonnees(etat, ActionsMesDonnees(onEffacer = { effacer = it }))
            }
        }
        compose.onNodeWithText("Messages").assertIsDisplayed()
        compose.onNodeWithText("Firebase").performScrollTo().assertIsDisplayed()
        capturer("mes-donnees-${pourcent(echelle)}-haut")
        compose.onNodeWithText(TextesDonnees.EFFACER_COMPTE).performScrollTo().performClick()
        assertEquals(Effacement.Compte, effacer)
        capturer("mes-donnees-${pourcent(echelle)}-bas")
        compose.onNodeWithContentDescription("Aide : ${TextesDonnees.TITRE}").performScrollTo().performClick()
        compose.onNodeWithText("Compris").assertIsDisplayed().performClick()
    }

    @Test
    fun mes_donnees_a_100_pourcent() = mesDonnees(1f)

    @Test
    fun mes_donnees_a_200_pourcent() = mesDonnees(2f)

    private fun effacementCompte(echelle: Float) {
        val faux = Faux(resultat = ResultatEffacement.HorsLigne)
        val vm = EffacementViewModel(faux, Effacement.Compte)
        compose.setContent {
            Police(echelle) { EffacementRoute(vm, onRetour = {}, onFait = {}) }
        }
        compose.onNodeWithText("Reste chez Yassine").performScrollTo().assertIsDisplayed()
        val bouton = compose.onNodeWithText(TextesEffacement.BOUTON)
        bouton.performScrollTo().assertIsNotEnabled()
        capturer("effacement-${pourcent(echelle)}-vide")

        // Le mot seul ne suffit pas : le code du verrou est demandé.
        compose.onNode(hasSetTextAction() and hasContentDescription(TextesEffacement.CHAMP_MOT)).performScrollTo().performTextInput("effacer")
        bouton.performScrollTo().assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasContentDescription(TextesEffacement.CHAMP_CODE)).performScrollTo().performTextInput("1111")
        bouton.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Code faux.").performScrollTo().assertIsDisplayed()
        assertTrue(faux.effacements.isEmpty())

        compose.onNode(hasSetTextAction() and hasContentDescription(TextesEffacement.CHAMP_CODE)).performScrollTo().performTextInput("2468")
        bouton.performScrollTo().performClick()
        compose.onNodeWithText("Pas de connexion au serveur. Réessaie plus tard.").performScrollTo().assertIsDisplayed()
        assertEquals(listOf(Effacement.Compte), faux.effacements)
        capturer("effacement-${pourcent(echelle)}-hors-ligne")
    }

    @Test
    fun effacer_le_compte_a_100_pourcent() = effacementCompte(1f)

    @Test
    fun effacer_le_compte_a_200_pourcent() = effacementCompte(2f)

    @Test
    fun effacer_le_cycle_sans_verrou_ferme_l_ecran() {
        val faux = Faux(codeActif = false)
        val vm = EffacementViewModel(faux, Effacement.Cycle)
        var fait = 0
        compose.setContent { Police(1f) { EffacementRoute(vm, onRetour = {}, onFait = { fait++ }) } }
        compose.onNodeWithText("Reste chez Yassine").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasContentDescription(TextesEffacement.CHAMP_CODE)).assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasContentDescription(TextesEffacement.CHAMP_MOT)).performTextInput("EFFACER")
        compose.onNodeWithText(TextesEffacement.BOUTON).performScrollTo().performClick()
        compose.waitUntil(5_000) { fait == 1 }
        assertEquals(listOf(Effacement.Cycle), faux.effacements)
    }

    private fun confidentialite(echelle: Float) {
        compose.setContent { Police(echelle) { EcranConfidentialite(onRetour = {}) } }
        compose.onNodeWithText(TextesConfidentialite.RESUME).assertIsDisplayed()
        capturer("confidentialite-${pourcent(echelle)}-haut")
        compose.onNodeWithText("Tes droits").performScrollTo().assertIsDisplayed()
        capturer("confidentialite-${pourcent(echelle)}-bas")
    }

    @Test
    fun confidentialite_a_100_pourcent() = confidentialite(1f)

    @Test
    fun confidentialite_a_200_pourcent() = confidentialite(2f)

    private fun consentement(echelle: Float) {
        var accepte = 0
        compose.setContent {
            Police(echelle) { EcranConsentementCycle(onAccepter = { accepte++ }, onPlusTard = {}, onConfidentialite = {}) }
        }
        capturer("consentement-${pourcent(echelle)}")
        compose.onNodeWithText(TextesConsentement.ACCEPTER).performScrollTo().performClick()
        assertEquals(1, accepte)
    }

    @Test
    fun consentement_a_100_pourcent() = consentement(1f)

    @Test
    fun consentement_a_200_pourcent() = consentement(2f)
}
