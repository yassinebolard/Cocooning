package fr.agdc.cocooning.core.profil

import fr.agdc.cocooning.core.profil.NotificationsVerrou.Version
import androidx.core.app.NotificationCompat.VISIBILITY_PRIVATE
import androidx.core.app.NotificationCompat.VISIBILITY_SECRET
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationsVerrouTest {
    @Test
    fun `seul Tout montre le contenu sur un telephone verrouille`() {
        assertEquals(Version.Neutre, NotificationsVerrou.version(EcranVerrouille.Discret, verrouille = true))
        assertEquals(Version.Neutre, NotificationsVerrou.version(EcranVerrouille.Rien, verrouille = true))
        assertEquals(Version.Complete, NotificationsVerrou.version(EcranVerrouille.Complet, verrouille = true))
    }

    @Test
    fun `deverrouille, le contenu s'affiche quel que soit le choix`() {
        EcranVerrouille.entries.forEach { assertEquals(Version.Complete, NotificationsVerrou.version(it, verrouille = false)) }
    }

    @Test
    fun `quand l'appli cache elle-meme, la version complete ne s'affiche jamais verrouille`() {
        // Appli arrêtée au verrouillage : la complète restée dans le volet doit disparaître de l'écran verrouillé.
        assertEquals(VISIBILITY_SECRET, NotificationsVerrou.visibilite(EcranVerrouille.Discret, Version.Complete, parLAppli = true))
        assertEquals(VISIBILITY_PRIVATE, NotificationsVerrou.visibilite(EcranVerrouille.Discret, Version.Neutre, parLAppli = true))
    }

    @Test
    fun `quand le telephone masque le contenu, Android montre la version neutre`() {
        Version.entries.forEach {
            assertEquals(VISIBILITY_PRIVATE, NotificationsVerrou.visibilite(EcranVerrouille.Discret, it, parLAppli = false))
        }
    }

    @Test
    fun `Rien est toujours secret, Tout jamais`() {
        listOf(true, false).forEach { parLAppli ->
            Version.entries.forEach {
                assertEquals(VISIBILITY_SECRET, NotificationsVerrou.visibilite(EcranVerrouille.Rien, it, parLAppli))
                assertEquals(VISIBILITY_PRIVATE, NotificationsVerrou.visibilite(EcranVerrouille.Complet, it, parLAppli))
            }
        }
    }

    @Test
    fun `verrou de l'appli, toujours neutre, telephone deverrouille et choix Tout compris`() {
        EcranVerrouille.entries.forEach { choix ->
            listOf(true, false).forEach { parLAppli ->
                listOf(true, false).forEach { telephone ->
                    assertEquals(Version.Neutre, NotificationsVerrou.affichee(choix, parLAppli, telephone, appliVerrouillee = true))
                }
            }
        }
    }

    @Test
    fun `sans verrou de l'appli, rien ne change`() {
        assertEquals(Version.Complete, NotificationsVerrou.affichee(EcranVerrouille.Discret, parLAppli = true, telephoneVerrouille = false, appliVerrouillee = false))
        assertEquals(Version.Neutre, NotificationsVerrou.affichee(EcranVerrouille.Discret, parLAppli = true, telephoneVerrouille = true, appliVerrouillee = false))
        // Le téléphone cache lui-même : la complète est publiée, Android montre sa version neutre.
        assertEquals(Version.Complete, NotificationsVerrou.affichee(EcranVerrouille.Discret, parLAppli = false, telephoneVerrouille = true, appliVerrouillee = false))
    }
}
