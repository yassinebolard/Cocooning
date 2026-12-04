package fr.agdc.cocooning.feature.sos

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.designsystem.components.AlerteSosRecue
import fr.agdc.cocooning.designsystem.components.EtatAlerteRecue
import fr.agdc.cocooning.designsystem.components.PositionAlerte
import fr.agdc.cocooning.designsystem.components.SosAlertScreen
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * L'alerte reçue, en plein écran, par-dessus l'écran verrouillé (EF-SOS-05 et 06). Ouverte par la
 * notification plein écran du service de sonnerie, ou directement quand l'appli est à l'écran.
 * Hors de la pile de navigation de l'appli : elle s'affiche quel que soit l'écran ouvert (EF-SOS-01).
 */
class AlerteRecueActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        val centrale = centraleSos ?: run {
            finish()
            return
        }
        setContent {
            CocooningTheme {
                EcranAlerteRecue(centrale, onFini = ::finish)
            }
        }
    }

    @Composable
    private fun EcranAlerteRecue(centrale: CentraleSos, onFini: () -> Unit) {
        val etat by centrale.etat.collectAsStateWithLifecycle()
        var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var economie by remember { mutableStateOf(Batterie.economie(this)) }
        LaunchedEffect(economie) {
            // Économie extrême (cahier 6.9) : écran noir sans carte, l'heure se rafraîchit moins.
            var tours = 0
            while (true) {
                delay(if (economie) 10_000 else 1_000)
                maintenant = System.currentTimeMillis()
                if (++tours % 30 == 0 || economie) economie = Batterie.economie(this@AlerteRecueActivity)
            }
        }
        val alerte = etat.recueAffichee(maintenant)
        if (alerte == null) {
            LaunchedEffect(Unit) {
                // L'état se charge encore à l'ouverture : on ne ferme qu'après un court délai.
                delay(2_000)
                if (centrale.etat.value.recueAffichee(System.currentTimeMillis()) == null) onFini()
            }
            return
        }
        val nom = centrale.nom(alerte.auteur)
        val numero = etat.reglages.numeroPartenaire
        SosAlertScreen(
            alerte = versEcran(alerte, nom, maintenant),
            onItineraire = { alerte.derniere?.let { ActionsTelephone.itineraire(this, it, nom) } },
            onAppeler = { ActionsTelephone.appeler(this, numero) },
            onAppeler112 = { ActionsTelephone.appeler112(this) },
            onJaiVu = { centrale.jaiVu(alerte.id) },
            onFermer = {
                centrale.fermer(alerte.id)
                onFini()
            },
            economie = economie,
            complements = {
                ComplementsAlerteRecue(
                    alerte = alerte,
                    nom = nom,
                    maintenant = maintenant,
                    onClore = { code -> centrale.clore(alerte.id, code) },
                    onCloreSansCode = { centrale.cloreSansCode(alerte.id) },
                    onMaintenir = { centrale.maintenir(alerte.id) },
                )
            },
        )
    }

    companion object {
        fun intention(context: Context): Intent =
            Intent(context, AlerteRecueActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Depuis la carte de l'accueil. */
        fun ouvrir(context: Context) {
            runCatching { context.startActivity(intention(context)) }
        }

        internal fun versEcran(alerte: AlerteRecueSos, nom: String, maintenant: Long) = AlerteSosRecue(
            prenom = nom,
            ageSecondes = ((maintenant - alerte.declencheeLe) / 1000).coerceAtLeast(0),
            position = alerte.derniere?.let {
                PositionAlerte(
                    latitude = it.latitude,
                    longitude = it.longitude,
                    adresse = alerte.adresse,
                    precisionMetres = it.precision.roundToInt(),
                    ageSecondes = ((maintenant - it.mesureeLe) / 1000).coerceAtLeast(0),
                )
            },
            batteriePourcent = alerte.batterie,
            test = alerte.test,
            etat = when {
                alerte.terminee(maintenant) -> EtatAlerteRecue.Terminee
                alerte.vueLe != null -> EtatAlerteRecue.Vue
                else -> EtatAlerteRecue.Active
            },
            titreFin = when {
                alerte.closeLe != null -> "Tu as clos l'alerte de $nom"
                alerte.test -> "$nom a fini son essai"
                else -> null
            },
            detailFin = when {
                alerte.closeLe != null -> "$nom n'envoie plus sa position. Tu peux encore l'appeler."
                alerte.termineeLe == null -> "Plus de nouvelles depuis 72 heures. Tu peux encore l'appeler."
                alerte.finProgrammeeActive != null -> "Close par sa phrase de sauvegarde. Tu peux encore l'appeler."
                else -> null
            },
        )
    }
}
