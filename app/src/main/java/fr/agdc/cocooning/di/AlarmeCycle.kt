package fr.agdc.cocooning.di

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import fr.agdc.cocooning.CocooningApplication
import fr.agdc.cocooning.core.cycle.rappel.RappelQuestionnaire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime

/**
 * L'alarme de l'heure d'envoi des alertes du cycle (EF-NTF-04), chez monsieur. Non exacte, comme
 * le rappel du questionnaire : quelques minutes d'écart ne gênent pas et aucune permission n'est
 * demandée. Après un redémarrage, la première synchro la repose avec l'appli ; la relève
 * périodique rattrape de toute façon une alarme perdue.
 */
class AlarmeCycle(context: Context, private val horloge: Clock = Clock.systemDefaultZone()) {
    private val context = context.applicationContext

    /** Pose l'alarme à la prochaine heure [minutes] (depuis minuit), ou la retire si nul. */
    fun planifier(minutes: Int?) {
        val alarmes = context.getSystemService<AlarmManager>() ?: return
        val intention = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, RecepteurAlarmeCycle::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (minutes == null) {
            alarmes.cancel(intention)
            return
        }
        val quand = RappelQuestionnaire.prochain(LocalDateTime.now(horloge), minutes)
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand.atZone(horloge.zone).toInstant().toEpochMilli(), intention)
    }
}

/** Réveil à l'heure d'envoi : affiche les alertes en attente, puis pose l'alarme du lendemain. */
class RecepteurAlarmeCycle : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appli = context.applicationContext as? CocooningApplication ?: return
        val enCours = goAsync()
        portee.launch {
            try {
                appli.conteneur.surAlarmeCycle()
            } catch (e: Exception) {
                android.util.Log.w("Cocooning", "Alertes du cycle impossibles", e)
            } finally {
                enCours.finish()
            }
        }
    }

    private companion object {
        val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
