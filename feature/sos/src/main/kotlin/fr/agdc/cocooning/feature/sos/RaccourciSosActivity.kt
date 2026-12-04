package fr.agdc.cocooning.feature.sos

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.lifecycleScope
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.components.CocoButton
import fr.agdc.cocooning.designsystem.components.CocoButtonStyle
import fr.agdc.cocooning.designsystem.components.SosButton
import fr.agdc.cocooning.feature.sos.domaine.RaccourcisSos
import kotlinx.coroutines.launch

/**
 * L'écran ouvert par la tuile Réglages rapides et par le widget (EF-SOS-01) : le bouton S.O.S seul,
 * avec le même geste que sur l'accueil (maintien de 3 s, puis 5 s pour annuler, EF-SOS-02). Un
 * simple toucher sur la tuile ou le widget n'envoie donc jamais rien.
 *
 * Par-dessus l'écran verrouillé et hors du verrou de l'appli, comme les autres écrans S.O.S.
 * Quitter l'écran (retour, accueil, écran éteint) avant la fin annule : rien ne part.
 */
class RaccourciSosActivity : ComponentActivity() {
    private var declenche = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val centrale = centraleSos ?: run {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        lifecycleScope.launch {
            // État relu sur le disque : au démarrage à froid, l'état en mémoire n'est pas encore chargé.
            val etat = centrale.lire()
            if (RaccourcisSos.ouverture(etat) == RaccourcisSos.Ouverture.SuiviAlerte) {
                AlerteEmiseActivity.ouvrir(this@RaccourciSosActivity)
                finish()
                return@launch
            }
            val partenaire = centrale.prenoms.partenaire()
            setContent {
                CocooningTheme {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .safeDrawingPadding()
                            .padding(Dimens.Space5),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "S.O.S",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = RaccourcisSos.consigne(partenaire),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = Dimens.Space3, bottom = Dimens.Space5),
                        )
                        SosButton(
                            nomPartenaire = partenaire,
                            // Fin du compte à rebours de 5 s : l'alerte part et son écran de suivi s'ouvre (EF-SOS-03).
                            onDeclenche = {
                                declenche = true
                                centrale.declencher(test = false)
                                finish()
                            },
                        )
                        Spacer(Modifier.height(Dimens.Space6))
                        CocoButton(texte = "Fermer", onClick = ::finish, style = CocoButtonStyle.Contour)
                    }
                }
            }
        }
    }

    /** Écran quitté avant la fin du maintien ou du compte à rebours : on annule, rien n'est envoyé. */
    override fun onStop() {
        super.onStop()
        if (!declenche && !isChangingConfigurations) finish()
    }

    companion object {
        fun intention(context: Context): Intent =
            Intent(context, RaccourciSosActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}
