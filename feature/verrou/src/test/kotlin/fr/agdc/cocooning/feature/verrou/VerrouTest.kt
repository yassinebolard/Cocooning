package fr.agdc.cocooning.feature.verrou

import fr.agdc.cocooning.core.securite.sauvegarde.ParametresArgon2
import fr.agdc.cocooning.core.securite.sauvegarde.TemoinSecret
import fr.agdc.cocooning.feature.verrou.domaine.RefusCode
import fr.agdc.cocooning.feature.verrou.domaine.ReglagesVerrou
import fr.agdc.cocooning.feature.verrou.domaine.ResultatSaisie
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VerrouTest {

    private class MagasinMemoire(depart: ReglagesVerrou = ReglagesVerrou(), var phrase: String? = null) : MagasinVerrou {
        val etat = MutableStateFlow(depart)
        override val reglages: Flow<ReglagesVerrou> = etat
        override suspend fun modifier(transformation: (ReglagesVerrou) -> ReglagesVerrou) {
            etat.value = transformation(etat.value)
        }
        override suspend fun temoinPhrase(): String? = phrase
    }

    private var monotone = 0L
    private var murale = 1_000_000L
    private val rapide = ParametresArgon2(memoireKio = 64, iterations = 1, parallelisme = 1)

    private var demarrage = 7

    private fun TestScope.verrou(magasin: MagasinVerrou, codeSos: String? = null) = Verrou(
        magasin = magasin,
        cle = CleBiometrie("test"),
        portee = backgroundScope,
        numeroDemarrage = { demarrage },
        estCodeAnnulation = { it == codeSos },
        monotone = { monotone },
        murale = { murale },
        calcul = UnconfinedTestDispatcher(testScheduler),
    ).also { runCurrent() }

    private fun temoin(code: String) = TemoinSecret.creer(code, TemoinSecret.Usage.CodeVerrou, rapide)

    @Test
    fun `sans code, l'appli s'ouvre directement`() = runTest(UnconfinedTestDispatcher()) {
        val v = verrou(MagasinMemoire())
        assertTrue(v.etat.value.charge)
        assertFalse(v.etat.value.verrouille)
    }

    @Test
    fun `avec un code, l'appli demarre verrouillee et le bon code l'ouvre`() = runTest(UnconfinedTestDispatcher()) {
        val v = verrou(MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913"))))
        assertTrue(v.etat.value.verrouille)
        assertEquals(ResultatSaisie.Faux(4), v.essayerCode("111111"))
        assertTrue(v.etat.value.verrouille)
        assertEquals(ResultatSaisie.Bon, v.essayerCode("482913"))
        assertFalse(v.etat.value.verrouille)
    }

    @Test
    fun `verrou apres le delai d'inactivite`() = runTest(UnconfinedTestDispatcher()) {
        val magasin = MagasinMemoire()
        val v = verrou(magasin)
        assertNull(v.definirCode("482913", "482913"))
        assertFalse("activer ne ferme pas l'écran en cours", v.etat.value.verrouille)
        monotone += 299_000
        v.verifier()
        assertFalse(v.etat.value.verrouille)
        v.interaction()
        monotone += 299_000
        v.verifier()
        assertFalse(v.etat.value.verrouille)
        monotone += 1_000
        v.quitte()
        monotone += 300_000
        v.verifier()
        assertTrue(v.etat.value.verrouille)
    }

    @Test
    fun `les notifications se cachent des que l'appli demanderait son code`() = runTest(UnconfinedTestDispatcher()) {
        val sansCode = verrou(MagasinMemoire())
        assertFalse(sansCode.exigeraitCode())

        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913")))
        val v = verrou(magasin)
        assertTrue("démarrage verrouillé", v.exigeraitCode())
        assertEquals(ResultatSaisie.Bon, v.essayerCode("482913"))
        assertFalse(v.exigeraitCode())
        v.quitte()
        monotone += 299_000
        assertFalse(v.exigeraitCode())
        // En arrière-plan, personne n'appelle verifier() : le délai écoulé suffit.
        monotone += 1_000
        assertFalse(v.etat.value.verrouille)
        assertTrue(v.exigeraitCode())
    }

    @Test
    fun `codes refuses`() = runTest(UnconfinedTestDispatcher()) {
        val v = verrou(MagasinMemoire(), codeSos = "739164")
        assertEquals(RefusCode.Longueur, v.definirCode("482", "482"))
        assertEquals(RefusCode.TropSimple, v.definirCode("1234", "1234"))
        assertNull(v.definirCode("4829", "4829"))
        assertEquals(RefusCode.TropSimple, v.definirCode("123456", "123456"))
        assertEquals(RefusCode.TropSimple, v.definirCode("111111", "111111"))
        assertEquals(RefusCode.Differents, v.definirCode("482913", "482914"))
        assertEquals(RefusCode.PareilQueSos, v.definirCode("739164", "739164"))
        assertNull(v.definirCode("482913", "482913"))
    }

    @Test
    fun `trop d'erreurs, attente, puis essai permis`() = runTest(UnconfinedTestDispatcher()) {
        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913")))
        val v = verrou(magasin)
        repeat(5) { v.essayerCode("000001") }
        assertEquals(ResultatSaisie.Attendre(30_000), v.essayerCode("000001"))
        // Même le bon code attend.
        assertEquals(ResultatSaisie.Attendre(30_000), v.essayerCode("482913"))
        murale += 30_000
        assertEquals(ResultatSaisie.Bon, v.essayerCode("482913"))
        assertEquals(0, magasin.etat.value.echecs)
    }

    @Test
    fun `code oublie, la phrase permet d'en choisir un autre`() = runTest(UnconfinedTestDispatcher()) {
        val phrase = TemoinSecret.creer("le chat dort sur le radiateur bleu", TemoinSecret.Usage.PhraseSauvegarde, rapide)
        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913"), biometrie = true), phrase = phrase)
        val v = verrou(magasin)
        assertTrue(v.phraseDisponible())
        assertEquals(ResultatSaisie.Faux(4), v.essayerPhrase("une autre phrase"))
        assertEquals(ResultatSaisie.Bon, v.essayerPhrase("Le chat dort sur le radiateur bleu"))
        assertTrue("la phrase seule n'ouvre pas", v.etat.value.verrouille)
        assertNull(v.remplacerApresPhrase("590274", "590274"))
        assertFalse(v.etat.value.verrouille)
        assertFalse("empreinte coupée", magasin.etat.value.biometrie)
        assertEquals(ResultatSaisie.Bon, v.essayerCode("590274"))
    }

    @Test
    fun `couper le verrou ouvre et efface le code`() = runTest(UnconfinedTestDispatcher()) {
        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913"), delaiSecondes = 60))
        val v = verrou(magasin)
        v.desactiver()
        assertFalse(v.etat.value.verrouille)
        assertNull(magasin.etat.value.temoinCode)
        assertEquals(60, magasin.etat.value.delaiSecondes)
    }

    @Test
    fun `empreinte non prouvee, l'appli reste verrouillee`() = runTest(UnconfinedTestDispatcher()) {
        val v = verrou(MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913"), biometrie = true)))
        assertFalse(v.ouvrirParBiometrie(null))
        assertTrue(v.etat.value.verrouille)
    }

    @Test
    fun `appli fermee par Android puis rouverte avant le delai, pas de code`() = runTest(UnconfinedTestDispatcher()) {
        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913")))
        val v1 = verrou(magasin)
        v1.essayerCode("482913")
        monotone += 10_000
        v1.quitte()
        runCurrent()
        // Nouveau processus, 2 min plus tard : délai de 5 min pas écoulé.
        monotone += 120_000
        assertFalse(verrou(magasin).etat.value.verrouille)
        // 5 min après le départ : verrouillée.
        monotone += 180_000
        assertTrue(verrou(magasin).etat.value.verrouille)
        // Téléphone redémarré : verrouillée même tout de suite.
        monotone = 1_000
        demarrage = 8
        assertTrue(verrou(magasin).etat.value.verrouille)
    }

    @Test
    fun `au redemarrage seulement, jamais par inactivite`() = runTest(UnconfinedTestDispatcher()) {
        val magasin = MagasinMemoire(ReglagesVerrou(temoinCode = temoin("482913"), delaiSecondes = 0))
        val v = verrou(magasin)
        v.essayerCode("482913")
        monotone += 10 * 3_600_000L
        v.verifier()
        assertFalse(v.etat.value.verrouille)
        v.quitte()
        runCurrent()
        monotone += 24 * 3_600_000L
        assertFalse(verrou(magasin).etat.value.verrouille)
        demarrage = 8
        assertTrue(verrou(magasin).etat.value.verrouille)
    }
}
