package fr.agdc.cocooning.feature.sauvegarde

import fr.agdc.cocooning.core.securite.sauvegarde.CleDerivee
import fr.agdc.cocooning.core.securite.sauvegarde.ContenuSauvegarde
import fr.agdc.cocooning.core.securite.sauvegarde.EchecOuverture
import fr.agdc.cocooning.core.securite.sauvegarde.ParametresArgon2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private const val PHRASE = "parapluie violet mange trois cerises"

/** Coffre factice : la « clé » est la phrase, le localisateur aussi. */
private class CoffreServeurFactice : CoffreSauvegarde {
    var restaure: ContenuSauvegarde? = null
    override suspend fun exporter(phrase: String) = "F:$phrase".toByteArray()
    override suspend fun ouvrir(fichier: ByteArray, phrase: String): ContenuSauvegarde {
        if (String(fichier) != "A:${phrase.trim().lowercase()}") throw EchecOuverture.PhraseIncorrecte()
        return ContenuSauvegarde(mapOf("base/x" to byteArrayOf(1)))
    }
    override suspend fun restaurer(contenu: ContenuSauvegarde) {
        restaure = contenu
    }
    override suspend fun deriverCle(phrase: String) =
        CleDerivee(phrase.trim().lowercase().toByteArray(), ByteArray(16), ParametresArgon2.PAR_DEFAUT)
    override suspend fun localisateur(phrase: String) = "L:${phrase.trim().lowercase()}".toByteArray()
    override suspend fun exporterAvecCle(cle: CleDerivee) = ("A:" + String(cle.cle).trimEnd(Char(0))).toByteArray()
    override suspend fun exporterPourTransfert(cle: ByteArray) = cle.copyOf()
    override suspend fun ouvrirTransfert(fichier: ByteArray, cle: ByteArray): ContenuSauvegarde {
        if (!fichier.contentEquals(cle)) throw EchecOuverture.PhraseIncorrecte()
        return ContenuSauvegarde(mapOf("base/t" to byteArrayOf(2)))
    }
}

private class ServeurFactice : ServeurSauvegarde {
    var inscrit = true
    var horsLigne = false
    val sauvegardes = mutableMapOf<String, ByteArray>()
    val proprietaires = mutableMapOf<String, String>()
    var moi = "yassine"
    val transferts = mutableMapOf<String, ByteArray>()
    val etats = mutableMapOf<String, EtatTransfertDepose>()
    var depots = 0

    override suspend fun inscrit() = inscrit
    override suspend fun deposer(localisateur: ByteArray, fichier: ByteArray): Instant {
        if (horsLigne) throw ServeurInjoignable()
        val cle = String(localisateur)
        if (proprietaires[cle].let { it != null && it != moi }) throw PhraseDejaUtilisee()
        proprietaires[cle] = moi
        sauvegardes[cle] = fichier
        depots++
        return Instant.parse("2026-12-01T02:00:00Z")
    }
    override suspend fun recuperer(localisateur: ByteArray): ByteArray? {
        if (horsLigne) throw ServeurInjoignable()
        return sauvegardes[String(localisateur)]
    }
    override suspend fun creerTransfert(fichier: ByteArray): TransfertDepose {
        if (horsLigne) throw ServeurInjoignable()
        transferts["t1"] = fichier
        etats["t1"] = EtatTransfertDepose.Attente
        return TransfertDepose("t1", Instant.parse("2026-12-01T08:15:00Z"))
    }
    override suspend fun etatTransfert(id: String) = etats[id] ?: EtatTransfertDepose.Expire
    override suspend fun retirerTransfert(id: String): ByteArray? = transferts.remove(id)?.also { etats[id] = EtatTransfertDepose.Recupere }
}

private class SuiviAutoFactice : SuiviSauvegarde, SuiviSauvegardeAuto {
    val r = MutableStateFlow<ReglageSauvegardeAuto?>(null)
    val d = MutableStateFlow<Instant?>(null)
    val e = MutableStateFlow<Instant?>(null)
    val premier = MutableStateFlow(false)
    var temoin: String? = null
    override val reglage = r
    override val derniereSauvegarde = d
    override val dernierEchec = e
    override suspend fun activer(reglage: ReglageSauvegardeAuto) { r.value = reglage }
    override suspend fun desactiver() { r.value = null }
    override suspend fun noterSauvegarde(le: Instant) { d.value = le; e.value = null }
    override suspend fun noterEchec(le: Instant) { e.value = le }
    override val dernierExport = MutableStateFlow<LocalDate?>(null)
    override val rappelReporteJusquau = MutableStateFlow<LocalDate?>(null)
    override val premierLancementTermine = premier
    override suspend fun noterExport(jour: LocalDate) {}
    override suspend fun reporterRappel(jusquau: LocalDate) {}
    override suspend fun terminerPremierLancement() { premier.value = true }
    override suspend fun retenirTemoinPhrase(temoin: String) { this.temoin = temoin }
}

