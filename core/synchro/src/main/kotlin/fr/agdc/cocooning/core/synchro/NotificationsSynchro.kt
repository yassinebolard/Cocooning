package fr.agdc.cocooning.core.synchro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.NotificationsVerrou

/**
 * Canaux et notifications de la messagerie. Écran verrouillé, par défaut, « Nouveau message » ne
 * dit ni qui écrit ni quoi ; `verrou` suit le choix de Réglages > Notifications (EF-NTF-06). FCM ne transporte rien (ENF-SEC-07) : l'aperçu est construit
 * ici après déchiffrement. Le canal Messages est distinct de celui du S.O.S.
 *
 * `silencieux` : plage « ne pas déranger Cocooning » (EF-NTF-05). La notification reste dans le
 * volet, sans son, vibration ni bandeau. Le S.O.S a ses propres notifications, hors de cet objet.
 */
object NotificationsSynchro {
    const val CANAL_MESSAGES = "messages"
    const val CANAL_CONNEXION = "connexion"
    const val ID_MESSAGES = 100
    const val ID_SYNCHRO = 101
    const val ID_ECOUTE = 102
    const val CANAL_HUMEUR = "humeur"
    const val CANAL_CYCLE = "cycle"
    const val CANAL_NOTES = "notes"
    const val ID_NOTES = 103
    const val CANAL_REACTIONS = "reactions"

    /** Les notifications de réaction : une par message et par membre, dans une plage à elles. */
    private const val ID_REACTIONS = 100_000
    private const val PLAGE_REACTIONS = 1_000
    internal fun idReaction(cle: String) = ID_REACTIONS + (cle.hashCode() and 0x7FFFFFFF) % PLAGE_REACTIONS

    /**
     * Humeur, phase et alerte avant les règles : une plage de [PLAGE_MEMBRE] identifiants chacune,
     * sans chevauchement entre elles ni avec les identifiants fixes (messages 100 à 103, S.O.S et
     * questionnaire 4 200 à 4 555, réactions). Avant, la plage de l'humeur (1 000 à 66 535)
     * recouvrait celle du cycle : pour certains membres, effacer l'humeur effaçait la phase.
     */
    private const val PLAGE_MEMBRE = 1_000
    private const val ID_HUMEUR = 10_000
    private const val ID_CYCLE_PHASE = ID_HUMEUR + PLAGE_MEMBRE
    private const val ID_CYCLE_REGLES = ID_CYCLE_PHASE + PLAGE_MEMBRE
    private fun indexMembre(membre: String) = (membre.hashCode() and 0x7FFFFFFF) % PLAGE_MEMBRE

    /**
     * Un membre a réagi à un de mes messages, comme sur Instagram : « Alex a réagi ❤️ à votre
     * message », avec sa photo et le début du message touché. Construite ici après déchiffrement ;
     * écran verrouillé, par défaut, seulement « Nouvelle réaction » (EF-NTF-06).
     *
     * @param cle message et membre : une nouvelle réaction du même membre au même message remplace la précédente.
     * @param apercu qui a réagi, et une ligne : le message touché.
     */
    fun reactionRecue(
        context: Context,
        cle: String,
        emoji: String,
        apercu: ApercuMessages,
        silencieux: Boolean = false,
        verrou: EcranVerrouille = EcranVerrouille.Discret,
    ) {
        val titre = texteReaction(apercu.prenom, emoji)
        val extrait = apercu.messages.firstOrNull()?.texte?.takeIf { it.isNotBlank() }
        val neutre = base(context, CANAL_REACTIONS, android.R.drawable.stat_notify_chat, silencieux)
            .setContentTitle("Cocooning")
            .setContentText("Nouvelle réaction")
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        val complete = base(context, CANAL_REACTIONS, android.R.drawable.stat_notify_chat, silencieux)
            .setContentTitle(titre)
            .setLargeIcon(AvatarNotification.dessiner(apercu))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        if (extrait != null) {
            complete.setContentText("« $extrait »").setStyle(NotificationCompat.BigTextStyle().bigText("« $extrait »"))
        }
        NotificationsVerrou.publier(context, idReaction(cle), verrou, complete, neutre)
    }

    /** « Alex a réagi ❤️ à votre message ». */
    fun texteReaction(prenom: String, emoji: String) = "$prenom a réagi $emoji à votre message"

    /** La réaction a été retirée : sa notification aussi. */
    fun effacerReaction(context: Context, cle: String) = NotificationManagerCompat.from(context).cancel(idReaction(cle))

    /** L'appli s'ouvre : les réactions se voient sous les messages. */
    fun effacerReactions(context: Context) {
        val gestionnaire = context.getSystemService(NotificationManager::class.java) ?: return
        gestionnaire.activeNotifications
            .filter { it.id in ID_REACTIONS until ID_REACTIONS + PLAGE_REACTIONS }
            .forEach { gestionnaire.cancel(it.tag, it.id) }
    }

