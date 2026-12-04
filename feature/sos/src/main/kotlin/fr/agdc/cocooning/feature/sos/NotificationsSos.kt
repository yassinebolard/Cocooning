package fr.agdc.cocooning.feature.sos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import kotlin.math.roundToInt

/**
 * Canaux de notification du S.O.S (ADR 0001).
 *
 * `setBypassDnd(true)` n'est retenu par Android que si l'appli a déjà l'accès Ne pas déranger
 * quand le canal est créé, et un canal existant ne se modifie pas (constaté sur le S25+). Le canal
 * de l'alerte porte donc un numéro de version : [verifier] le recrée sous un nouveau numéro dès que
 * l'accès est accordé.
 */
object CanauxSos {
    private const val PREFIXE_ALERTE = "sos_alerte_v"
    const val SECOURS = "sos_secours"
    /**
     * Mon alerte en cours. Version 2 en importance haute (cahier 6.10) : le volet range d'abord par
     * importance, et la v1 (importance par défaut) passait sous les autres alertes. Un canal ne
     * change pas d'importance après sa création : nouveau nom, et l'ancien est supprimé.
     */
    const val EMISSION = "sos_emission_v2"
    private const val EMISSION_V1 = "sos_emission"

    /** Notification anodine d'une alerte cachée par « Arrêter » (cahier 6.8) : rien ne doit la trahir. */
    const val DISCRET = "cocooning_synchro"

    /** Le canal d'alerte en service : celui qui porte le plus grand numéro. */
    fun alerte(context: Context): String {
        val nm = context.getSystemService(NotificationManager::class.java)
        return nm.notificationChannels.map { it.id }.filter { it.startsWith(PREFIXE_ALERTE) }
            .maxByOrNull { it.removePrefix(PREFIXE_ALERTE).toIntOrNull() ?: 0 } ?: (PREFIXE_ALERTE + 1)
    }

