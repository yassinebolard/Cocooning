package fr.agdc.cocooning.core.profil

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService

/**
 * Publie les notifications de Cocooning selon le choix de l'écran verrouillé (EF-NTF-06).
 *
 * Deux façons de cacher le contenu en [EcranVerrouille.Discret] (et [EcranVerrouille.Rien]) :
 *
 * - **Par Android**, quand le téléphone est réglé pour masquer le contenu des notifications sur
 *   l'écran verrouillé ([systemeMasqueContenu]) : la notification complète est publiée avec sa
 *   version neutre, Android montre l'une verrouillé, l'autre déverrouillé. Rien ne dépend de
 *   l'appli, même fermée : c'est le mode fiable.
 * - **Par l'appli**, quand le téléphone montre tout (constaté sur un S25+ le 03/12/2026) : la
 *   notification publiée écran éteint ou verrouillé est elle-même neutre, et l'appli la remplace par
 *   la complète au déverrouillage. Mais depuis Android 14, une appli en arrière-plan ne reçoit le
 *   déverrouillage qu'à son prochain réveil : la notification peut rester neutre. Réglages >
 *   Notifications le signale et ouvre le bon réglage du téléphone.
 *
 *   Dans ce mode, la complète est toujours secrète ([visibilite]) : si l'appli est arrêtée quand
 *   l'écran s'éteint, elle ne peut plus la rendre neutre, et Android la cache alors en entier sur
 *   l'écran verrouillé au lieu de montrer le message (recette du 03/12/2026).
 *
 * Le verrou de l'appli passe avant tout ([appliVerrouillee]) : tant que Cocooning demande son code,
 * chaque notification reste neutre, téléphone déverrouillé compris et quel que soit le choix (retour
 * de Yassine du 03/12/2026). Elle montre son contenu une fois le code tapé.
 */
object NotificationsVerrou {

    /**
     * Vrai si le verrou de l'appli demanderait son code maintenant. Donné par l'appli au démarrage ;
     * faux tant qu'aucun verrou n'est branché.
     */
    @Volatile
    var appliVerrouillee: () -> Boolean = { false }

    /** Ce que la notification doit montrer, selon le choix et l'état du téléphone. */
    enum class Version { Complete, Neutre }

    /** Seul « Tout » montre le contenu sur un téléphone verrouillé. */
    fun version(choix: EcranVerrouille, verrouille: Boolean): Version =
        if (verrouille && choix != EcranVerrouille.Complet) Version.Neutre else Version.Complete

    /**
     * Visibilité Android d'une [version]. Quand l'appli cache elle-même ([parLAppli]), la complète
     * est secrète : rien ne garantit que l'appli tourne encore au moment du verrouillage pour la
     * remplacer par la neutre, et Android ne montre jamais une notification secrète sur un écran
     * verrouillé, quel que soit le réglage du téléphone.
     */
    fun visibilite(choix: EcranVerrouille, version: Version, parLAppli: Boolean): Int = when {
        choix == EcranVerrouille.Rien -> NotificationCompat.VISIBILITY_SECRET
        choix == EcranVerrouille.Discret && parLAppli && version == Version.Complete -> NotificationCompat.VISIBILITY_SECRET
        else -> NotificationCompat.VISIBILITY_PRIVATE
    }

    /**
     * Ce qu'une notification affichée doit montrer, l'appli devant cacher le contenu elle-même
     * ([parLAppli]) ou non, et son verrou demandant le code ([appliVerrouillee]) ou non.
     */
    fun affichee(choix: EcranVerrouille, parLAppli: Boolean, telephoneVerrouille: Boolean, appliVerrouillee: Boolean): Version = when {
        appliVerrouillee -> Version.Neutre
        parLAppli -> version(choix, telephoneVerrouille)
        else -> Version.Complete
    }

    /**
     * @param parLAppli l'appli rend elle-même la notification neutre à l'extinction de l'écran. Sinon,
     *   elle n'est suivie que pour le verrou de l'appli : neutre tant qu'il demande le code.
     */
    private class Paire(val complete: NotificationCompat.Builder, val neutre: NotificationCompat.Builder, val parLAppli: Boolean)

    /** Notifications discrètes ou cachées encore affichées, pour les basculer au (dé)verrouillage. */
    private val suivies = HashMap<Int, Paire>()

