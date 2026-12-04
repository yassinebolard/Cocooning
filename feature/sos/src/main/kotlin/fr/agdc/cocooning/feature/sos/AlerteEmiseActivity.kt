package fr.agdc.cocooning.feature.sos

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.designsystem.CocooningTheme
import fr.agdc.cocooning.feature.sos.domaine.TextesSos
import kotlinx.coroutines.delay

/**
 * L'alerte que j'ai envoyée (EF-SOS-07 à 09) : reçue puis vue par le partenaire, position
 * partie, SMS de secours et 112 après 60 s sans réponse. Hors de la pile de navigation : la
 * notification de l'alerte la rouvre à tout moment.
 *
 * « Arrêter » demande toujours le code ou l'empreinte du téléphone, puis ferme l'écran. Pour une
 * vraie alerte, c'est un faux arrêt (cahier 6.8) : l'alerte continue en silence, car un agresseur
 * peut forcer ce geste. Seul le téléphone du partenaire la clôt, avec le code d'annulation.
 */
class AlerteEmiseActivity : ComponentActivity() {
    private var annonce by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        val centrale = centraleSos ?: run {
            finish()
            return
        }
        setContent {
            CocooningTheme {
                val etat by centrale.etat.collectAsStateWithLifecycle()
                var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
                var confirmerSansCode by remember { mutableStateOf(false) }
                var economie by remember { mutableStateOf(Batterie.economie(this)) }
                LaunchedEffect(economie) {
                    // Économie extrême (cahier 6.9) : l'écran peut s'éteindre, l'heure se rafraîchit moins.
                    if (economie) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    var tours = 0
                    while (true) {
                        delay(if (economie) 10_000 else 1_000)
                        maintenant = System.currentTimeMillis()
                        if (++tours % 30 == 0 || economie) economie = Batterie.economie(this@AlerteEmiseActivity)
                    }
                }
                val emise = etat.emise
                // Alerte cachée par « Arrêter » : cet écran ne doit jamais la remontrer.
                if (emise != null && emise.enCours && !emise.visible) {
                    LaunchedEffect(Unit) { finish() }
                    return@CocooningTheme
                }
                if (emise == null) {
                    LaunchedEffect(Unit) {
                        // Le service crée l'alerte juste après l'ouverture de cet écran.
                        delay(3_000)
                        if (centrale.etat.value.emise == null) finish()
                    }
                }
                EcranAlerteEmise(
                    emise = emise,
                    partenaire = centrale.prenoms.partenaire(),
                    numeroConnu = etat.reglages.numeroPartenaire.isNotBlank(),
                    maintenant = maintenant,
                    economie = economie,
                    annonce = annonce,
                    confirmerSansCode = confirmerSansCode,
                    onSms = {
                        val alerte = centrale.etat.value.emise ?: return@EcranAlerteEmise
                        annonce = ActionsTelephone.envoyerSms(
                            this, centrale.etat.value.reglages.numeroPartenaire, TextesSos.sms(centrale.prenoms.moi(), alerte),
                        )
                    },
                    onAppeler112 = { ActionsTelephone.appeler112(this) },
                    onAppelerPartenaire = { ActionsTelephone.appeler(this, centrale.etat.value.reglages.numeroPartenaire) },
                    onArreter = {
                        val alerte = centrale.etat.value.emise ?: return@EcranAlerteEmise
                        when {
                            // Une alerte d'essai s'arrête sans code : personne n'est en danger.
                            alerte.test -> centrale.demanderArret()
                            !telephoneProtege() -> confirmerSansCode = true
                            else -> verifierIdentite(::arretDemande)
                        }
                    },
                    onConfirmerSansCode = {
                        confirmerSansCode = false
                        arretDemande()
                    },
                    onAnnulerSansCode = { confirmerSansCode = false },
                    onFermer = {
                        centrale.oublierEmission()
                        finish()
                    },
                    onRetour = ::finish,
                    onPartagerEnDirect = {
                        annonce = ActionsTelephone.partagerEnDirect(this, centrale.etat.value.reglages.numeroPartenaire)
                    },
                )
            }
        }
    }

    /** Faux arrêt : l'écran se ferme comme pour un vrai arrêt, l'alerte continue (cahier 6.8). */
    private fun arretDemande() {
        centraleSos?.demanderArret()
        finish()
    }

    /** Le téléphone a un code, un schéma ou une empreinte : « Arrêter » passe par eux, pour paraître vrai. */
    private fun telephoneProtege(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure

    /**
     * Biométrie forte ou code du téléphone, au choix de l'utilisateur (EF-SOS-09). Ce n'est plus ce
     * qui protège l'alerte (elle continue de toute façon) : c'est ce qui rend le faux arrêt crédible.
     */
    private fun verifierIdentite(surReussite: () -> Unit) {
        val autorises = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val invite = BiometricPrompt.Builder(this)
            .setTitle("Arrêter l'alerte S.O.S")
            .setSubtitle("Confirme que c'est bien toi")
            .setAllowedAuthenticators(autorises)
            .build()
        invite.authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = surReussite()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                        annonce = "L'alerte continue : $errString"
                    }
                }
            },
        )
    }

    companion object {
        fun intention(context: Context): Intent =
            Intent(context, AlerteEmiseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun ouvrir(context: Context) {
            runCatching { context.startActivity(intention(context)) }
        }
    }
}
