package fr.agdc.cocooning.core.securite.sauvegarde

import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemoinSecretTest {
    private val rapide = ParametresArgon2(memoireKio = 1024, iterations = 1, parallelisme = 1)

    @Test
    fun leBonSecretPasseEtUnAutreNon() {
        val temoin = TemoinSecret.creer("Le chat de Alex dort sur le radiateur", Usage.PhraseSauvegarde, rapide)
        assertTrue(TemoinSecret.verifier("  le CHAT de alex dort sur le radiateur ", temoin, Usage.PhraseSauvegarde))
        assertFalse(TemoinSecret.verifier("Le chat de Alex dort sur le canapé", temoin, Usage.PhraseSauvegarde))
    }

    @Test
    fun unTemoinNeSertQuASonUsage() {
        val temoin = TemoinSecret.creer("482913", Usage.CodeAnnulationSos, rapide)
        assertTrue(TemoinSecret.verifier("482913", temoin, Usage.CodeAnnulationSos))
        assertFalse(TemoinSecret.verifier("482913", temoin, Usage.PhraseSauvegarde))
    }

    @Test
    fun deuxTemoinsDuMemeSecretDifferent() {
        val a = TemoinSecret.creer("482913", Usage.CodeAnnulationSos, rapide)
        val b = TemoinSecret.creer("482913", Usage.CodeAnnulationSos, rapide)
        assertFalse(a == b)
    }

    @Test
    fun temoinMalFormeOuTropCouteuxRefuseSansCalcul() {
        val bon = TemoinSecret.creer("482913", Usage.CodeAnnulationSos, rapide)
        assertTrue(TemoinSecret.valide(bon))
        val morceaux = bon.split('$').toMutableList()
        morceaux[2] = (ParametresArgon2.MEMOIRE_MAX_KIO * 4).toString()
        val piege = morceaux.joinToString("$")
        assertFalse(TemoinSecret.valide(piege))
        assertFalse(TemoinSecret.verifier("482913", piege, Usage.CodeAnnulationSos))
        assertFalse(TemoinSecret.valide("n'importe quoi"))
        assertFalse(TemoinSecret.verifier("482913", "", Usage.CodeAnnulationSos))
    }

    @Test
    fun codesDAnnulation() {
        assertNull(CodeAnnulation.refus("482913"))
        assertNull(CodeAnnulation.refus("70315528"))
        assertEquals(CodeAnnulation.Refus.Longueur, CodeAnnulation.refus("4829"))
        assertEquals(CodeAnnulation.Refus.Longueur, CodeAnnulation.refus("4829134829134"))
        assertEquals(CodeAnnulation.Refus.PasQueDesChiffres, CodeAnnulation.refus("48a913"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("111111"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("121212"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("123456"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("987654"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("14071992"))
        assertEquals(CodeAnnulation.Refus.TropSimple, CodeAnnulation.refus("19920714"))
    }
}