    /**
     * Publie la notification [id].
     *
     * @param complete la notification entière (prénom, texte…).
     * @param neutre la même sans rien de personnel (« Nouveau message »), avec le même canal, la
     *   même intention et le même son : c'est elle qui sonne si le téléphone est verrouillé.
     */
    fun publier(context: Context, id: Int, choix: EcranVerrouille, complete: NotificationCompat.Builder, neutre: NotificationCompat.Builder) {
        val gestionnaire = NotificationManagerCompat.from(context)
        if (!gestionnaire.areNotificationsEnabled()) return
        val parLAppli = choix != EcranVerrouille.Complet && !systemeMasqueContenu(context)
        val verrouAppli = appliVerrouillee()
        // Version publique de la complète : la neutre en Discret, une copie en Tout (canaux créés en
        // « privé », réglage qu'Android ne laisse plus changer), aucune pour une notification secrète.
        // La neutre n'a qu'elle-même pour version publique : rien de personnel ne passe par elle.
        val publiqueNeutre = neutre.build()
        val publiqueComplete = when (choix) {
            EcranVerrouille.Discret -> publiqueNeutre
            EcranVerrouille.Complet -> complete.build()
            EcranVerrouille.Rien -> null
        }
        listOf(Version.Complete to complete, Version.Neutre to neutre).forEach { (version, builder) ->
            val visibilite = visibilite(choix, version, parLAppli)
            val publique = when {
                visibilite == NotificationCompat.VISIBILITY_SECRET -> null
                version == Version.Neutre -> publiqueNeutre
                else -> publiqueComplete
            }
            builder.setVisibility(visibilite).setPublicVersion(publique)
        }
        val affichee = synchronized(suivies) {
            // Suivie dans tous les cas : le verrou de l'appli peut se mettre plus tard.
            suivies[id] = Paire(complete, neutre, parLAppli)
            if (affichee(choix, parLAppli, verrouille(context), verrouAppli) == Version.Neutre) neutre else complete
        }
        try {
            gestionnaire.notify(id, affichee.build())
        } catch (e: SecurityException) {
            // Permission retirée entre-temps.
        }
    }

    /**
     * L'écran s'éteint : chaque notification que l'appli cache elle-même redevient neutre, et toutes
     * si le verrou de l'appli demande maintenant son code.
     */
    fun surEcranEteint(context: Context) = basculer(context, Version.Neutre, toutes = appliVerrouillee())

    /**
     * Le téléphone (ou l'appli, code tapé) est déverrouillé : chaque notification suivie montre de
     * nouveau son contenu, sauf tant que le verrou de l'appli demande son code.
     */
    fun surDeverrouillage(context: Context) {
        if (appliVerrouillee()) basculer(context, Version.Neutre, toutes = true) else basculer(context, Version.Complete, toutes = true)
    }

    private fun basculer(context: Context, version: Version, toutes: Boolean) {
        val actives = context.getSystemService<NotificationManager>()?.activeNotifications?.map { it.id }?.toSet() ?: return
        val gestionnaire = NotificationManagerCompat.from(context)
        synchronized(suivies) {
            // Une notification balayée ou touchée entre-temps ne revient pas.
            suivies.keys.retainAll(actives)
            suivies.forEach { (id, paire) ->
                if (version == Version.Neutre && !toutes && !paire.parLAppli) return@forEach
                val builder = if (version == Version.Neutre) paire.neutre else paire.complete
                try {
                    // Déjà annoncée : la remplacer ne fait ni son ni vibration.
                    gestionnaire.notify(id, builder.setOnlyAlertOnce(true).build())
                } catch (e: SecurityException) {
                    return
                }
            }
        }
    }

    /** Écran éteint ou verrouillé : ce qui s'affiche maintenant peut être vu par n'importe qui. */
    fun verrouille(context: Context): Boolean {
        val ecranAllume = context.getSystemService<PowerManager>()?.isInteractive ?: true
        val verrou = context.getSystemService<KeyguardManager>()?.isKeyguardLocked ?: false
        return !ecranAllume || verrou
    }

    /**
     * Vrai si le téléphone cache lui-même le contenu des notifications sur l'écran verrouillé
     * (« Masquer le contenu » de One UI, « Contenu sensible » coupé sur Android d'origine), ou s'il
     * n'y montre aucune notification. Illisible : faux, l'appli s'en charge alors.
     */
    fun systemeMasqueContenu(context: Context): Boolean {
        val resolveur = context.contentResolver
        return try {
            Settings.Secure.getInt(resolveur, "lock_screen_show_notifications", 1) == 0 ||
                Settings.Secure.getInt(resolveur, "lock_screen_allow_private_notifications", 1) == 0
        } catch (e: SecurityException) {
            false
        }
    }

    /**
     * L'appli se réveille (synchro, ouverture, code du verrou tapé). Verrou de l'appli en place
     * (délai écoulé depuis) : tout redevient neutre. Sinon, si le téléphone est déverrouillé, les
     * notifications restées neutres montrent leur contenu, au cas où le déverrouillage n'est pas arrivé.
     */
    fun rattraper(context: Context) {
        if (appliVerrouillee()) {
            basculer(context, Version.Neutre, toutes = true)
        } else if (!verrouille(context)) {
            surDeverrouillage(context)
        }
    }

    /** À appeler une fois, au démarrage de l'appli. */
    fun ecouter(context: Context) {
        val filtre = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val recepteur = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> surEcranEteint(context)
                    Intent.ACTION_USER_PRESENT -> surDeverrouillage(context)
                    // Écran rallumé avant que le verrou ne se mette (délai de verrouillage) : pas de USER_PRESENT.
                    Intent.ACTION_SCREEN_ON -> if (!verrouille(context)) surDeverrouillage(context)
                }
            }
        }
        ContextCompat.registerReceiver(context.applicationContext, recepteur, filtre, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
