package fr.agdc.cocooning.feature.sauvegarde

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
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
import fr.agdc.cocooning.designsystem.CocooningTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Écrans de la sauvegarde automatique et du transfert, à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class SauvegardeEcransTest {

    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    /** Capture gardée dans les fichiers du paquet de test, pour la relire avec adb pull. */
    private fun capturer(nom: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val dossier = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "captures").apply { mkdirs() }
        File(dossier, "$nom.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun reglages(echelle: Float) {
        var phrase = 0
        var transfert = 0
        compose.setContent {
            Police(echelle) {
                EcranSauvegarde(
                    etat = EtatEcranSauvegarde(active = true, derniere = Instant.parse("2026-12-01T02:12:00Z")),
                    actions = ActionsSauvegarde(onChangerPhrase = { phrase++ }, onNouveauTelephone = { transfert++ }),
                    zone = ZoneId.of("Europe/Paris"),
                    aujourdhui = LocalDate.of(2026, 12, 1),
                )
            }
        }
        compose.onNodeWithText("Dernière : aujourd'hui, 03:12").assertExists()
        capturer("reglages-sauvegarde-${(echelle * 100).toInt()}")
        compose.onNodeWithText("Automatique").performClick()
        compose.onNodeWithText("Nouveau téléphone").performScrollTo().performClick()
        compose.onNodeWithText("Exporter un fichier").performScrollTo()
        assertEquals(1, phrase)
        assertEquals(1, transfert)
        compose.onNodeWithContentDescription("Aide : Sauvegarde").performClick()
        compose.onNodeWithText("Compris").performClick()
    }

    @Test
    fun reglages_a_100_pourcent() = reglages(1f)

    @Test
    fun reglages_a_200_pourcent() = reglages(2f)

    private fun phrase(echelle: Float) {
        var activer = 0
        compose.setContent {
            Police(echelle) {
                EcranExport(
                    formulaire = FormulaireExport(mode = ModePhrase.Automatique, phrase = "parapluie violet mange trois cerises"),
                    actions = ActionsExport(onActiver = { activer++ }),
                )
            }
        }
        capturer("phrase-${(echelle * 100).toInt()}")
        compose.onNodeWithText("J'ai noté ma phrase").performScrollTo()
        compose.onNodeWithText("Activer").performScrollTo().performClick()
        assertEquals(1, activer)
    }

    @Test
    fun phrase_a_100_pourcent() = phrase(1f)

    @Test
    fun phrase_a_200_pourcent() = phrase(2f)

    private fun restauration(echelle: Float) {
        val choisies = mutableListOf<SourceRestauration>()
        compose.setContent {
            Police(echelle) { EcranRestauration(formulaire = FormulaireRestauration(), actions = ActionsRestauration(onSource = { choisies += it })) }
        }
        capturer("restaurer-${(echelle * 100).toInt()}")
        compose.onNodeWithText("Avec ma phrase").performScrollTo().performClick()
        compose.onNodeWithText("Ancien téléphone").performScrollTo().performClick()
        compose.onNodeWithText("Fichier").performScrollTo().performClick()
        assertEquals(listOf(SourceRestauration.Phrase, SourceRestauration.AncienTelephone, SourceRestauration.Fichier), choisies)
    }

    @Test
    fun restauration_a_100_pourcent() = restauration(1f)

    @Test
    fun restauration_a_200_pourcent() = restauration(2f)

    private fun transfert(echelle: Float) {
        compose.setContent {
            Police(echelle) {
                EcranTransfert(
                    etat = EtatEcranTransfert.Pret(CodeTransfert.pourQr("exemple", ByteArray(32) { it.toByte() }), Instant.EPOCH),
                    onReessayer = {},
                    onRetour = {},
                )
            }
        }
        compose.onNodeWithContentDescription("QR code du transfert, à scanner avec le nouveau téléphone").performScrollTo()
        compose.onNodeWithText("Valable 15 minutes.").performScrollTo()
        capturer("transfert-${(echelle * 100).toInt()}")
    }

    @Test
    fun transfert_a_100_pourcent() = transfert(1f)

    @Test
    fun transfert_a_200_pourcent() = transfert(2f)
}