    /** Une notification par membre : la suivante du même membre la remplace (EF-NTF-11). */
    internal fun idHumeur(membre: String) = ID_HUMEUR + indexMembre(membre)

    /**
     * Humeur et besoins d'un membre (EF-NTF-08 et 09). Écran verrouillé : seulement « Nouvelle
     * humeur partagée », le détail reste privé (EF-NTF-06).
     *
     * @param texte phrase déjà rédigée, par exemple « Alex : fatiguée, besoin de calme ».
     */
    fun humeurRecue(context: Context, membre: String, texte: String, silencieux: Boolean = false, verrou: EcranVerrouille = EcranVerrouille.Discret) {
        val neutre = base(context, CANAL_HUMEUR, android.R.drawable.stat_notify_chat, silencieux)
            .setContentTitle("Cocooning")
            .setContentText("Nouvelle humeur partagée")
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        val complete = base(context, CANAL_HUMEUR, android.R.drawable.stat_notify_chat, silencieux)
            .setContentTitle("Cocooning")
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        // Sans permission, rien ne s'affiche : la carte de l'accueil reste.
        NotificationsVerrou.publier(context, idHumeur(membre), verrou, complete, neutre)
    }

    /** Le membre a retiré ce qu'il partageait : sa notification part aussi. */
    fun effacerHumeur(context: Context, membre: String) = NotificationManagerCompat.from(context).cancel(idHumeur(membre))

    /** Une notification de phase et une alerte avant les règles par partenaire (EF-NTF-01 et 03). */
    internal fun idCycle(membre: String, alerteRegles: Boolean) = (if (alerteRegles) ID_CYCLE_REGLES else ID_CYCLE_PHASE) + indexMembre(membre)

    /**
     * Ce qu'une partenaire partage de son cycle (EF-NTF-01 et 03). Écran verrouillé : seulement
     * « Nouvelle info partagée », jamais la phase (EF-NTF-06).
     */
    fun cycleRecu(
        context: Context,
        membre: String,
        texte: String,
        alerteRegles: Boolean,
        silencieux: Boolean = false,
        verrou: EcranVerrouille = EcranVerrouille.Discret,
    ) {
        val neutre = base(context, CANAL_CYCLE, android.R.drawable.stat_notify_more, silencieux)
            .setContentTitle("Cocooning")
            .setContentText("Nouvelle info partagée")
        val complete = base(context, CANAL_CYCLE, android.R.drawable.stat_notify_more, silencieux)
            .setContentTitle("Cocooning")
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
        // Sans permission, rien ne s'affiche : l'onglet Cycle montre quand même le résumé.
        NotificationsVerrou.publier(context, idCycle(membre, alerteRegles), verrou, complete, neutre)
    }

    /** Partage coupé : ses notifications disparaissent aussi, sans autre message. */
    fun effacerCycle(context: Context, membre: String) {
        val gestionnaire = NotificationManagerCompat.from(context)
        gestionnaire.cancel(idCycle(membre, alerteRegles = false))
        gestionnaire.cancel(idCycle(membre, alerteRegles = true))
    }

    /**
     * Notes partagées changées par l'autre membre (EF-NTF-04), une seule notification remplacée à
     * chaque fois. Elle ne sonne qu'à sa première apparition : une note écrite à deux ne fait pas
     * vibrer le téléphone à chaque mot. Écran verrouillé, par défaut : « Note partagée ».
     *
     * @param texte phrase déjà rédigée, par exemple « Alex a modifié « Courses » ».
     */
    fun notesModifiees(context: Context, texte: String, silencieux: Boolean = false, verrou: EcranVerrouille = EcranVerrouille.Discret) {
        val neutre = base(context, CANAL_NOTES, android.R.drawable.ic_menu_edit, silencieux)
            .setContentTitle("Cocooning")
            .setContentText("Note partagée")
            .setOnlyAlertOnce(true)
        val complete = base(context, CANAL_NOTES, android.R.drawable.ic_menu_edit, silencieux)
            .setContentTitle("Notes")
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setOnlyAlertOnce(true)
        // Sans permission, rien ne s'affiche : l'onglet Notes montre quand même la note.
        NotificationsVerrou.publier(context, ID_NOTES, verrou, complete, neutre)
    }

    fun effacerNotes(context: Context) = NotificationManagerCompat.from(context).cancel(ID_NOTES)

