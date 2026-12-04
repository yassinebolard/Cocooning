package fr.agdc.cocooning.designsystem.components

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.icons.CocoIcons
import org.junit.Rule
import org.junit.Test

/** « Clore l'alerte » sur le rouge de l'alerte reçue : présent et cliquable (correctif du 30/11/2026). */
class SosBoutonSecondaireTest {

    @get:Rule
    val regle = createComposeRule()

    @Test
    fun cloreLAlerteEstAfficheSurLeRouge() {
        val alerte = AlerteSosRecue(
            prenom = "Myla",
            ageSecondes = 74,
            position = PositionAlerte(45.7578, 4.8320, "12 rue des Lilas, Lyon 3e", 4, 8),
            batteriePourcent = 23,
            etat = EtatAlerteRecue.Vue,
        )
        regle.setContent {
            CocooningTheme {
                SosAlertScreen(
                    alerte = alerte,
                    onItineraire = {},
                    onAppeler = {},
                    onAppeler112 = {},
                    onJaiVu = {},
                    onFermer = {},
                    afficherCarte = false,
                ) { SosBoutonSecondaire(texte = "Clore l'alerte", onClick = {}, icone = CocoIcons.Cadenas) }
            }
        }
        regle.onNodeWithText("Clore l'alerte").assertIsDisplayed().assertHasClickAction()
    }
}