private class FichiersVides : FichiersSauvegarde {
    override suspend fun ecrire(adresse: String, octets: ByteArray) {}
    override suspend fun lire(adresse: String) = ByteArray(0)
    override suspend fun nom(adresse: String): String? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class SauvegardeServeurTest {

    private val horloge = Clock.fixed(Instant.parse("2026-12-01T08:00:00Z"), ZoneOffset.UTC)
    private val coffre = CoffreServeurFactice()
    private val serveur = ServeurFactice()
    private val suivi = SuiviAutoFactice()
    private val dependances = DependancesSauvegarde(coffre, FichiersVides(), suivi, horloge, serveur, suivi)
    private val automatique get() = checkNotNull(dependances.automatique)
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun preparer() = Dispatchers.setMain(dispatcher)

    @After
    fun nettoyer() = Dispatchers.resetMain()

    private fun test(bloc: suspend TestScope.() -> Unit) = runTest(dispatcher) { bloc() }

    // Sauvegarde automatique

    @Test
    fun `activer fait la premiere sauvegarde et retient la cle, jamais la phrase`() = test {
        val resultat = automatique.activer(PHRASE)
        assertTrue(resultat is ResultatSauvegarde.Faite)
        val reglage = checkNotNull(suivi.r.value)
        assertArrayEquals("L:$PHRASE".toByteArray(), reglage.localisateur)
        assertEquals(Instant.parse("2026-12-01T02:00:00Z"), suivi.d.value)
    }

    @Test
    fun `une phrase deja prise par l'autre membre n'est pas retenue`() = test {
        serveur.proprietaires["L:$PHRASE"] = "alex"
        assertEquals(ResultatSauvegarde.PhrasePrise, automatique.activer(PHRASE))
        assertNull(suivi.r.value)
    }

    @Test
    fun `hors ligne, l'activation est retenue et la sauvegarde attend`() = test {
        serveur.horsLigne = true
        assertEquals(ResultatSauvegarde.HorsLigne, automatique.activer(PHRASE))
        assertNotNull(suivi.r.value)
        assertNotNull(suivi.e.value)
        serveur.horsLigne = false
        assertTrue(automatique.aFaire())
        assertTrue(automatique.sauvegarder() is ResultatSauvegarde.Faite)
        assertNull(suivi.e.value)
    }

    @Test
    fun `rien a faire tant qu'elle n'est pas activee, ni moins de vingt heures apres la derniere`() = test {
        assertEquals(ResultatSauvegarde.PasActivee, automatique.sauvegarder())
        assertTrue(!automatique.aFaire())
        automatique.activer(PHRASE)
        suivi.d.value = horloge.instant().minusSeconds(3600)
        assertTrue(!automatique.aFaire())
        suivi.d.value = horloge.instant().minusSeconds(21 * 3600)
        assertTrue(automatique.aFaire())
    }

    @Test
    fun `pas de depot avant d'avoir un espace`() = test {
        serveur.inscrit = false
        assertEquals(ResultatSauvegarde.PasInscrit, automatique.activer(PHRASE))
        assertEquals(0, serveur.depots)
    }

    @Test
    fun `le formulaire automatique active la sauvegarde et retient le temoin`() = test {
        val vm = ExportViewModel(dependances, ModePhrase.Automatique)
        vm.changerPhrase(PHRASE)
        vm.changerConfirmation(PHRASE)
        vm.indiquerCompris(true)
        vm.activer()
        advanceUntilIdle()
        assertEquals(EtapeExport.Termine, vm.formulaire.value.etape)
        assertEquals("", vm.formulaire.value.phrase)
        assertNotNull(suivi.r.value)
    }

    @Test
    fun `le formulaire automatique signale une phrase deja prise`() = test {
        serveur.proprietaires["L:$PHRASE"] = "alex"
        val vm = ExportViewModel(dependances, ModePhrase.Automatique)
        vm.changerPhrase(PHRASE)
        vm.changerConfirmation(PHRASE)
        vm.indiquerCompris(true)
        vm.activer()
        advanceUntilIdle()
        assertEquals(EtapeExport.Saisie, vm.formulaire.value.etape)
        assertEquals(ExportViewModel.PHRASE_PRISE, vm.formulaire.value.erreur)
    }

    @Test
    fun `l'etat de l'ecran Sauvegarde se dit en peu de mots`() {
        val zone = ZoneId.of("Europe/Paris")
        val jour = LocalDate.of(2026, 12, 1)
        assertEquals("Arrêtée", TextesSauvegarde.etat(EtatEcranSauvegarde(), jour, zone))
        assertEquals(
            "Dernière : aujourd'hui, 03:00",
            TextesSauvegarde.etat(EtatEcranSauvegarde(active = true, derniere = Instant.parse("2026-12-01T02:00:00Z")), jour, zone),
        )
        assertEquals(
            "Dernière : hier, 03:00, en attente",
            TextesSauvegarde.etat(
                EtatEcranSauvegarde(active = true, derniere = Instant.parse("2026-11-30T02:00:00Z"), echec = Instant.EPOCH),
                jour,
                zone,
            ),
        )
    }

    // Restauration par la phrase

    @Test
    fun `un nouveau telephone retrouve la sauvegarde avec la phrase seule`() = test {
        automatique.activer(PHRASE)
        val vm = RestaurationViewModel(dependances)
        vm.choisirSource(SourceRestauration.Phrase)
        vm.changerPhrase("  Parapluie violet mange trois cerises ")
        vm.restaurer()
        advanceUntilIdle()
        assertEquals(EtapeRestauration.Termine, vm.formulaire.value.etape)
        assertNotNull(coffre.restaure)
        assertTrue(suivi.premier.value)
    }

    @Test
    fun `une phrase sans sauvegarde le dit sans rien modifier`() = test {
        val vm = RestaurationViewModel(dependances)
        vm.choisirSource(SourceRestauration.Phrase)
        vm.changerPhrase("une tout autre phrase bien longue")
        vm.restaurer()
        advanceUntilIdle()
        assertEquals(EtapeRestauration.Saisie, vm.formulaire.value.etape)
        assertEquals(RestaurationViewModel.AUCUNE_SAUVEGARDE, vm.formulaire.value.erreurPhrase)
        assertNull(coffre.restaure)
    }

    @Test
    fun `sans reseau la restauration par phrase le dit`() = test {
        serveur.horsLigne = true
        val vm = RestaurationViewModel(dependances)
        vm.choisirSource(SourceRestauration.Phrase)
        vm.changerPhrase(PHRASE)
        vm.restaurer()
        advanceUntilIdle()
        assertEquals(RestaurationViewModel.HORS_LIGNE, vm.formulaire.value.erreur)
    }

    @Test
    fun `le retour ramene au choix de la source, puis quitte`() = test {
        val vm = RestaurationViewModel(dependances)
        vm.choisirSource(SourceRestauration.Phrase)
        assertTrue(vm.revenirAuxSources())
        assertNull(vm.formulaire.value.source)
        assertTrue(!vm.revenirAuxSources())
    }

    // Transfert par QR code

    @Test
    fun `le code du QR se relit et refuse le reste`() {
        val cle = ByteArray(32) { it.toByte() }
        val (id, relue) = checkNotNull(CodeTransfert.lire(CodeTransfert.pourQr("abc_D-9", cle)))
        assertEquals("abc_D-9", id)
        assertArrayEquals(cle, relue)
        assertNull(CodeTransfert.lire("COCOONING:ABCD1234"))
        assertNull(CodeTransfert.lire("COCOONING-TRANSFERT:abc.cle"))
        assertNull(CodeTransfert.lire("COCOONING-TRANSFERT:a/b." + "A".repeat(43)))
    }

    @Test
    fun `l'ancien telephone montre le QR puis voit le transfert abouti`() = test {
        val ancien = TransfertViewModel(coffre, serveur, intervalle = 1_000)
        runCurrent()
        val pret = ancien.etat.value as EtatEcranTransfert.Pret

        val nouveau = RestaurationViewModel(dependances)
        nouveau.qrLu(pret.qr)
        advanceTimeBy(500)
        runCurrent()
        assertEquals(EtapeRestauration.Termine, nouveau.formulaire.value.etape)
        assertNotNull(coffre.restaure!!["base/t"])

        advanceTimeBy(1_500)
        runCurrent()
        assertEquals(EtatEcranTransfert.Termine, ancien.etat.value)
    }

    @Test
    fun `un QR deja utilise ou etranger est refuse`() = test {
        val vm = RestaurationViewModel(dependances)
        vm.qrLu("https://exemple.fr")
        assertEquals(RestaurationViewModel.PAS_UN_QR, vm.formulaire.value.erreurFichier)
        vm.qrLu(CodeTransfert.pourQr("inconnu", ByteArray(32)))
        advanceUntilIdle()
        assertEquals(RestaurationViewModel.QR_EXPIRE, vm.formulaire.value.erreurFichier)
        assertNull(coffre.restaure)
    }

    @Test
    fun `sans reseau l'ancien telephone propose de reessayer`() = test {
        serveur.horsLigne = true
        val vm = TransfertViewModel(coffre, serveur)
        runCurrent()
        assertEquals(EtatEcranTransfert.Erreur(TransfertViewModel.HORS_LIGNE), vm.etat.value)
        serveur.horsLigne = false
        vm.preparer()
        runCurrent()
        assertTrue(vm.etat.value is EtatEcranTransfert.Pret)
    }
}
