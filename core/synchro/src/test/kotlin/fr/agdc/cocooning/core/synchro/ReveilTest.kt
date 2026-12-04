package fr.agdc.cocooning.core.synchro

import fr.agdc.cocooning.protocole.api.TypeReveil
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReveilTest {

    private class Voie(override val type: TypeReveil, private val cible: String?) : VoieReveil {
        var demandee = false
        override suspend fun cible(): String? = cible.also { demandee = true }
    }

    @Test
    fun `FCM passe d'abord quand il donne un jeton`() = runTest {
        val ntfy = Voie(TypeReveil.Ntfy, "cocooning-sujet")
        assertEquals(ReveilChoisi(TypeReveil.Fcm, "jeton"), choisirReveil(listOf(Voie(TypeReveil.Fcm, "jeton"), ntfy)))
        assertFalse("ntfy n'est pas préparé pour rien", ntfy.demandee)
    }

    @Test
    fun `sans Google, ntfy prend le relais`() = runTest {
        val choix = choisirReveil(listOf(Voie(TypeReveil.Fcm, null), Voie(TypeReveil.Ntfy, "cocooning-sujet")))
        assertEquals(ReveilChoisi(TypeReveil.Ntfy, "cocooning-sujet"), choix)
    }

    @Test
    fun `aucune voie, aucun reveil (releve toutes les 15 minutes seulement)`() = runTest {
        assertEquals(ReveilChoisi(TypeReveil.Aucun, ""), choisirReveil(listOf(Voie(TypeReveil.Fcm, null), Voie(TypeReveil.Ntfy, ""))))
    }

    @Test
    fun `l'empreinte change avec la voie ou le jeton`() {
        val fcm = ReveilChoisi(TypeReveil.Fcm, "jeton")
        assertEquals(fcm.empreinte(), ReveilChoisi(TypeReveil.Fcm, "jeton").empreinte())
        assertNotEquals(fcm.empreinte(), ReveilChoisi(TypeReveil.Fcm, "jeton2").empreinte())
        assertNotEquals(fcm.empreinte(), ReveilChoisi(TypeReveil.Ntfy, "jeton").empreinte())
    }

    @Test
    fun `la voie n'est renvoyee au serveur que si elle a change, echoue ou date d'un jour`() {
        val fcm = ReveilChoisi(TypeReveil.Fcm, "jeton")
        val envoye = fcm.enregistrement(1_000)
        assertTrue("jamais envoyée", reveilARenvoyer(null, fcm, 2_000))
        assertFalse("déjà connue", reveilARenvoyer(envoye, fcm, 2_000))
        assertTrue("jeton renouvelé", reveilARenvoyer(envoye, ReveilChoisi(TypeReveil.Fcm, "jeton2"), 2_000))
        assertTrue("passage à ntfy", reveilARenvoyer(envoye, ReveilChoisi(TypeReveil.Ntfy, "sujet"), 2_000))
        assertTrue("plus d'un jour", reveilARenvoyer(envoye, fcm, 1_000 + VALIDITE_REVEIL))
        assertTrue("horloge reculée", reveilARenvoyer(envoye, fcm, 500))
        assertTrue("valeur illisible", reveilARenvoyer("n'importe quoi", fcm, 2_000))
    }

    @Test
    fun `un sujet ntfy est long, aleatoire et accepte par ntfy`() {
        val sujet = VoieNtfy.nouveauSujet()
        assertTrue(sujet, Regex("^[-_A-Za-z0-9]{1,64}$").matches(sujet))
        assertEquals(42, sujet.length)
        assertNotEquals(sujet, VoieNtfy.nouveauSujet())
    }

    @Test
    fun `Firebase n'est actif qu'avec ses quatre identifiants`() {
        assertFalse(OptionsFirebase().complet)
        assertFalse(OptionsFirebase("cle", "appli", "projet", "").complet)
        assertTrue(OptionsFirebase("cle", "appli", "projet", "123").complet)
    }

    @Test
    fun `seuls les evenements message du flux ntfy reveillent`() {
        assertEquals("aB3dE9", idMessageNtfy("""{"id":"aB3dE9","time":1,"event":"message","topic":"t","message":"1"}"""))
        assertNull(idMessageNtfy("""{"id":"x1","time":1,"event":"keepalive","topic":"t"}"""))
        assertNull(idMessageNtfy("""{"id":"x1","time":1,"event":"open","topic":"t"}"""))
        assertNull(idMessageNtfy("""{"id":"a&since=all","event":"message"}"""))
        assertNull(idMessageNtfy("pas du json"))
        assertNull(idMessageNtfy(""))
    }
}
