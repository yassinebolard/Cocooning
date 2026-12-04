package fr.agdc.cocooning.core.reseau

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IndicateurEcritureTest {

    private val cle = mapOf("a1" to ByteArray(32) { it.toByte() })
    private var horloge = 1_000_000L
    private fun chiffreur(espace: String = "espace", cles: Map<String, ByteArray> = cle) =
        ChiffreurEcriture(espace, cles = { cles }, maintenant = { horloge })

    @Test
    fun `aller-retour chiffre, les deux etats`() = runTest {
        val c = chiffreur()
        assertEquals(true, c.dechiffrer(c.chiffrer(true, "moi", "toi")!!, "moi", "toi"))
        assertEquals(false, c.dechiffrer(c.chiffrer(false, "moi", "toi")!!, "moi", "toi"))
    }

    @Test
    fun `rien du clair ne se voit, meme taille pour ecrit et arret`() = runTest {
        val c = chiffreur()
        val ecrit = c.chiffrer(true, "moi", "toi")!!
        val arret = c.chiffrer(false, "moi", "toi")!!
        assertEquals(ecrit.size, arret.size)
        assertFalse(ecrit.contentEquals(c.chiffrer(true, "moi", "toi")!!))
    }

    @Test
    fun `redirige, autre espace, autre cle ou altere, refuse`() = runTest {
        val c = chiffreur()
        val octets = c.chiffrer(true, "moi", "toi")!!
        assertNull(c.dechiffrer(octets, "moi", "autre"))
        assertNull(c.dechiffrer(octets, "intrus", "toi"))
        assertNull(chiffreur(espace = "ailleurs").dechiffrer(octets, "moi", "toi"))
        assertNull(chiffreur(cles = mapOf("b2" to ByteArray(32))).dechiffrer(octets, "moi", "toi"))
        val altere = octets.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(c.dechiffrer(altere, "moi", "toi"))
        assertNull(c.dechiffrer(byteArrayOf(9, 9), "moi", "toi"))
    }

    @Test
    fun `trop vieux, rejoue, refuse`() = runTest {
        val c = chiffreur()
        val octets = c.chiffrer(true, "moi", "toi")!!
        horloge += ChiffreurEcriture.FRAICHEUR_MS + 1
        assertNull(c.dechiffrer(octets, "moi", "toi"))
    }

    @Test
    fun `sans cle de couple, rien ne part`() = runTest {
        assertNull(chiffreur(cles = emptyMap()).chiffrer(true, "moi", "toi"))
    }

    @Test
    fun `frappe annoncee une fois puis rappelee, arret apres le silence`() = runTest {
        val envois = mutableListOf<Boolean>()
        val indicateur = IndicateurEcriture(this, envoyer = { envois += it }, maintenant = { testScheduler.currentTime })
        indicateur.saisieModifiee("B")
        indicateur.saisieModifiee("Bo")
        runCurrent()
        assertEquals(listOf(true), envois)
        advanceTimeBy(4_000)
        indicateur.saisieModifiee("Bon")
        runCurrent()
        assertEquals(listOf(true, true), envois)
        advanceTimeBy(5_001)
        assertEquals(listOf(true, true, false), envois)
        indicateur.arret()
        runCurrent()
        assertEquals(listOf(true, true, false), envois)
    }

    @Test
    fun `saisie videe ou envoi, arret tout de suite`() = runTest {
        val envois = mutableListOf<Boolean>()
        val indicateur = IndicateurEcriture(this, envoyer = { envois += it }, maintenant = { testScheduler.currentTime })
        indicateur.saisieModifiee("Salut")
        indicateur.saisieModifiee("")
        runCurrent()
        assertEquals(listOf(true, false), envois)
        indicateur.saisieModifiee("Re")
        indicateur.arret()
        advanceTimeBy(10_000)
        assertEquals(listOf(true, false, true, false), envois)
    }

    @Test
    fun `partenaire affiche puis eteint seul sans nouvelle`() = runTest {
        val indicateur = IndicateurEcriture(this, envoyer = {}, maintenant = { testScheduler.currentTime })
        indicateur.recu(true)
        assertTrue(indicateur.partenaireEcrit.value)
        advanceTimeBy(6_000)
        indicateur.recu(true)
        advanceTimeBy(6_000)
        assertTrue(indicateur.partenaireEcrit.value)
        advanceTimeBy(1_001)
        assertFalse(indicateur.partenaireEcrit.value)
        indicateur.recu(true)
        indicateur.recu(false)
        assertFalse(indicateur.partenaireEcrit.value)
    }

    @Test
    fun `trame ephemere lue par le client temps reel`() {
        val lue = ClientTempsReel.lire("""{"trame":"ephemere","appareil":"a","contenu":"AQI="}""")
        assertNotNull(lue as? fr.agdc.cocooning.protocole.api.TrameTempsReel.Ephemere)
        assertEquals("a", (lue as fr.agdc.cocooning.protocole.api.TrameTempsReel.Ephemere).appareil)
        assertNull(ClientTempsReel.lire("pas du json"))
    }
}
