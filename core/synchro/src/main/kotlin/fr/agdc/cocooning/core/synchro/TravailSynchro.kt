package fr.agdc.cocooning.core.synchro

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.agdc.cocooning.core.reseau.ErreurReseau
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Les deux travaux WorkManager de la messagerie (ADR 0003, section 7). */
object PlanSynchro {
    const val PERIODIQUE = "cocooning-synchro-periodique"
    const val IMMEDIATE = "cocooning-synchro"

    private val reseau = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Relève toutes les 15 minutes (le minimum d'Android), au cas où un réveil se perdrait. */
    fun planifierPeriodique(context: Context) {
        val travail = PeriodicWorkRequestBuilder<TravailSynchro>(15, TimeUnit.MINUTES)
            .setConstraints(reseau)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIQUE, ExistingPeriodicWorkPolicy.KEEP, travail)
    }

    /**
     * Relève et envoi au plus tôt, en travail accéléré quand le quota d'Android le permet. Un
     * travail déjà prévu est gardé : une demande faite pendant qu'il tourne le fait recommencer
     * ([Synchronisation.demanderSynchro]).
     */
    fun maintenant(context: Context) {
        val travail = OneTimeWorkRequestBuilder<TravailSynchro>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(reseau)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP, travail)
    }
}

/**
 * Une synchronisation en arrière-plan : envoie la file d'attente, relève la boîte, publie les
 * clés. Serveur injoignable : WorkManager réessaie avec une attente qui double.
 */
class TravailSynchro(context: Context, parametres: WorkerParameters) : CoroutineWorker(context, parametres) {

    override suspend fun doWork(): Result {
        val synchro = (applicationContext as? HoteSynchro)?.synchronisation ?: return Result.failure()
        return try {
            synchro.executer()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErreurReseau.HorsLigne) {
            reessayerOuAbandonner()
        } catch (e: ErreurReseau.Http) {
            if (e.statut >= 500 || e.statut == 429) reessayerOuAbandonner() else Result.failure()
        } catch (e: Exception) {
            android.util.Log.w("Cocooning", "Synchronisation en arrière-plan impossible", e)
            Result.failure()
        }
    }

    private fun reessayerOuAbandonner() = if (runAttemptCount < ESSAIS_MAX) Result.retry() else Result.failure()

    /** Exigé par un travail accéléré sous Android 11 : notification discrète le temps de la relève. */
    override suspend fun getForegroundInfo(): ForegroundInfo =
        ForegroundInfo(NotificationsSynchro.ID_SYNCHRO, NotificationsSynchro.synchroEnCours(applicationContext))

    private companion object {
        const val ESSAIS_MAX = 8
    }
}
