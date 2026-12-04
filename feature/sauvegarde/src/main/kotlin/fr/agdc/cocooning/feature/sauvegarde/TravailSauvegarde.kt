package fr.agdc.cocooning.feature.sauvegarde

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** L'objet Application de l'appli : il donne la sauvegarde automatique au travail quotidien. */
interface HoteSauvegarde {
    /** Nulle si l'appli ne sait pas joindre le serveur. */
    val sauvegardeAutomatique: SauvegardeAutomatique?
}

/**
 * Sauvegarde quotidienne sur le serveur (EF-CPT-08), par WorkManager : une fois par jour, avec
 * du réseau et assez de batterie. Un échec réseau est repris plus tard par WorkManager.
 */
class TravailSauvegarde(context: Context, parametres: WorkerParameters) : CoroutineWorker(context, parametres) {

    override suspend fun doWork(): Result {
        val automatique = (applicationContext as? HoteSauvegarde)?.sauvegardeAutomatique ?: return Result.success()
        if (!automatique.aFaire()) return Result.success()
        return when (automatique.sauvegarder()) {
            ResultatSauvegarde.HorsLigne, ResultatSauvegarde.Echec -> if (runAttemptCount < 3) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    companion object {
        private const val NOM = "cocooning-sauvegarde-quotidienne"

        /** À appeler au démarrage de l'appli : ne remplace pas un travail déjà planifié. */
        fun planifier(context: Context) {
            val demande = PeriodicWorkRequestBuilder<TravailSauvegarde>(1, TimeUnit.DAYS, 4, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NOM, ExistingPeriodicWorkPolicy.KEEP, demande)
        }
    }
}
