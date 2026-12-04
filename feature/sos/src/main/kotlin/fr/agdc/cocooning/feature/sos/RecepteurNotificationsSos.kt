package fr.agdc.cocooning.feature.sos

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Remet la notification d'une alerte en cours que l'utilisateur vient de balayer (cahier 6.10).
 *
 * Depuis Android 14, une notification permanente, même celle d'un service au premier plan, se
 * supprime d'un glissement. Celles du S.O.S portent une intention de suppression qui arrive ici :
 * si l'alerte dure encore, la même notification revient aussitôt. Une notification retirée par
 * l'appli elle-même (fin de l'alerte) ne passe jamais par ici.
 */
class RecepteurNotificationsSos : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val centrale = context.centraleSos ?: return
        android.util.Log.i(CentraleSos.JOURNAL, "Notification S.O.S balayée : remise si l'alerte dure (${intent.action})")
        val app = context.applicationContext
        val attente = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val etat = centrale.lire()
                val maintenant = System.currentTimeMillis()
                when (intent.action) {
                    ACTION_EMISSION -> {
                        // Montrée ou cachée par « Arrêter » : la même qu'avant, l'anodine restant anodine.
                        val emise = etat.emise?.takeIf { it.enCours } ?: return@launch
                        val intervalle = Batterie.intervalle(app)
                        notifier(app, NotificationsSos.ID_EMISSION, NotificationsSos.pourEmission(app, emise, intervalle))
                    }
                    ACTION_RECUE -> {
                        val id = intent.getStringExtra(EXTRA_ID) ?: return@launch
                        val alerte = etat.recue(id)?.takeIf { !it.terminee(maintenant) } ?: return@launch
                        val nom = centrale.nom(alerte.auteur)
                        if (ServiceSonnerieSos.actif && alerte.sonne && alerte.vueLe == null) {
                            notifier(app, NotificationsSos.ID_SONNERIE, NotificationsSos.sonnerie(app, alerte, nom))
                        } else {
                            NotificationsSos.alerteSansSon(app, alerte, nom)
                        }
                    }
                }
            } finally {
                attente.finish()
            }
        }
    }

    private fun notifier(context: Context, id: Int, notification: android.app.Notification) {
        try {
            context.getSystemService(NotificationManager::class.java).notify(id, notification)
        } catch (e: SecurityException) {
            android.util.Log.i(CentraleSos.JOURNAL, "Notification S.O.S non remise : notifications coupées")
        }
    }

    companion object {
        private const val ACTION_EMISSION = "fr.agdc.cocooning.sos.REPOSER_EMISSION"
        private const val ACTION_RECUE = "fr.agdc.cocooning.sos.REPOSER_RECUE"
        private const val EXTRA_ID = "id"

        fun reposerEmission(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 10,
            Intent(context, RecepteurNotificationsSos::class.java).setAction(ACTION_EMISSION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Une intention par alerte reçue : le code de requête suit son identifiant. */
        fun reposerRecue(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(
            context, 11 + (id.hashCode() and 0xFFFF),
            Intent(context, RecepteurNotificationsSos::class.java).setAction(ACTION_RECUE).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
