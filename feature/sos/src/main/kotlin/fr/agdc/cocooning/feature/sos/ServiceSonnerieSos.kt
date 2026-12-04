package fr.agdc.cocooning.feature.sos

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.SonAvant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * La sonnerie de l'alerte reçue (EF-SOS-05 ; ADR 0001, points 2 et 3). Service au premier plan qui
 * joue l'alarme en boucle sur le flux alarme (`USAGE_ALARM`, que ni le silencieux ni le vibreur ne
 * coupent), vibre, et tient la notification plein écran de l'écran verrouillé.
 *
 * Ordre des gestes : noter le son d'origine, repasser en mode sonnerie si l'accès Ne pas déranger
 * est accordé (option A « en bonus » : sur Android d'origine, cela lève aussi le Ne pas déranger ;
 * One UI refuse et l'on retombe sur l'exception Alarmes, option B), puis le volume alarme au
 * maximum. Tout est rétabli à l'arrêt, et au démarrage suivant de l'appli après un plantage.
 *
 * S'arrête sur « J'ai vu », à la fin de l'alerte, ou au bout de 30 min.
 */
class ServiceSonnerieSos : Service() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lecteur: MediaPlayer? = null
    private var verrou: PowerManager.WakeLock? = null
    private var minuterie: Job? = null
    private var idAlerte: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val centrale = centraleSos
        when (intent?.action) {
            ACTION_VU -> {
                // « J'ai vu » touché dans la notification : la centrale coupe le son et prévient l'émetteur.
                val id = idAlerte ?: centrale?.etat?.value?.recueAffichee(System.currentTimeMillis())?.id
                if (id != null && centrale != null) centrale.jaiVu(id) else arreter()
                return START_NOT_STICKY
            }
            ACTION_COUPER -> {
                val id = intent.getStringExtra(EXTRA_ID)
                if (id == null || idAlerte == null || id == idAlerte) arreter()
                return START_NOT_STICKY
            }
        }
        val id = intent?.getStringExtra(EXTRA_ID) ?: run {
            arreter()
            return START_NOT_STICKY
        }
        val alerte = centrale?.etat?.value?.recue(id)
        val nom = alerte?.let { centrale.nom(it.auteur) } ?: "Ton partenaire"
        val notification = NotificationsSos.sonnerie(this, alerte, nom)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NotificationsSos.ID_SONNERIE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NotificationsSos.ID_SONNERIE, notification)
        }
        actif = true
        NotificationsSos.retirerSonnerieDeSecours(this)
        if (idAlerte == id && lecteur != null) return START_NOT_STICKY
        idAlerte = id

        verrou = verrou ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cocooning:sonnerie-sos")
            .apply { acquire(DureesSos.DUREE_MAX_MS + 60_000) }
        if (centrale != null) monterSon(centrale)
        jouer()
        vibrer()
        // Appli à l'écran : la notification plein écran ne serait qu'une bannière, on ouvre l'alerte.
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            runCatching { startActivity(AlerteRecueActivity.intention(this)) }
        }
        minuterie?.cancel()
        minuterie = portee.launch {
            delay(DureesSos.DUREE_MAX_MS)
            android.util.Log.i(CentraleSos.JOURNAL, "Sonnerie arrêtée au bout de 30 min")
            arreter()
        }
        return START_NOT_STICKY
    }

    private fun monterSon(centrale: CentraleSos) {
        val audio = getSystemService(AudioManager::class.java)
        val nm = getSystemService(NotificationManager::class.java)
        // Le son d'origine n'est noté qu'une fois : une deuxième alerte ne doit pas l'écraser.
        val avant = SonAvant(audio.getStreamVolume(AudioManager.STREAM_ALARM), audio.ringerMode, nm.currentInterruptionFilter)
        centrale.enArrierePlan { centrale.retenirSon { etat -> if (etat.sonAvant != null) etat else etat.copy(sonAvant = avant) } }
        // 1) Mode sonnerie, seulement avec l'accès Ne pas déranger. Avant le volume : le silence
        //    total bloquerait le flux alarme à 0.
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL && nm.isNotificationPolicyAccessGranted) {
            try {
                audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
            } catch (e: SecurityException) {
                android.util.Log.i(CentraleSos.JOURNAL, "Mode sonnerie refusé : ${e.message}")
            }
        }
        // 2) Volume alarme au maximum.
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (e: SecurityException) {
            android.util.Log.i(CentraleSos.JOURNAL, "Volume alarme non modifiable : ${e.message}")
        }
    }

    private fun jouer() {
        lecteur?.release()
        lecteur = null
        val sources = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (source in sources) {
            try {
                lecteur = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(this@ServiceSonnerieSos, source)
                    isLooping = true
                    prepare()
                    start()
                }
                return
            } catch (e: Exception) {
                lecteur?.release()
                lecteur = null
            }
        }
        android.util.Log.w(CentraleSos.JOURNAL, "Aucune sonnerie n'a pu être jouée")
    }

    private fun vibrer() {
        vibreur().vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    private fun vibreur(): Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }

    private fun arreter() {
        minuterie?.cancel()
        lecteur?.run { runCatching { stop() }; release() }
        lecteur = null
        runCatching { vibreur().cancel() }
        centraleSos?.let { centrale ->
            val contexte = applicationContext
            centrale.enArrierePlan { retablirSon(contexte, centrale) }
        }
        verrou?.takeIf { it.isHeld }?.release()
        verrou = null
        idAlerte = null
        actif = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        lecteur?.release()
        lecteur = null
        runCatching { vibreur().cancel() }
        verrou?.takeIf { it.isHeld }?.release()
        actif = false
        portee.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_VU = "fr.agdc.cocooning.sos.VU"
        private const val ACTION_COUPER = "fr.agdc.cocooning.sos.COUPER"
        private const val EXTRA_ID = "id"

        /** Vrai tant que la sonnerie tourne dans ce processus. */
        @Volatile var actif = false
            private set

        fun demarrer(context: Context, id: String) {
            try {
                context.startForegroundService(Intent(context, ServiceSonnerieSos::class.java).putExtra(EXTRA_ID, id))
            } catch (e: Exception) {
                // Démarrage refusé en arrière-plan (exemption FCM déjà passée, batterie restreinte) :
                // la notification de secours sonne par son canal, sur le flux alarme.
                android.util.Log.w(CentraleSos.JOURNAL, "Sonnerie refusée (${e.javaClass.simpleName}) : canal de secours")
                val centrale = context.centraleSos
                val alerte = centrale?.etat?.value?.recue(id)
                NotificationsSos.sonnerieDeSecours(context, alerte, alerte?.let { centrale.nom(it.auteur) } ?: "Ton partenaire")
            }
        }

        /** Coupe la sonnerie de l'alerte [id] (ou celle qui sonne, si [id] est nul). */
        fun couper(context: Context, id: String?) {
            NotificationsSos.retirerSonnerieDeSecours(context)
            if (!actif) return
            try {
                context.startService(Intent(context, ServiceSonnerieSos::class.java).setAction(ACTION_COUPER).putExtra(EXTRA_ID, id))
            } catch (e: IllegalStateException) {
                android.util.Log.i(CentraleSos.JOURNAL, "Sonnerie déjà arrêtée")
            }
        }

        /** Rétablit le volume, le mode sonnerie et, si l'alerte l'a levé, le Ne pas déranger d'origine. */
        internal suspend fun retablirSon(context: Context, centrale: CentraleSos) {
            val avant = centrale.lire().sonAvant ?: return
            val audio = context.getSystemService(AudioManager::class.java)
            val nm = context.getSystemService(NotificationManager::class.java)
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, avant.volumeAlarme, 0)
                if (audio.ringerMode != avant.modeSonnerie && nm.isNotificationPolicyAccessGranted) audio.ringerMode = avant.modeSonnerie
                val filtre = avant.filtreNePasDeranger
                if (filtre > NotificationManager.INTERRUPTION_FILTER_UNKNOWN && nm.currentInterruptionFilter != filtre &&
                    nm.isNotificationPolicyAccessGranted
                ) {
                    nm.setInterruptionFilter(filtre)
                }
            } catch (e: SecurityException) {
                android.util.Log.i(CentraleSos.JOURNAL, "Son d'origine rétabli en partie : ${e.message}")
            }
            centrale.retenirSon { it.copy(sonAvant = null) }
        }
    }
}
