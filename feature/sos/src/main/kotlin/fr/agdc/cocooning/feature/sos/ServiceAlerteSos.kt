package fr.agdc.cocooning.feature.sos

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.SuiviRythme
import fr.agdc.cocooning.feature.sos.domaine.attendreTour
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors

/**
 * L'alerte envoyée (cahier 6.1, étapes 2 et 6 ; EF-SOS-03, 04 et 08). Service au premier plan de
 * type localisation, démarré par le bouton de l'accueil, appli au premier plan :
 *
 * 1. envoie tout de suite l'alerte avec la dernière position connue et le niveau de batterie ;
 * 2. suit la position (GPS, ou fournisseur « fused » d'Android, sans services Google) et envoie
 *    la plus récente toutes les 10 s, avec sa précision ; batterie à 15 % ou moins, toutes les
 *    minutes, et à 5 % ou moins toutes les 5 min (économie extrême, cahier 6.9) ;
 * 3. relève les accusés à chaque tour, et propose le SMS de secours après 60 s sans « J'ai vu » ;
 * 4. continue tant que la batterie tient : seuls le code du partenaire, la fin programmée par la
 *    phrase ou le repli de 72 h l'arrêtent (cahier 6.8).
 *
 * Alerte cachée par « Arrêter » : la notification devient anodine et rien ne se propose plus,
 * mais tout le reste continue.
 *
 * Sans réseau, chaque tour réessaie l'envoi du début de l'alerte (cahier 6.5).
 */
