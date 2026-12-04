package fr.agdc.cocooning.core.profil

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sur appareil (EF-NTF-06) : en Discret, la notification affichée sur un écran éteint ou
 * verrouillé ne contient ni prénom ni texte, même si le téléphone montre le contenu sensible.
 * Le test éteint et rallume vraiment l'écran (sans code de verrouillage).
 */
@RunWith(AndroidJUnit4::class)
class NotificationsVerrouAppareilTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val gestionnaire = context.getSystemService(NotificationManager::class.java)

    @Before
    fun preparer() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL, "Essai", NotificationManager.IMPORTANCE_DEFAULT).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        NotificationsVerrou.ecouter(context)
        // Par défaut, le téléphone montre le contenu sensible : c'est l'appli qui cache.
        shell("settings put secure lock_screen_allow_private_notifications 1")
        allumer()
    }

    @After
    fun nettoyer() {
        NotificationsVerrou.appliVerrouillee = { false }
        gestionnaire.cancelAll()
        shell("settings put secure lock_screen_allow_private_notifications 1")
        allumer()
    }

    @Test
    fun telephone_qui_masque_le_contenu_android_s_en_charge_meme_appli_fermee() {
        shell("settings put secure lock_screen_allow_private_notifications 0")
        SystemClock.sleep(300)
        assertEquals(true, NotificationsVerrou.systemeMasqueContenu(context))
        eteindre()
        // Publiée verrouillé : la complète, avec sa version neutre pour l'écran verrouillé.
        NotificationsVerrou.publier(context, ID, EcranVerrouille.Discret, complete(), neutre())
        assertEquals(SECRET_TEXTE, texte())
        assertEquals("Alex", titre())
        assertEquals("Nouveau message", affichee().publicVersion?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(Notification.VISIBILITY_PRIVATE, affichee().visibility)
        // Aucune bascule par l'appli : rien ne dépend d'elle au déverrouillage.
        allumer()
        assertEquals(SECRET_TEXTE, texte())
    }

    @Test
    fun discret_neutre_ecran_eteint_complete_une_fois_deverrouille() {
        NotificationsVerrou.publier(context, ID, EcranVerrouille.Discret, complete(), neutre())
        assertEquals(SECRET_TEXTE, texte())
        // Si l'appli est arrêtée avant le verrouillage, Android la cache en entier.
        assertEquals(Notification.VISIBILITY_SECRET, affichee().visibility)
        assertNull(affichee().publicVersion)

        eteindre()
        assertEquals("Nouveau message", texte())
        assertEquals("Cocooning", titre())
        assertEquals("Nouveau message", affichee().publicVersion?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())

        // Publiée écran éteint : neutre d'emblée, c'est elle qui sonne.
        NotificationsVerrou.publier(context, ID, EcranVerrouille.Discret, complete(), neutre())
        assertEquals("Nouveau message", texte())

        allumer()
        assertEquals(SECRET_TEXTE, texte())
        assertEquals("Alex", titre())
    }

    @Test
    fun verrou_de_l_appli_neutre_telephone_deverrouille_puis_complete_apres_le_code() {
        var appli = true
        NotificationsVerrou.appliVerrouillee = { appli }
        EcranVerrouille.entries.forEach { choix ->
            NotificationsVerrou.publier(context, ID, choix, complete(), neutre())
            assertEquals("Nouveau message", texte())
            assertEquals("Cocooning", titre())
        }
        // Déverrouillage du téléphone : le verrou de l'appli garde la notification neutre.
        NotificationsVerrou.surDeverrouillage(context)
        assertEquals("Nouveau message", texte())

        appli = false
        NotificationsVerrou.rattraper(context)
        assertEquals(SECRET_TEXTE, texte())

        // Délai du verrou écoulé en arrière-plan : la prochaine relève remet tout en neutre.
        appli = true
        NotificationsVerrou.rattraper(context)
        assertEquals("Nouveau message", texte())
    }

    @Test
    fun rien_secrete_et_neutre_ecran_eteint() {
        NotificationsVerrou.publier(context, ID, EcranVerrouille.Rien, complete(), neutre())
        assertEquals(Notification.VISIBILITY_SECRET, affichee().visibility)
        eteindre()
        assertEquals("Nouveau message", texte())
        assertEquals(Notification.VISIBILITY_SECRET, affichee().visibility)
        assertNull(affichee().publicVersion)
    }

    @Test
    fun tout_montre_le_contenu_meme_verrouille() {
        NotificationsVerrou.publier(context, ID, EcranVerrouille.Complet, complete(), neutre())
        eteindre()
        assertEquals(SECRET_TEXTE, texte())
        assertEquals(SECRET_TEXTE, affichee().publicVersion?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    private fun complete() = NotificationCompat.Builder(context, CANAL)
        .setSmallIcon(android.R.drawable.stat_notify_chat)
        .setContentTitle("Alex")
        .setContentText(SECRET_TEXTE)

    private fun neutre() = NotificationCompat.Builder(context, CANAL)
        .setSmallIcon(android.R.drawable.stat_notify_chat)
        .setContentTitle("Cocooning")
        .setContentText("Nouveau message")

    private fun affichee(): Notification {
        SystemClock.sleep(300)
        return gestionnaire.activeNotifications.single { it.id == ID }.notification
    }

    private fun texte() = affichee().extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun titre() = affichee().extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun shell(commande: String) {
        instrumentation.uiAutomation.executeShellCommand(commande).close()
    }

    /** Écran éteint : le récepteur de l'appli reçoit ACTION_SCREEN_OFF. */
    private fun eteindre() {
        shell("input keyevent KEYCODE_SLEEP")
        attendre { NotificationsVerrou.verrouille(context) }
    }

    /** Écran rallumé et écran de verrouillage levé : ACTION_USER_PRESENT. */
    private fun allumer() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        attendre { !NotificationsVerrou.verrouille(context) }
        SystemClock.sleep(500)
    }

    private fun attendre(condition: () -> Boolean) {
        val fin = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < fin) SystemClock.sleep(100)
        SystemClock.sleep(500)
    }

    private companion object {
        const val CANAL = "essai_verrou"
        const val ID = 4242
        const val SECRET_TEXTE = "Je passe te chercher à 18 h"
    }
}
