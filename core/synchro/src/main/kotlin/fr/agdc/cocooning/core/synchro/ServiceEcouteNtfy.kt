package fr.agdc.cocooning.core.synchro

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/**
 * Voie sans Google (ADR 0003, section 8) : un service au premier plan garde ouvert le flux du
 * sujet ntfy de ce téléphone, comme le prototype S.O.S (ADR 0001). Chaque message du sujet est un
 * réveil : il lance une relève. Ne tourne que si ntfy est la voie retenue.
 */
class ServiceEcouteNtfy : Service() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var boucle: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForeground d'abord : le système l'exige dans les secondes qui suivent le démarrage.
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NotificationsSynchro.ID_ECOUTE, NotificationsSynchro.ecouteNtfy(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
        } else {
            startForeground(NotificationsSynchro.ID_ECOUTE, NotificationsSynchro.ecouteNtfy(this))
        }
        val synchro = (application as? HoteSynchro)?.synchronisation
        if (synchro == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (boucle?.isActive != true) boucle = portee.launch { ecouter(synchro) }
        return START_STICKY
    }

    private suspend fun ecouter(synchro: Synchronisation) {
        if (!synchro.ecouteNtfyVoulue()) {
            stopSelf()
            return
        }
        val voie = synchro.voieNtfy
        val sujet = voie.sujet()
        var depuis: String? = null
        var attente = ATTENTE_MIN
        while (portee.isActive) {
            try {
                // Première ouverture : les 10 dernières minutes ; ensuite, depuis le dernier vu.
                lireFlux(voie.serveur, sujet, depuis ?: "10m", surOuverture = { attente = ATTENTE_MIN }) { id ->
                    depuis = id
                    // Relève directe depuis ce service au premier plan : un S.O.S sonne sans attendre WorkManager.
                    portee.launch { synchro.synchroniserMaintenant() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.i("Cocooning", "Écoute ntfy coupée : ${e.javaClass.simpleName}")
            }
            delay(attente)
            attente = (attente * 2).coerceAtMost(ATTENTE_MAX)
        }
    }

    override fun onDestroy() {
        portee.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ATTENTE_MIN = 2_000L
        private const val ATTENTE_MAX = 60_000L

        fun demarrer(context: Context) {
            try {
                context.startForegroundService(Intent(context, ServiceEcouteNtfy::class.java))
            } catch (e: Exception) {
                // Démarrage refusé en arrière-plan (Android 12+) : il sera relancé à l'ouverture.
                android.util.Log.i("Cocooning", "Écoute ntfy non démarrée : ${e.javaClass.simpleName}")
            }
        }

        fun arreter(context: Context) {
            context.stopService(Intent(context, ServiceEcouteNtfy::class.java))
        }

        /**
         * Flux JSON ntfy : une ligne par événement, « keepalive » toutes les 45 s environ. Au-delà
         * de 100 s sans rien, la connexion est tenue pour morte.
         */
        private fun lireFlux(serveur: String, sujet: String, depuis: String, surOuverture: () -> Unit, surMessage: (String) -> Unit) {
            val connexion = URL("$serveur/$sujet/json?since=$depuis").openConnection() as HttpURLConnection
            try {
                connexion.connectTimeout = 15_000
                connexion.readTimeout = 100_000
                val lecteur = connexion.inputStream.bufferedReader()
                surOuverture()
                while (true) {
                    val ligne = lecteur.readLine() ?: break
                    idMessageNtfy(ligne)?.let(surMessage)
                }
            } finally {
                connexion.disconnect()
            }
        }
    }
}

/** L'identifiant ntfy d'un événement « message », ou null (keepalive, ouverture, ligne illisible). */
internal fun idMessageNtfy(ligne: String): String? {
    if (ligne.isBlank()) return null
    val evenement = runCatching { Json.parseToJsonElement(ligne) }.getOrNull() as? JsonObject ?: return null
    fun champ(nom: String) = (evenement[nom] as? JsonPrimitive)?.takeIf { it.isString }?.content
    if (champ("event") != "message") return null
    // L'identifiant est repris tel quel dans l'adresse (since=) : lettres et chiffres seulement.
    return champ("id")?.takeIf { it.isNotBlank() && it.all { c -> c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' } }
}
