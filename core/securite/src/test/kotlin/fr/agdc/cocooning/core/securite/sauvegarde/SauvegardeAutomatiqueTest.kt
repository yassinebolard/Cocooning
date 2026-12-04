package fr.agdc.cocooning.core.securite.sauvegarde

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sauvegarde quotidienne par clé dérivée, localisateur et transfert par QR code (EF-CPT-08 et 09). */
class SauvegardeAutomatiqueTest {

    private val rapide = ParametresArgon2(memoireKio = 1024, iterations = 1, parallelisme = 1)
    private val phrase = "Le chat de Alex dort sur le radiateur bleu"
    private val contenu = ContenuSauvegarde(mapOf("cle/a.db" to "0123".toByteArray(), "base/a.db" to ByteArray(3000) { it.toByte() }))

    @Test
    fun unFichierScelleParLaCleDeriveeSOuvreAvecLaPhrase() {
        val cle = SauvegardeChiffree.deriverCle(phrase, rapide)
        val fichier = SauvegardeChiffree.scellerAvecCle(contenu, cle)
        val relu = SauvegardeChiffree.ouvrir(fichier, "  le CHAT de alex dort sur le radiateur bleu ")
        assertArrayEquals(contenu["base/a.db"], relu["base/a.db"])
    }

    @Test
    fun deuxScellementsAvecLaMemeCleDifferent() {
        val cle = SauvegardeChiffree.deriverCle(phrase, rapide)
        val a = SauvegardeChiffree.scellerAvecCle(contenu, cle)
        val b = SauvegardeChiffree.scellerAvecCle(contenu, cle)
        assertFalse(a.contentEquals(b))
    }

    @Test(expected = EchecOuverture.PhraseIncorrecte::class)
    fun uneAutrePhraseNOuvrePasLeFichierQuotidien() {
        val fichier = SauvegardeChiffree.scellerAvecCle(contenu, SauvegardeChiffree.deriverCle(phrase, rapide))
        SauvegardeChiffree.ouvrir(fichier, "Le chat de Alex dort sur le radiateur vert")
    }

    @Test(expected = IllegalArgumentException::class)
    fun uneCleNeSeDeriveQueDUnePhraseAcceptable() {
        SauvegardeChiffree.deriverCle("court", rapide)
    }

    @Test
    fun laCleDeriveeSeRangeEtSeRelit() {
        val cle = SauvegardeChiffree.deriverCle(phrase, rapide)
        val relue = CleDerivee.decoder(cle.encoder())
        assertNotNull(relue)
        relue!!
        assertArrayEquals(cle.cle, relue.cle)
        assertArrayEquals(cle.sel, relue.sel)
        assertEquals(cle.parametres, relue.parametres)
        assertNull(CleDerivee.decoder(ByteArray(5)))
    }

    @Test
    fun leLocalisateurNeDependQueDeLaPhraseNormalisee() {
        val a = SauvegardeChiffree.localisateur(phrase, rapide)
        val b = SauvegardeChiffree.localisateur("le chat de ALEX  dort sur le radiateur bleu", rapide)
        val c = SauvegardeChiffree.localisateur("Le chat de Alex dort sur le radiateur vert", rapide)
        assertEquals(32, a.size)
        assertArrayEquals(a, b)
        assertFalse(a.contentEquals(c))
    }

    @Test
    fun leLocalisateurNEstPasLaCleDuFichier() {
        val cle = SauvegardeChiffree.deriverCle(phrase, rapide)
        assertFalse(cle.cle.contentEquals(SauvegardeChiffree.localisateur(phrase, rapide)))
    }

    @Test
    fun allerRetourDUnTransfert() {
        val cle = SauvegardeChiffree.nouvelleCleTransfert()
        val fichier = SauvegardeChiffree.scellerPourTransfert(contenu, cle)
        assertTrue(SauvegardeChiffree.estUneSauvegarde(fichier))
        val relu = SauvegardeChiffree.ouvrirTransfert(fichier, cle)
        assertArrayEquals(contenu["cle/a.db"], relu["cle/a.db"])
    }

    @Test(expected = EchecOuverture.PhraseIncorrecte::class)
    fun unTransfertNeSOuvrePasAvecUneAutreCle() {
        val fichier = SauvegardeChiffree.scellerPourTransfert(contenu, SauvegardeChiffree.nouvelleCleTransfert())
        SauvegardeChiffree.ouvrirTransfert(fichier, SauvegardeChiffree.nouvelleCleTransfert())
    }

    @Test(expected = EchecOuverture.FichierIllisible::class)
    fun unTransfertNEstPasUneSauvegardeAPhrase() {
        val fichier = SauvegardeChiffree.scellerPourTransfert(contenu, SauvegardeChiffree.nouvelleCleTransfert())
        SauvegardeChiffree.ouvrir(fichier, phrase)
    }

    @Test(expected = EchecOuverture.FichierIllisible::class)
    fun uneSauvegardeAPhraseNEstPasUnTransfert() {
        SauvegardeChiffree.ouvrirTransfert(SauvegardeChiffree.sceller(contenu, phrase, rapide), SauvegardeChiffree.nouvelleCleTransfert())
    }
}