    fun creerCanaux(context: Context) {
        val gestionnaire = context.getSystemService(NotificationManager::class.java)
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Nouveaux messages de ton partenaire"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_REACTIONS, "Réactions", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Réactions de ton partenaire à tes messages"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_HUMEUR, "Humeur et besoins", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Ce que ton partenaire partage de son humeur et de ses besoins du jour"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_CYCLE, "Cycle de ta partenaire", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Changements de phase et règles à venir, selon ce que ta partenaire partage"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_NOTES, "Notes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Notes partagées créées, modifiées ou supprimées par ton partenaire"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_CONNEXION, "Connexion au serveur", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Garde Cocooning joignable sur un téléphone sans services Google"
                setShowBadge(false)
            },
        )
    }

    /**
     * Nouveaux messages ; sans permission de notifier, rien ne s'affiche (l'onglet le montrera).
     *
     * Avec [apercu] : comme une conversation (photo ou initiale du partenaire à la place de l'icône
     * de l'appli, prénom, aperçu des messages) quand le téléphone est déverrouillé ; écran
     * verrouillé, la version publique dit seulement « Nouveau message » (EF-NTF-06).
     */
    fun nouveauxMessages(
        context: Context,
        nombre: Int,
        apercu: ApercuMessages? = null,
        silencieux: Boolean = false,
        verrou: EcranVerrouille = EcranVerrouille.Discret,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val texte = if (nombre > 1) "$nombre nouveaux messages" else "Nouveau message"
        // Sans prénom, photo ni raccourci de conversation : rien qui dise qui écrit.
        val neutre = base(context, CANAL_MESSAGES, android.R.drawable.stat_notify_chat, silencieux)
            .setContentTitle("Cocooning")
            .setContentText("Nouveau message")
            .setNumber(nombre)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        val constructeur = base(context, CANAL_MESSAGES, android.R.drawable.stat_notify_chat, silencieux)
            .setNumber(nombre)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (apercu != null && apercu.messages.isNotEmpty()) {
            val avatar = AvatarNotification.dessiner(apercu)
            val icone = IconCompat.createWithBitmap(avatar)
            val partenaire = Person.Builder().setName(apercu.prenom).setKey(apercu.membre).setIcon(icone).setImportant(true).build()
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Moi").build())
            apercu.messages.forEach { style.addMessage(it.texte, it.le, partenaire) }
            publierRaccourci(context, partenaire, icone)
            constructeur
                .setStyle(style)
                .setContentTitle(apercu.prenom)
                .setContentText(apercu.messages.last().texte)
                .setLargeIcon(avatar)
                .setShortcutId(RACCOURCI_CONVERSATION)
        } else {
            constructeur.setContentTitle("Cocooning").setContentText(texte)
        }
        NotificationsVerrou.publier(context, ID_MESSAGES, verrou, constructeur, neutre)
    }

    /**
     * Un texte déjà notifié a été modifié ou supprimé par son auteur : la notification encore affichée est
     * refaite, sans son ni vibration, avec le nouveau texte. Rien n'apparaît si elle a été balayée ;
     * elle disparaît si plus rien n'est à lire.
     */
    fun textesModifies(context: Context, apercu: ApercuMessages?, verrou: EcranVerrouille = EcranVerrouille.Discret) {
        val gestionnaire = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (gestionnaire.activeNotifications.none { it.id == ID_MESSAGES }) return
        if (apercu == null || apercu.messages.isEmpty()) {
            effacerMessages(context)
            return
        }
        nouveauxMessages(context, apercu.messages.size, apercu, silencieux = true, verrou = verrou)
    }

    private const val RACCOURCI_CONVERSATION = "conversation"

    /**
     * Raccourci de longue durée de la conversation : Android range alors la notification parmi les
     * conversations, avec la photo du partenaire en grand (Android 11 et suivants).
     */
    private fun publierRaccourci(context: Context, partenaire: Person, icone: IconCompat) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.setAction(android.content.Intent.ACTION_VIEW) ?: return
        val raccourci = ShortcutInfoCompat.Builder(context, RACCOURCI_CONVERSATION)
            .setShortLabel(partenaire.name ?: "Messages")
            .setLongLived(true)
            .setPerson(partenaire)
            .setIcon(icone)
            .setIntent(intent)
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, raccourci) }
    }

    fun effacerMessages(context: Context) = NotificationManagerCompat.from(context).cancel(ID_MESSAGES)

    fun synchroEnCours(context: Context): Notification = NotificationCompat.Builder(context, CANAL_CONNEXION)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("Cocooning")
        .setContentText("Relève des messages")
        .setSilent(true)
        .build()

    fun ecouteNtfy(context: Context): Notification = NotificationCompat.Builder(context, CANAL_CONNEXION)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("Cocooning reste joignable")
        .setContentText("Connexion ouverte pour recevoir les messages sans services Google")
        .setContentIntent(ouvrirAppli(context))
        .setOngoing(true)
        .setSilent(true)
        .build()

    /** Ce que la version complète et la version neutre partagent : canal, icône, son, ouverture. */
    private fun base(context: Context, canal: String, icone: Int, silencieux: Boolean) = NotificationCompat.Builder(context, canal)
        .setSmallIcon(icone)
        .setSilent(silencieux)
        .setContentIntent(ouvrirAppli(context))
        .setAutoCancel(true)

    private fun ouvrirAppli(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
