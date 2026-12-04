package fr.agdc.cocooning.core.agenda.rappels

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import fr.agdc.cocooning.core.agenda.MagasinReglagesAgenda
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.FormatsAgenda
import fr.agdc.cocooning.core.agenda.domaine.RappelPrevu
import fr.agdc.cocooning.core.agenda.domaine.Rappels
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.NotificationsVerrou
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** L'application fournit les rappels au récepteur d'alarme. */
interface HoteAgenda {
    val rappelsAgenda: RappelsAgenda
}

/**
 * Rappels du calendrier (EF-CAL-02), donnés par Cocooning et non par l'agenda du téléphone : ils
 * sonnent seulement chez les membres concernés, même sans la copie dans l'agenda du téléphone.
 *
 * Une seule alarme est posée, à l'heure du prochain rappel ; à son réveil, tous les rappels échus
 * depuis le dernier passage sont notifiés, puis la suivante est posée. [verifier] est appelé à
 * chaque changement du calendrier et à chaque synchro (donc après un redémarrage du téléphone).
 */
class RappelsAgenda(
    context: Context,
    private val reglages: MagasinReglagesAgenda,
    private val evenements: suspend () -> List<Evenement>,
    private val membre: suspend () -> String,
    private val maintenant: () -> Instant = Instant::now,
    /** Faux si les rappels sont coupés dans Réglages > Notifications (EF-NTF-04). */
    private val affiches: suspend () -> Boolean = { true },
    /** Vrai pendant la plage « ne pas déranger Cocooning » (EF-NTF-05). */
    private val silencieux: suspend () -> Boolean = { false },
    /** Ce que le rappel montre sur l'écran verrouillé (EF-NTF-06). */
    private val ecranVerrouille: suspend () -> EcranVerrouille = { EcranVerrouille.Discret },
) {
    private val context = context.applicationContext
    private val verrou = Mutex()

    /** Notifie les rappels échus et pose l'alarme du suivant. */
    suspend fun verifier() = verrou.withLock {
        val zone = ZoneId.systemDefault()
        val maintenant = maintenant()
        val dernier = reglages.dernierRappel()?.let(Instant::ofEpochMilli)
        val liste = evenements()
        val moi = membre()
        if (dernier != null && dernier < maintenant) {
            // Au-delà de 12 h de retard (téléphone éteint), un rappel n'a plus de sens.
            val depuis = maxOf(dernier, maintenant.minus(Duration.ofHours(12)))
            // Coupés : les rappels échus sont oubliés, pas gardés pour plus tard.
            if (affiches()) {
                val sansSon = silencieux()
                val verrouille = ecranVerrouille()
                Rappels.entre(liste, moi, depuis, maintenant, zone).forEach { notifier(it, sansSon, verrouille) }
            }
        }
        reglages.ecrireDernierRappel(maintenant.toEpochMilli())
        val prochain = Rappels.entre(liste, moi, maintenant, maintenant.plus(Duration.ofDays(HORIZON_JOURS)), zone).firstOrNull()
        planifier(prochain?.quand)
    }

    private fun planifier(quand: Instant?) {
        val alarmes = context.getSystemService<AlarmManager>() ?: return
        val intention = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, RecepteurRappelsAgenda::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (quand == null) {
            alarmes.cancel(intention)
            return
        }
        val exacte = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()
        try {
            if (exacte) {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand.toEpochMilli(), intention)
            } else {
                alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand.toEpochMilli(), intention)
            }
        } catch (e: SecurityException) {
            alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand.toEpochMilli(), intention)
        }
    }

    private fun notifier(rappel: RappelPrevu, sansSon: Boolean, verrouille: EcranVerrouille) {
        val gestionnaire = NotificationManagerCompat.from(context)
        if (!gestionnaire.areNotificationsEnabled()) return
        creerCanal()
        val occ = rappel.occurrence
        val jour = occ.debut.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
        val quand = if (occ.journee) jour else "$jour à ${FormatsAgenda.heure(occ.debut.toLocalTime())}"
        val texte = if (occ.lieu.isBlank()) quand else "$quand, ${occ.lieu}"
        val ouvrir = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        // Écran verrouillé, par défaut : seulement « Rappel », le titre reste privé (EF-NTF-06).
        fun base() = NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setSilent(sansSon)
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
        val neutre = base().setContentTitle("Cocooning").setContentText("Rappel")
        val complete = base().setContentTitle(occ.titre).setContentText(texte)
        NotificationsVerrou.publier(context, occ.cle.hashCode(), verrouille, complete, neutre)
    }

    /** Aussi au démarrage de l'appli, pour régler son son avant le premier rappel (EF-NTF-04). */
    fun creerCanal() {
        context.getSystemService<NotificationManager>()?.createNotificationChannel(
            NotificationChannel(CANAL, "Rappels du calendrier", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Les rappels des évènements qui te concernent."
            },
        )
    }

    companion object {
        const val CANAL = "agenda_rappels"
        private const val HORIZON_JOURS = 40L
    }
}

/** Alarme du prochain rappel : notifie, puis pose la suivante. */
class RecepteurRappelsAgenda : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val hote = context.applicationContext as? HoteAgenda ?: return
        val enCours = goAsync()
        portee.launch {
            try {
                hote.rappelsAgenda.verifier()
            } finally {
                enCours.finish()
            }
        }
    }

    private companion object {
        val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