class ServiceAlerteSos : Service() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var boucle: Job? = null
    private var verrou: PowerManager.WakeLock? = null
    private var localisation: SuiviPosition? = null
    private val rythme = SuiviRythme()

    /** Réveille la boucle quand la batterie change de palier (cahier 6.9), dans les deux sens. */
    private val changementPalier = Channel<Unit>(Channel.CONFLATED)
    private var recepteurBatterie: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ARRETER) {
            terminer()
            return START_NOT_STICKY
        }
        val centrale = centraleSos
        // Reprise d'une alerte cachée : la première notification doit déjà être l'anodine.
        val cachee = centrale != null && runCatching { runBlocking { centrale.lire().emise } }.getOrNull()
            ?.let { it.enCours && !it.visible } == true
        // startForeground d'abord : Android l'exige dans les secondes qui suivent le démarrage.
        passerAuPremierPlan(intent?.getBooleanExtra(EXTRA_TEST, false) == true, cachee)
        if (centrale == null) {
            terminer()
            return START_NOT_STICKY
        }
        if (verrou == null) {
            verrou = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cocooning:alerte-sos")
        }
        prolongerVerrou(DureesSos.INTERVALLE_POSITION_MS)
        if (localisation == null) localisation = SuiviPosition(this).also { it.demarrer(rythme.intervalle) }
        ecouterBatterie()
        val id = intent?.getStringExtra(EXTRA_ID)
        val test = intent?.getBooleanExtra(EXTRA_TEST, false) == true
        if (boucle?.isActive != true) boucle = portee.launch { suivre(centrale, id, test) }
        return START_REDELIVER_INTENT
    }

    /**
     * Le niveau de batterie n'était relu qu'à chaque tour : au rythme critique, le retour à 10 s
     * pouvait attendre 5 min. Le récepteur réveille la boucle dès que le palier change.
     */
    private fun ecouterBatterie() {
        if (recepteurBatterie != null) return
        val recepteur = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val niveau = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val echelle = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val pourcent = if (niveau >= 0 && echelle > 0) niveau * 100 / echelle else null
                val statut = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val enCharge = statut == BatteryManager.BATTERY_STATUS_CHARGING || statut == BatteryManager.BATTERY_STATUS_FULL
                if (rythme.change(pourcent, enCharge)) changementPalier.trySend(Unit)
            }
        }
        recepteurBatterie = recepteur
        ContextCompat.registerReceiver(this, recepteur, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun arreterEcouteBatterie() {
        recepteurBatterie?.let { runCatching { unregisterReceiver(it) } }
        recepteurBatterie = null
    }

    /** Le processeur reste éveillé jusqu'au tour suivant, et pas plus : relâché si le service meurt. */
    private fun prolongerVerrou(intervalle: Long) {
        verrou?.acquire(intervalle + MARGE_VERROU_MS)
    }

    private fun passerAuPremierPlan(test: Boolean, cachee: Boolean) {
        val notification = if (cachee) NotificationsSos.discrete(this) else NotificationsSos.emission(this, "Envoi de l'alerte…", test)
        val avecPosition = positionPermise(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val type = if (avecPosition) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                startForeground(NotificationsSos.ID_EMISSION, notification, type)
            } catch (e: SecurityException) {
                // Reprise en arrière-plan (redémarrage du téléphone) : pas de localisation possible.
                startForeground(NotificationsSos.ID_EMISSION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else {
            startForeground(NotificationsSos.ID_EMISSION, notification)
        }
    }

    private suspend fun suivre(centrale: CentraleSos, id: String?, test: Boolean) {
        if (id != null) centrale.creerEmission(id, test)
        val depart = centrale.lire().emise?.takeIf { it.enCours } ?: run {
            terminer()
            return
        }
        // 1. Tout de suite, avec ce qu'on a.
        centrale.envoyerEmission(ContenuClair.TypeSos.Debut, localisation?.derniereConnue())
        // Le premier point frais vient en général en quelques secondes : on l'attend un peu.
        val premier = withTimeoutOrNull(PREMIER_POINT_MAX_MS) { localisation?.points?.filterNotNull()?.first() }
        var envoye: PointSos? = null
        if (premier != null) {
            centrale.envoyerEmission(ContenuClair.TypeSos.Position, premier)
            envoye = premier
        }
        var secoursPropose = false
        var dernierEnvoi = System.currentTimeMillis()
        // Ce que le partenaire sait déjà : alerte cachée ou non, fin programmée par la phrase.
        var signalee: Pair<Boolean, Long?> = false to null
        while (portee.isActive) {
            val maintenant = System.currentTimeMillis()
            val emise = centrale.lire().emise
            if (emise == null || emise.id != depart.id || !emise.enCours) break
            if (maintenant >= emise.finPrevue) {
                // Dans la portée de la centrale : la fin continue d'être envoyée après l'arrêt de ce service.
                centrale.finirSeule(emise.raisonFinPrevue)
                break
            }
            // Rythme selon la batterie (cahier 6.9) : le suivi de position suit le même rythme.
            rythme.relever(Batterie.niveau(this), Batterie.enCharge(this))?.let { nouveau ->
                android.util.Log.i(CentraleSos.JOURNAL, "Rythme de l'alerte : ${nouveau / 1000} s")
                localisation?.changerIntervalle(nouveau)
            }
            val intervalle = rythme.intervalle
            prolongerVerrou(intervalle)
            val point = localisation?.points?.value
            // Un message part au moins toutes les 5 min, même immobile : le partenaire sait que le téléphone vit.
            val muet = maintenant - dernierEnvoi >= DureesSos.INTERVALLE_CRITIQUE_MS
            val signature = (emise.arretDemandeLe != null) to emise.finProgrammeeLe
            val change = signature != signalee
            if (emise.envoyeeLe == null || (point != null && point != envoye) || muet || change) {
                if (centrale.envoyerEmission(ContenuClair.TypeSos.Position, point)) {
                    envoye = point ?: envoye
                    dernierEnvoi = maintenant
                    signalee = signature
                }
            }
            centrale.releverAccuses()
            val apres = centrale.lire().emise ?: break
            if (apres.visible && !secoursPropose && apres.secoursPropose(System.currentTimeMillis())) {
                secoursPropose = true
                NotificationsSos.proposerSecours(this, centrale.prenoms.partenaire())
            }
            // Anodine si l'alerte est cachée ; remise à chaque tour, même balayée entre-temps.
            mettreAJour(NotificationsSos.pourEmission(this, apres, intervalle))
            // Le tour suivant, ou tout de suite si la centrale le demande (arrêt demandé, phrase, reprise)
            // ou si la batterie change de palier.
            attendreTour(intervalle, centrale.reveil, changementPalier)
        }
        terminer()
    }

    private fun mettreAJour(notification: android.app.Notification) {
        try {
            getSystemService(NotificationManager::class.java).notify(NotificationsSos.ID_EMISSION, notification)
        } catch (e: SecurityException) {
            // Notifications coupées : l'alerte continue.
        }
    }

    private fun terminer() {
        boucle?.cancel()
        arreterEcouteBatterie()
        localisation?.arreter()
        localisation = null
        verrou?.takeIf { it.isHeld }?.release()
        verrou = null
        NotificationsSos.retirerSecours(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        arreterEcouteBatterie()
        localisation?.arreter()
        verrou?.takeIf { it.isHeld }?.release()
        portee.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_ARRETER = "fr.agdc.cocooning.sos.ARRETER_EMISSION"
        private const val EXTRA_ID = "id"
        private const val EXTRA_TEST = "test"
        private const val PREMIER_POINT_MAX_MS = 8_000L
        private const val MARGE_VERROU_MS = 60_000L

        fun demarrer(context: Context, id: String, test: Boolean) {
            context.startForegroundService(
                Intent(context, ServiceAlerteSos::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_TEST, test),
            )
        }

        /** Après un redémarrage de l'appli pendant une alerte. */
        fun reprendre(context: Context) {
            try {
                context.startForegroundService(Intent(context, ServiceAlerteSos::class.java))
            } catch (e: Exception) {
                android.util.Log.w(CentraleSos.JOURNAL, "Reprise de l'alerte impossible en arrière-plan", e)
            }
        }

        /** Sans effet si le service ne tourne pas ; sinon il s'arrête aussi seul au tour suivant. */
        fun arreter(context: Context) {
            try {
                context.startService(Intent(context, ServiceAlerteSos::class.java).setAction(ACTION_ARRETER))
            } catch (e: IllegalStateException) {
                android.util.Log.i(CentraleSos.JOURNAL, "Service d'alerte déjà arrêté")
            }
        }

        fun positionPermise(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Suivi de la position par le `LocationManager` d'Android (ADR 0001, point 5) : fournisseur
 * « fused » d'Android 12 et plus, sinon GPS et réseau ensemble. Aucun service Google n'est requis.
 */
private class SuiviPosition(private val context: Context) {
    private val gestionnaire = context.getSystemService(LocationManager::class.java)
    private val executeur = Executors.newSingleThreadExecutor()
    private val ecouteur = LocationListener { lieu -> recevoir(lieu) }
    val points = MutableStateFlow<PointSos?>(null)

    /**
     * Demande la position toutes les [rythme] / 2 : le point frais est là quand le tour d'envoi
     * arrive. Aux rythmes d'économie, le fournisseur « fused » peut éteindre le GPS entre deux points.
     */
    @SuppressLint("MissingPermission")
    fun demarrer(rythme: Long) {
        if (!ServiceAlerteSos.positionPermise(context)) return
        val intervalle = rythme / 2
        fournisseurs().forEach { fournisseur ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Haute précision (cahier 6.1, étape 2) : le fournisseur « fused » allume alors le GPS.
                    val demande = LocationRequest.Builder(intervalle)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(1_000)
                        .build()
                    gestionnaire.requestLocationUpdates(fournisseur, demande, executeur, ecouteur)
                } else {
                    gestionnaire.requestLocationUpdates(fournisseur, intervalle, 0f, executeur, ecouteur)
                }
            }.onFailure { android.util.Log.i(CentraleSos.JOURNAL, "Fournisseur $fournisseur indisponible") }
        }
    }

    fun changerIntervalle(rythme: Long) {
        runCatching { gestionnaire.removeUpdates(ecouteur) }
        demarrer(rythme)
    }

    fun arreter() {
        runCatching { gestionnaire.removeUpdates(ecouteur) }
        executeur.shutdown()
    }

    /** Le point le plus récent parmi les fournisseurs, même un peu ancien : il part en premier. */
    @SuppressLint("MissingPermission")
    fun derniereConnue(): PointSos? {
        if (!ServiceAlerteSos.positionPermise(context)) return null
        return gestionnaire.allProviders.mapNotNull { runCatching { gestionnaire.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }?.let(::point)
    }

    private fun recevoir(lieu: Location) {
        val nouveau = point(lieu)
        val actuel = points.value
        // Un point moins précis et à peine plus récent qu'un bon point GPS ne le remplace pas.
        val garder = actuel != null && nouveau.mesureeLe - actuel.mesureeLe < DureesSos.INTERVALLE_POSITION_MS &&
            nouveau.precision > actuel.precision * 2
        if (!garder) points.value = nouveau
    }

    private fun fournisseurs(): List<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && gestionnaire.hasProvider(LocationManager.FUSED_PROVIDER)) {
            return listOf(LocationManager.FUSED_PROVIDER)
        }
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter {
            runCatching { gestionnaire.isProviderEnabled(it) }.getOrDefault(false)
        }
    }

    private fun point(lieu: Location) = PointSos(
        latitude = lieu.latitude,
        longitude = lieu.longitude,
        precision = if (lieu.hasAccuracy()) lieu.accuracy else 999f,
        mesureeLe = lieu.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
        vitesse = if (lieu.hasSpeed()) lieu.speed else null,
    )
}