    fun creer(context: Context, canalAlerte: String = alerte(context)) {
        val nm = context.getSystemService(NotificationManager::class.java)
        // Le son vient du service de sonnerie, sur le flux alarme ; le canal sert au plein écran.
        nm.createNotificationChannel(
            NotificationChannel(canalAlerte, "Alerte S.O.S reçue", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerte de ton partenaire, en plein écran. Ne la coupe pas."
                setBypassDnd(true)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        // Si le service de sonnerie ne peut pas démarrer, cette notification sonne elle-même.
        nm.createNotificationChannel(
            NotificationChannel(SECOURS, "Alerte S.O.S (secours)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Sonnerie de secours, et SMS de secours proposé à l'émetteur."
                setBypassDnd(true)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 400, 800)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.deleteNotificationChannel(EMISSION_V1)
        nm.createNotificationChannel(
            NotificationChannel(EMISSION, "Alerte S.O.S envoyée", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Ton alerte en cours : position envoyée toutes les 10 secondes."
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        // Importance minimale : pas d'icône dans la barre d'état, repliée en bas du volet.
        nm.createNotificationChannel(
            NotificationChannel(DISCRET, "Synchronisation", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Synchronisation de Cocooning en arrière-plan."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            },
        )
    }

    /**
     * Recrée le canal d'alerte si l'accès Ne pas déranger a été accordé après sa création. À
     * appeler au retour dans l'appli (Réglages, configuration guidée).
     */
    fun verifier(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val actuel = nm.getNotificationChannel(alerte(context))
        if (actuel == null) {
            creer(context)
            return
        }
        if (!nm.isNotificationPolicyAccessGranted || actuel.canBypassDnd()) return
        val numero = (actuel.id.removePrefix(PREFIXE_ALERTE).toIntOrNull() ?: 1) + 1
        nm.deleteNotificationChannel(actuel.id)
        nm.deleteNotificationChannel(SECOURS)
        // Le nouveau numéro devient le plus grand : creer() fabrique le canal sous ce nom.
        creer(context, PREFIXE_ALERTE + numero)
    }

    /** Le canal d'alerte en service laisse passer le Ne pas déranger. */
    fun passeNePasDeranger(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(alerte(context))?.canBypassDnd() == true
}

/**
 * Notifications du S.O.S. Elles disent qui et quoi : une alerte doit se comprendre sans déverrouiller.
 *
 * Tant qu'une alerte dure, sa notification ne se supprime pas (cahier 6.10). `setOngoing` ne suffit
 * plus depuis Android 14, qui laisse balayer les notifications permanentes : chacune porte donc une
 * intention de suppression qui la remet aussitôt ([RecepteurNotificationsSos]).
 */
object NotificationsSos {
    const val ID_SONNERIE = 4_200
    const val ID_EMISSION = 4_201
    const val ID_SECOURS_EMETTEUR = 4_202

    /** Rouge S.O.S du design système (`sos`, thème clair), pour la notification colorée d'avant Android 16 QPR2. */
    private const val COULEUR_SOS = 0xFFC8102E.toInt()
    private const val GROUPE_EMISSION = "fr.agdc.cocooning.sos.emission"
    private fun idAlerte(id: String) = 4_300 + (id.hashCode() and 0xFF)

    /** La notification plein écran de l'alerte reçue, tenue par le service de sonnerie. */
    fun sonnerie(context: Context, alerte: AlerteRecueSos?, nom: String, canal: String = CanauxSos.alerte(context)): Notification {
        val ecran = ecranAlerte(context)
        val vu = PendingIntent.getService(
            context, 1, Intent(context, ServiceSonnerieSos::class.java).setAction(ServiceSonnerieSos.ACTION_VU),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val test = alerte?.test == true
        return Notification.Builder(context, canal)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(if (test) "TEST : $nom teste l'alerte S.O.S" else "S.O.S : $nom a besoin d'aide")
            .setContentText(if (test) "Alerte d'essai, personne n'est en danger." else "Touche pour voir sa position.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(ecran, true)
            .setContentIntent(ecran)
            .apply { if (alerte != null) setDeleteIntent(RecepteurNotificationsSos.reposerRecue(context, alerte.id)) }
            .addAction(Notification.Action.Builder(null, "J'ai vu", vu).build())
            .build()
    }

    /**
     * Alerte sans sonnerie : réception coupée (EF-NTF-07), sonnerie coupée par « J'ai vu », ou
     * alerte terminée. Elle reste visible tant que l'alerte n'est pas fermée.
     */
    fun alerteSansSon(context: Context, alerte: AlerteRecueSos, nom: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        val terminee = alerte.terminee(System.currentTimeMillis())
        val titre = when {
            alerte.closeLe != null -> "Tu as clos l'alerte S.O.S de $nom"
            terminee -> "L'alerte S.O.S de $nom est finie"
            alerte.test -> "TEST : $nom teste l'alerte S.O.S"
            else -> "S.O.S : $nom a besoin d'aide"
        }
        val texte = when {
            terminee -> "Touche pour revoir sa dernière position."
            alerte.finProgrammeeActive != null -> "$nom a saisi sa phrase de sauvegarde : l'alerte finira dans l'heure. Touche pour la maintenir."
            alerte.arretDemandeLe != null -> "$nom a touché Arrêter, mais l'alerte continue. Seul ton code peut la clore."
            alerte.vueLe != null -> "Tu as vu l'alerte. Touche pour suivre sa position."
            else -> "Réception des S.O.S coupée sur ce téléphone. Touche pour voir sa position."
        }
        val notification = Notification.Builder(context, CanauxSos.alerte(context))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(titre)
            .setContentText(texte)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(!terminee)
            .setAutoCancel(terminee)
            .setContentIntent(ecranAlerte(context))
            .apply { if (!terminee) setDeleteIntent(RecepteurNotificationsSos.reposerRecue(context, alerte.id)) }
            .build()
        try {
            nm.notify(idAlerte(alerte.id), notification)
        } catch (e: SecurityException) {
            // Notifications retirées entre-temps.
        }
    }

    fun retirerAlerte(context: Context, id: String) =
        context.getSystemService(NotificationManager::class.java).cancel(idAlerte(id))

    /** Le service de sonnerie n'a pas pu démarrer : la notification sonne elle-même, en boucle. */
    fun sonnerieDeSecours(context: Context, alerte: AlerteRecueSos?, nom: String) {
        val notification = sonnerie(context, alerte, nom, CanauxSos.SECOURS)
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        try {
            context.getSystemService(NotificationManager::class.java).notify(ID_SONNERIE + 10, notification)
        } catch (e: SecurityException) {
            android.util.Log.w(CentraleSos.JOURNAL, "Notification de secours refusée", e)
        }
    }

    fun retirerSonnerieDeSecours(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(ID_SONNERIE + 10)

    /**
     * La notification de mon alerte en cours, tenue par son service : celle de l'alerte montrée, ou
     * l'anodine si « Arrêter » l'a cachée.
     */
    fun pourEmission(context: Context, emise: AlerteEmise, intervalle: Long = DureesSos.INTERVALLE_POSITION_MS): Notification =
        if (emise.visible) {
            emission(context, texteEmission(emise.envoyeeLe != null, emise.recueLe != null, emise.vueLe != null, emise.derniere, intervalle), emise.test)
        } else {
            discrete(context)
        }

    /** Ce que dit la notification de mon alerte : accusés, précision de la position, rythme. */
    fun texteEmission(partie: Boolean, recue: Boolean, vue: Boolean, point: PointSos?, intervalle: Long): String {
        val etat = when {
            vue -> "Vue par ton partenaire."
            recue -> "Reçue, pas encore vue."
            partie -> "Envoyée, en attente de réception."
            else -> "Pas encore partie : nouvel essai toutes les 10 s."
        }
        val precision = point?.let { " Position à ${it.precision.roundToInt()} m près." } ?: " Position en attente."
        val economie = if (intervalle > DureesSos.INTERVALLE_POSITION_MS) " Batterie faible : position moins fréquente." else ""
        return etat + precision + economie
    }

    /**
     * Notification de l'alerte que j'ai envoyée, tenue par son service. Elle reste en haut du volet
     * tant que l'alerte dure (cahier 6.10) : notification « promue » d'Android 16 QPR2 et plus (en tête
     * du volet, pastille « S.O.S » dans la barre d'état), notification colorée avant, que le volet
     * classe en tête parmi celles des services au premier plan. Le toucher rouvre le suivi.
     */
    fun emission(context: Context, texte: String, test: Boolean): Notification =
        Notification.Builder(context, CanauxSos.EMISSION)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(if (test) "Alerte d'essai en cours" else "Ton alerte S.O.S est en cours")
            .setContentText(texte)
            .setStyle(Notification.BigTextStyle().bigText(texte))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(ecranEmission(context))
            .setDeleteIntent(RecepteurNotificationsSos.reposerEmission(context))
            // Son propre groupe : Android ne la range pas dans le groupe automatique « Cocooning », replié.
            .setGroup(GROUPE_EMISSION)
            .apply {
                if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
                    // Une notification promue ne doit pas être colorée.
                    setRequestPromotedOngoing(true)
                    setShortCriticalText(if (test) "Essai" else "S.O.S")
                } else {
                    setColor(COULEUR_SOS)
                    setColorized(true)
                }
            }
            .build()

    /**
     * Notification d'une alerte cachée par « Arrêter » (cahier 6.8). Android exige une notification
     * pour un service au premier plan : elle ressemble à une synchronisation ordinaire et ouvre
     * l'accueil de l'appli, jamais l'écran de l'alerte.
     */
    fun discrete(context: Context): Notification {
        val accueil = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val ouvrir = accueil?.let {
            PendingIntent.getActivity(context, 3, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return Notification.Builder(context, CanauxSos.DISCRET)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Cocooning")
            .setContentText("Synchronisation en arrière-plan")
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .apply { if (ouvrir != null) setContentIntent(ouvrir) }
            // Elle ne se supprime pas plus que celle d'une alerte montrée : la balayer la remet, à l'identique.
            .setDeleteIntent(RecepteurNotificationsSos.reposerEmission(context))
            .build()
    }

    /** Pas de « J'ai vu » en 60 s (EF-SOS-08) : l'émetteur est invité à envoyer le SMS ou appeler le 112. */
    fun proposerSecours(context: Context, partenaire: String) {
        val notification = Notification.Builder(context, CanauxSos.SECOURS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("$partenaire n'a pas encore vu ton alerte")
            .setContentText("Envoie un SMS de secours ou appelle le 112.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(ecranEmission(context))
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(ID_SECOURS_EMETTEUR, notification)
        } catch (e: SecurityException) {
            // L'écran de l'alerte propose les mêmes gestes.
        }
    }

    fun retirerSecours(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(ID_SECOURS_EMETTEUR)

    private fun ecranAlerte(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, AlerteRecueActivity.intention(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun ecranEmission(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 2, AlerteEmiseActivity.intention(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
