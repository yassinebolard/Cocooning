package fr.agdc.cocooning.feature.sos

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.TextesSos

/** Appels, SMS et itinéraire depuis les écrans du S.O.S. */
internal object ActionsTelephone {

    /**
     * Ouvre le clavier d'appel sur [numero] (vide : clavier seul). Le clavier, plutôt qu'un appel
     * direct : pas de permission d'appel, et un dernier geste avant de composer.
     */
    fun appeler(activite: Activity, numero: String) {
        val adresse = if (numero.isBlank()) "tel:" else "tel:$numero"
        lancer(activite, Intent(Intent.ACTION_DIAL, adresse.toUri()), deverrouiller = true)
    }

    fun appeler112(activite: Activity) = lancer(activite, Intent(Intent.ACTION_DIAL, "tel:112".toUri()), deverrouiller = true)

    /** Navigation vers [point] avec l'appli de cartes du téléphone, sinon la carte OpenStreetMap du navigateur. */
    fun itineraire(activite: Activity, point: PointSos, nom: String) {
        val navigation = Intent(Intent.ACTION_VIEW, TextesSos.lienNavigation(point, nom).toUri())
        if (!lancer(activite, navigation, deverrouiller = true)) {
            lancer(activite, Intent(Intent.ACTION_VIEW, TextesSos.lienCarte(point).toUri()), deverrouiller = true)
        }
    }

    fun smsDirectPermis(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    /**
     * SMS de secours (EF-SOS-08) : envoyé directement si la permission SMS est accordée et le
     * numéro connu, sinon l'appli SMS s'ouvre avec le texte déjà écrit.
     *
     * @return la phrase à afficher.
     */
    fun envoyerSms(activite: Activity, numero: String, texte: String): String {
        if (numero.isNotBlank() && smsDirectPermis(activite)) {
            try {
                val sms = activite.getSystemService(SmsManager::class.java)
                sms.sendMultipartTextMessage(numero, null, sms.divideMessage(texte), null, null)
                return "SMS de secours envoyé."
            } catch (e: Exception) {
                android.util.Log.w(CentraleSos.JOURNAL, "SMS direct impossible", e)
            }
        }
        val adresse = if (numero.isBlank()) "smsto:" else "smsto:$numero"
        val ouvert = lancer(activite, Intent(Intent.ACTION_SENDTO, adresse.toUri()).putExtra("sms_body", texte), deverrouiller = true)
        return when {
            !ouvert -> "Aucune appli SMS trouvée sur ce téléphone."
            numero.isBlank() -> "Choisis le destinataire dans l'appli SMS."
            else -> "Le SMS est prêt : touche Envoyer."
        }
    }

    /**
     * « Partager en direct » : ouvre l'appli SMS par défaut vers [numero], sans texte, pour que
     * l'émetteur y lance lui-même le partage de position en temps réel (Google Messages le propose,
     * Android ne permet pas de le déclencher pour lui). Sans effet sur l'alerte en cours.
     *
     * @return la phrase à afficher.
     */
    fun partagerEnDirect(activite: Activity, numero: String): String {
        val adresse = if (numero.isBlank()) "smsto:" else "smsto:$numero"
        if (!lancer(activite, Intent(Intent.ACTION_SENDTO, adresse.toUri()), deverrouiller = true)) {
            return "Aucune appli SMS trouvée sur ce téléphone."
        }
        return "Dans tes SMS, cherche « Position » puis « Partager en temps réel », si ton appli le propose. L'alerte continue."
    }

    /** Lance [intention] ; sur l'écran verrouillé, demande d'abord le déverrouillage. Faux si rien ne l'ouvre. */
    private fun lancer(activite: Activity, intention: Intent, deverrouiller: Boolean): Boolean {
        if (intention.resolveActivity(activite.packageManager) == null) return false
        val clavier = activite.getSystemService(KeyguardManager::class.java)
        val demarrer: () -> Unit = {
            try {
                activite.startActivity(intention)
            } catch (e: ActivityNotFoundException) {
                android.util.Log.i(CentraleSos.JOURNAL, "Aucune appli pour ${intention.action}")
            }
        }
        if (deverrouiller && clavier.isKeyguardLocked) {
            clavier.requestDismissKeyguard(
                activite,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        demarrer()
                    }
                },
            )
        } else {
            demarrer()
        }
        return true
    }
}
