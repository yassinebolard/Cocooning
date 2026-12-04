package fr.agdc.cocooning.feature.configuration

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri

/**
 * Ce que l'appli sait contrôler pour qu'une alerte S.O.S sonne et parte (EF-ONB-16). Les réglages
 * propres à chaque fabricant (lancement automatique de ColorOS, exceptions Ne pas déranger)
 * ne se lisent pas : ils sont dans [CatalogueReglagesMarque], et l'utilisateur les coche.
 *
 * L'ordre est celui de l'écran : du plus bloquant au moins bloquant.
 */
enum class VerificationSos(val libelle: String, val explication: String) {
    Notifications(
        "Notifications autorisées",
        "Sans elles, l'alerte de ton partenaire ne peut pas s'afficher.",
    ),
    PleinEcran(
        "Alerte en plein écran",
        "L'alerte s'ouvre par-dessus l'écran verrouillé, comme un réveil.",
    ),
    NePasDeranger(
        "Passer le mode Ne pas déranger",
        "Cocooning peut sonner même quand ton téléphone est en silence.",
    ),
    Batterie(
        "Toujours actif en arrière-plan",
        "Android n'endort pas Cocooning pour économiser la batterie.",
    ),
    Position(
        "Position précise",
        "Elle part avec ton alerte, et seulement avec elle.",
    ),
}

/** Lit l'état des vérifications et ouvre le bon réglage d'Android. */
interface VerificateurSos {
    /** Les vérifications que ce téléphone connaît (le plein écran n'existe qu'à partir d'Android 14). */
    val applicables: List<VerificationSos>

    /** Celles qui ne sont pas encore faites. Relu à chaque retour dans l'appli. */
    fun manquantes(): Set<VerificationSos>

    /** L'écran des réglages d'Android qui règle [verification], ou nul s'il se demande par une autorisation. */
    fun reglage(verification: VerificationSos): Intent?

    /** La marque du téléphone, qui décide des réglages en plus. */
    val marque: MarqueTelephone get() = MarqueTelephone.Autre

    /** Les réglages du fabricant, illisibles par l'appli : l'utilisateur les coche (ADR 0001, point 4). */
    val reglagesMarque: List<ReglageMarque> get() = CatalogueReglagesMarque.pour(marque)

    /** Les identifiants des réglages du fabricant cochés sur ce téléphone. */
    fun confirmes(): Set<String> = emptySet()

    fun confirmer(id: String, fait: Boolean) {}

    /** Les écrans à essayer pour [reglage], dans l'ordre ; vide quand il n'y a rien à ouvrir. */
    fun intentions(reglage: ReglageMarque): List<Intent> = emptyList()

    /** Ce qui reste à cocher, pour « 2 réglages à faire ». */
    fun restantsMarque(): Int {
        val faits = confirmes()
        return reglagesMarque.count { it.id !in faits }
    }
}

class VerificateurSosAndroid(context: Context) : VerificateurSos {
    private val appContext = context.applicationContext
    private val paquet = ("package:" + appContext.packageName).toUri()

    // Propre à ce téléphone : exclu de la sauvegarde d'Android, un autre téléphone n'a pas ces réglages.
    private val cases = appContext.getSharedPreferences(FICHIER_CASES, Context.MODE_PRIVATE)

    override val marque: MarqueTelephone = MarqueTelephone.depuis(Build.MANUFACTURER, Build.BRAND)

    override val reglagesMarque: List<ReglageMarque> = CatalogueReglagesMarque.pour(marque)

    override fun confirmes(): Set<String> = cases.getStringSet(CLE_CASES, emptySet()).orEmpty().toSet()

    override fun confirmer(id: String, fait: Boolean) {
        val faits = if (fait) confirmes() + id else confirmes() - id
        cases.edit { putStringSet(CLE_CASES, faits) }
    }

    override fun intentions(reglage: ReglageMarque): List<Intent> = reglage.cibles.map { cible ->
        when (cible) {
            is CibleReglage.Composant -> Intent().setComponent(ComponentName(cible.paquet, cible.classe)).apply {
                cible.extraPaquet?.let { putExtra(it, appContext.packageName) }
            }
            is CibleReglage.Action -> if (cible.avecPaquet) Intent(cible.action, paquet) else Intent(cible.action)
            CibleReglage.Notifications -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            CibleReglage.FicheAppli -> ficheAppli(appContext)
        }
    }

    override val applicables: List<VerificationSos> =
        VerificationSos.entries.filter { it != VerificationSos.PleinEcran || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE }

    override fun manquantes(): Set<VerificationSos> = applicables.filterNot(::faite).toSet()

    private fun faite(verification: VerificationSos): Boolean {
        val notifications = appContext.getSystemService(NotificationManager::class.java)
        return when (verification) {
            VerificationSos.Notifications -> NotificationManagerCompat.from(appContext).areNotificationsEnabled()
            VerificationSos.PleinEcran ->
                Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notifications.canUseFullScreenIntent()
            VerificationSos.NePasDeranger -> notifications.isNotificationPolicyAccessGranted
            VerificationSos.Batterie ->
                appContext.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(appContext.packageName)
            VerificationSos.Position ->
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    // Demande directe pour la batterie : le S.O.S est la raison d'être de l'exception (ADR 0001).
    @SuppressLint("BatteryLife")
    override fun reglage(verification: VerificationSos): Intent? = when (verification) {
        VerificationSos.Notifications -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
        VerificationSos.PleinEcran ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, paquet)
            } else {
                null
            }
        VerificationSos.NePasDeranger -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        // Demande directe « Autoriser Cocooning à fonctionner en arrière-plan ? » : un geste au lieu de chercher l'appli dans une liste.
        VerificationSos.Batterie -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, paquet)
        // Autorisation d'exécution : demandée d'abord par la boîte de dialogue d'Android.
        VerificationSos.Position -> null
    }

    companion object {
        /** Exclu de la sauvegarde d'Android (res/xml de l'appli). */
        const val FICHIER_CASES = "sos_reglages_marque"
        private const val CLE_CASES = "faits"

        /** Fiche de l'appli dans les réglages : repli quand une autorisation a été refusée pour de bon. */
        fun ficheAppli(context: Context): Intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + context.packageName).toUri())
    }
}
