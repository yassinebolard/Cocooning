package fr.agdc.cocooning.feature.verrou.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegleVerrouTest {
    private val actif = ReglagesVerrou(temoinCode = "x", delaiSecondes = 300)

    @Test
    fun `sans code, jamais de verrou`() {
        assertFalse(RegleVerrou.doitVerrouiller(ReglagesVerrou(), 0, 10_000_000))
    }

    @Test
    fun `verrou au bout du delai, pas avant`() {
        assertFalse(RegleVerrou.doitVerrouiller(actif, 1_000, 1_000 + 299_999))
        assertTrue(RegleVerrou.doitVerrouiller(actif, 1_000, 1_000 + 300_000))
    }

    @Test
    fun `cinq essais libres puis attentes croissantes`() {
        (0..5).forEach { assertEquals(0L, RegleVerrou.attenteApres(it)) }
        assertEquals(30_000L, RegleVerrou.attenteApres(6))
        assertEquals(60_000L, RegleVerrou.attenteApres(7))
        assertEquals(300_000L, RegleVerrou.attenteApres(8))
        assertEquals(900_000L, RegleVerrou.attenteApres(9))
        assertEquals(900_000L, RegleVerrou.attenteApres(50))
    }

    @Test
    fun `attente qui diminue avec le temps`() {
        val r = actif.copy(echecs = 6, dernierEchec = 100_000)
        assertEquals(30_000L, RegleVerrou.attenteRestante(r, 100_000))
        assertEquals(10_000L, RegleVerrou.attenteRestante(r, 120_000))
        assertEquals(0L, RegleVerrou.attenteRestante(r, 130_000))
    }

    @Test
    fun `heure reculee, attente entiere`() {
        val r = actif.copy(echecs = 7, dernierEchec = 100_000)
        assertEquals(60_000L, RegleVerrou.attenteRestante(r, 50_000))
    }

    @Test
    fun `reponse apres une erreur`() {
        assertEquals(ResultatSaisie.Faux(4), RegleVerrou.reponseEchec(actif.copy(echecs = 1)))
        assertEquals(ResultatSaisie.Faux(0), RegleVerrou.reponseEchec(actif.copy(echecs = 5)))
        assertEquals(ResultatSaisie.Attendre(30_000), RegleVerrou.reponseEchec(actif.copy(echecs = 6)))
    }

    @Test
    fun `le delai par defaut est celui du cahier et fait partie des choix`() {
        assertEquals(300, RegleVerrou.DELAI_PAR_DEFAUT)
        assertTrue(RegleVerrou.DELAI_PAR_DEFAUT in RegleVerrou.DELAIS)
    }

    @Test
    fun `code de 4 a 12 chiffres, ni suite ni repetition`() {
        assertEquals(RefusCode.Longueur, RegleVerrou.refusCode("482"))
        assertEquals(RefusCode.Longueur, RegleVerrou.refusCode("4829134829134"))
        assertEquals(RefusCode.PasQueDesChiffres, RegleVerrou.refusCode("48a9"))
        assertEquals(RefusCode.TropSimple, RegleVerrou.refusCode("0000"))
        assertEquals(RefusCode.TropSimple, RegleVerrou.refusCode("4321"))
        assertEquals(RefusCode.TropSimple, RegleVerrou.refusCode("123456"))
        assertEquals(null, RegleVerrou.refusCode("4829"))
        assertEquals(null, RegleVerrou.refusCode("48291"))
        assertEquals(null, RegleVerrou.refusCode("482913"))
    }

    @Test
    fun `demarrage verrouille seulement si le delai est passe ou le telephone redemarre`() {
        val r = actif.copy(quitteLe = 10_000, demarrage = 3)
        assertFalse(RegleVerrou.verrouAuDemarrage(r, 10_000 + 299_000, 3))
        assertTrue(RegleVerrou.verrouAuDemarrage(r, 10_000 + 300_000, 3))
        assertTrue("redémarré", RegleVerrou.verrouAuDemarrage(r, 20_000, 4))
        assertTrue("sans trace", RegleVerrou.verrouAuDemarrage(actif, 20_000, 3))
        assertTrue("numéro inconnu", RegleVerrou.verrouAuDemarrage(r, 20_000, -1))
        assertFalse("sans code", RegleVerrou.verrouAuDemarrage(ReglagesVerrou(), 0, 3))
        val redemarrage = r.copy(delaiSecondes = RegleVerrou.AU_REDEMARRAGE)
        assertFalse(RegleVerrou.verrouAuDemarrage(redemarrage, 99_000_000, 3))
        assertFalse(RegleVerrou.doitVerrouiller(redemarrage, 0, 99_000_000))
    }
}
