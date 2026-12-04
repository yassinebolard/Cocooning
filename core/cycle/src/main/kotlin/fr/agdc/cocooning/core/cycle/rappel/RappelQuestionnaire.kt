package fr.agdc.cocooning.core.cycle.rappel

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.donnees.JournalCycle
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.NotificationsVerrou
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime

/** L'application fournit le rappel au récepteur d'alarme. */
interface HoteQuestionnaire {
    val rappelQuestionnaire: RappelQuestionnaire
}

/**
 * Rappel du questionnaire quotidien à l'heure choisie par madame (EF-CYC-06). Coupé par défaut,
 * muet en pause et les jours déjà remplis ou passés (EF-CYC-08).
 *
 * Une alarme non exacte suffit : quelques minutes d'écart ne gênent pas, et elle ne demande aucune
 * permission. La notification ne dit rien du cycle ; écran verrouillé, par défaut, seulement
 * « Rappel » (EF-NTF-06).
 */
class RappelQuestionnaire(
    context: Context,
    private val journal: JournalCycle,
    /** Vrai seulement si ce téléphone suit un cycle : sans cela, aucune base n'est ouverte. */
    private val actif: suspend () -> Boolean,
    /** Vrai pendant la plage « ne pas déranger Cocooning » (EF-NTF-05). */
    private val silencieux: suspend () -> Boolean = { false },
    /** Ce que le rappel montre sur l'écran verrouillé (EF-NTF-06). */
    private val ecranVerrouille: suspend () -> EcranVerrouille = { EcranVerrouille.Discret },
    private val horloge: Clock = Clock.systemDefaultZone(),
) {
    private val context = context.applicationContext

    /** Pose (ou retire) l'alarme du prochain rappel selon [reglages]. */
    fun planifier(reglages: ReglagesQuestionnaire) {
        val alarmes = context.getSystemService<AlarmManager>() ?: return
        val intention = intentionAlarme()
        if (!reglages.rappelActif) {
            alarmes.cancel(intention)
            annuler()
            return
        }
        val quand = prochain(LocalDateTime.now(horloge), reglages.heureRappel)
        val millis = quand.atZone(horloge.zone).toInstant().toEpochMilli()
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intention)
    }

    /** Réveil de l'alarme : notifie si le jour n'est ni rempli ni passé, puis pose la suivante. */
    suspend fun surAlarme() {
        if (!actif()) return
        val reglages = journal.reglagesActuels()
        if (reglages.rappelActif) {
            val jour = journal.journeeDu(LocalDateTime.now(horloge).toLocalDate())
            if (jour == null || (!jour.remplie && !jour.passee)) notifier(silencieux(), ecranVerrouille())
        }
        planifier(reglages)
    }

    /** Retire la notification (jour rempli ou passé entre-temps). */
    fun annuler() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION)
    }

    /** Aussi au démarrage de l'appli, pour régler son son avant le premier rappel (EF-NTF-04). */
    fun creerCanal() {
        context.getSystemService<NotificationManager>()?.createNotificationChannel(
            NotificationChannel(CANAL, "Point du jour", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private fun notifier(silencieux: Boolean, verrouille: EcranVerrouille) {
        val gestionnaire = NotificationManagerCompat.from(context)
        if (!gestionnaire.areNotificationsEnabled()) return
        creerCanal()
        val ouvrir = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            it.putExtra(EXTRA_OUVRIR, OUVRIR_QUESTIONNAIRE)
            it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            PendingIntent.getActivity(context, NOTIFICATION, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        fun base() = NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(silencieux)
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
        val neutre = base().setContentTitle("Cocooning").setContentText("Rappel")
        val complete = base().setContentTitle("Point du jour").setContentText("Quelques touches")
        NotificationsVerrou.publier(context, NOTIFICATION, verrouille, complete, neutre)
    }

    private fun intentionAlarme(): PendingIntent = PendingIntent.getBroadcast(
        context,
        NOTIFICATION,
        Intent(context, RecepteurRappelQuestionnaire::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CANAL = "cycle_point_du_jour"
        private const val NOTIFICATION = 4_206

        /** Extra de l'intention qui ouvre l'appli, et sa valeur pour le questionnaire du jour. */
        const val EXTRA_OUVRIR = "fr.agdc.cocooning.OUVRIR"
        const val OUVRIR_QUESTIONNAIRE = "questionnaire"

        /** Prochaine heure [minutes] (depuis minuit) strictement après [maintenant]. */
        fun prochain(maintenant: LocalDateTime, minutes: Int): LocalDateTime {
            val heure = LocalTime.of((minutes / 60).coerceIn(0, 23), (minutes % 60).coerceIn(0, 59))
            val aujourdhui = maintenant.toLocalDate().atTime(heure)
            return if (aujourdhui.isAfter(maintenant)) aujourdhui else aujourdhui.plusDays(1)
        }
    }
}

/** Alarme du rappel : notifie au besoin, puis pose celle du lendemain. */
class RecepteurRappelQuestionnaire : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val hote = context.applicationContext as? HoteQuestionnaire ?: return
        val enCours = goAsync()
        portee.launch {
            try {
                hote.rappelQuestionnaire.surAlarme()
            } catch (e: Exception) {
                android.util.Log.w("Cocooning", "Rappel du questionnaire impossible", e)
            } finally {
                enCours.finish()
            }
        }
    }

    private companion object {
        val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
