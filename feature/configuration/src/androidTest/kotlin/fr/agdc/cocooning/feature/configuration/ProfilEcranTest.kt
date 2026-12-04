package fr.agdc.cocooning.feature.configuration

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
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
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfilsMemoire
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.profil.PhotosProfilsMemoire
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Mon profil : couleur, photo (préparée hors écran), à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class ProfilEcranTest {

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

    /** Une vraie image de 1200 x 800 réduite par [PhotoProfil.carre]. */
    private fun photoPreparee(): ByteArray {
        val image = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 120, 160)) }
        return PhotoProfil.carre(image)
    }

    private fun profil(echelle: Float) {
        val magasin = MagasinProfilsMemoire(EtatProfils(moi = Profil("Alex", Sexe.Femme)))
        val photos = PhotosProfilsMemoire()
        val jpeg = photoPreparee()
        val vm = ProfilViewModel(magasin, photos) { jpeg }
        compose.setContent { Police(echelle) { ProfilRoute(vm, onRetour = {}) } }

        compose.onNodeWithContentDescription("Mon initiale sur ma couleur").assertExists()
        capturer("profil-${(echelle * 100).toInt()}")
        compose.onNodeWithContentDescription("Rose").performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { magasin.lire().moi?.couleur } == "rose" }
        compose.onNodeWithContentDescription("Rose").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))

        vm.photoChoisie("content://exemple/photo")
        compose.waitUntil(5_000) { runBlocking { photos.lire(PhotosProfils.MOI) } != null }
        compose.onNodeWithContentDescription("Ma photo").assertExists()
        compose.onNodeWithText("Retirer la photo").performScrollTo()
        capturer("profil-photo-${(echelle * 100).toInt()}")
        assertNotNull(runBlocking { magasin.lire().moi?.photo })
    }

    @Test
    fun profil_a_100_pourcent() = profil(1f)

    @Test
    fun profil_a_200_pourcent() = profil(2f)

    @Test
    fun la_photo_preparee_est_un_jpeg_carre_leger() {
        val jpeg = photoPreparee()
        assertTrue(jpeg.size <= PhotoProfil.POIDS_MAX)
        val relue = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        assertEquals(PhotoProfil.COTE, relue.width)
        assertEquals(PhotoProfil.COTE, relue.height)
    }

    @Test
    fun la_ligne_des_reglages_montre_le_prenom() {
        var ouvert = 0
        compose.setContent { Police(2f) { LigneProfil("Alex", CouleurProfil.Ciel, null, onClick = { ouvert++ }) } }
        compose.onNodeWithText("Alex").performClick()
        assertEquals(1, ouvert)
    }
}
