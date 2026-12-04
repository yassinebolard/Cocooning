package fr.agdc.cocooning.feature.verrou

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.crypto.Cipher

/**
 * Branche le [Verrou] sur le cycle de vie de l'écran principal : vérification au retour et toutes
 * les 5 s au premier plan (clavier ouvert compté comme une activité), début de l'inactivité au départ, aperçu masqué dans les applis récentes
 * tant que le verrou est actif (Android 13 et plus). L'activité doit aussi appeler
 * [Verrou.interaction] depuis `onUserInteraction`.
 */
object GardienVerrou {
    private const val VERIFICATION_MS = 5_000L

    fun attacher(activite: ComponentActivity, verrou: Verrou) {
        activite.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = verrou.verifier()

            override fun onStop(owner: LifecycleOwner) {
                if (!activite.isChangingConfigurations) verrou.quitte()
            }
        })
        activite.lifecycleScope.launch {
            activite.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(VERIFICATION_MS)
                    // La frappe au clavier ne passe pas par onUserInteraction : clavier ouvert = activité.
                    val insets = ViewCompat.getRootWindowInsets(activite.window.decorView)
                    if (insets?.isVisible(WindowInsetsCompat.Type.ime()) == true) verrou.interaction()
                    verrou.verifier()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activite.lifecycleScope.launch {
                verrou.etat.collect { activite.setRecentsScreenshotEnabled(!it.reglages.actif) }
            }
        }
    }
}

/** Invite d'empreinte du système, biométrie forte seulement, liée à un chiffreur du Keystore. */
object InviteBiometrie {

    /** Vrai si le téléphone a une biométrie forte enregistrée. */
    fun disponible(context: Context): Boolean =
        context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Affiche l'invite. [surReussite] reçoit le chiffreur à prouver ; [surEchec] est appelé pour
     * une erreur définitive (trop d'essais, capteur absent), jamais pour un simple « Annuler » ni
     * pour un doigt non reconnu (l'invite laisse réessayer).
     */
    fun afficher(
        context: Context,
        titre: String,
        chiffreur: Cipher,
        boutonRepli: String,
        surReussite: (Cipher?) -> Unit,
        surEchec: (CharSequence) -> Unit = {},
    ): CancellationSignal {
        val annulation = CancellationSignal()
        val invite = BiometricPrompt.Builder(context)
            .setTitle(titre)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton(boutonRepli, context.mainExecutor) { _, _ -> }
            .setConfirmationRequired(false)
            .build()
        invite.authenticate(
            BiometricPrompt.CryptoObject(chiffreur),
            annulation,
            context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                    surReussite(result.cryptoObject?.cipher)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val ignorer = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    if (!ignorer) surEchec(errString)
                }
            },
        )
        return annulation
    }
}
