package fr.agdc.cocooning.core.synchro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Voie principale : un message FCM de données, sans contenu, réveille l'appli pour une relève. */
class RecepteurFcm : FirebaseMessagingService() {
    private val synchro get() = (application as? HoteSynchro)?.synchronisation

    override fun onNewToken(token: String) {
        synchro?.nouveauJetonFcm()
    }

    /**
     * Relève tout de suite, dans la fenêtre que FCM donne à un message de priorité haute : c'est là
     * qu'Android permet de démarrer la sonnerie d'un S.O.S depuis l'arrière-plan (ADR 0001).
     * Au-delà de quelques secondes, le travail WorkManager termine la relève.
     */
    override fun onMessageReceived(message: RemoteMessage) {
        val synchro = synchro ?: return
        val faite = runBlocking { withTimeoutOrNull(DELAI_RELEVE_MS) { synchro.synchroniserMaintenant() } }
        if (faite != true) synchro.demanderSynchro()
    }

    private companion object {
        const val DELAI_RELEVE_MS = 9_000L
    }
}

/** Après un redémarrage du téléphone ou une mise à jour : relance l'écoute ntfy si c'est la voie retenue. */
class RecepteurDemarrage : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val synchro = (context.applicationContext as? HoteSynchro)?.synchronisation ?: return
        synchro.demanderSynchro()
        val attente = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (synchro.ecouteNtfyVoulue()) ServiceEcouteNtfy.demarrer(context)
            } finally {
                attente.finish()
            }
        }
    }
}
