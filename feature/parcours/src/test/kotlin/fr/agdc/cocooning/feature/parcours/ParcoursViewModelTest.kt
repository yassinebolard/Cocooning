package fr.agdc.cocooning.feature.parcours

import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfilsMemoire
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.recevoirProfil
import fr.agdc.cocooning.core.reseau.CodeSecuritePartenaire
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.EtatInscription
import fr.agdc.cocooning.core.reseau.RapportSynchro
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ParcoursViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun avant() = Dispatchers.setMain(dispatcher)

    @After fun apres() = Dispatchers.resetMain()

    private class FausseMessagerie(var etat: EtatInscription = EtatInscription.NonInscrit) : ServiceMessagerie {
        var refusRejoindre: Exception? = null
        val codesRejoints = mutableListOf<String>()
        override suspend fun etat() = etat
        override suspend fun creerEspace(): Pair<String, Long> {
            etat = EtatInscription.Inscrit
            return "ABCD2345" to Long.MAX_VALUE
        }
        override suspend fun rejoindre(code: String) {
            refusRejoindre?.let { throw it }
            codesRejoints += code
            etat = EtatInscription.Inscrit
        }
        override suspend fun reprendre() = Unit
        override suspend fun moi() = IdMembre("moi")
        override fun conversation(): Flow<List<Message>> = emptyFlow()
        override suspend fun ecrire(texte: String, reponseA: IdMessage?): ResultatMessagerie = error("inutile")
        override suspend fun reessayer(id: IdMessage): ResultatMessagerie = error("inutile")
        override suspend fun envoyerMedia(piece: fr.agdc.cocooning.core.messagerie.domaine.PieceJointe, reponseA: IdMessage?): ResultatMessagerie = error("inutile")
        override suspend fun telechargerMedias() = Unit
        override suspend fun supprimerPourMoi(id: IdMessage): ResultatMessagerie = error("inutile")
        override suspend fun synchroniser() = RapportSynchro()
        override suspend fun accuserLecture(messages: List<Message>) = Unit
        override fun nonLus(): Flow<Int> = flowOf(0)
        override suspend fun marquerLus(messages: List<Message>) = Unit
        override suspend fun codeSecurite(): CodeSecuritePartenaire? = null
        override suspend fun confirmerCode(membre: IdMembre) = Unit
        override suspend fun ignorerChangements() = Unit
        override suspend fun codeAChange() = false
    }

    private class Banc(etatInitial: EtatProfils = EtatProfils(), inscription: EtatInscription = EtatInscription.NonInscrit) {
        val profils = MagasinProfilsMemoire(etatInitial)
        val messagerie = FausseMessagerie(inscription)
        var termine = false
        val vm = ParcoursViewModel(
            DependancesParcours(
                profils = profils,
                messagerie = messagerie,
                inviter = { "NOUV2345" to Long.MAX_VALUE },
                demanderSynchro = {},
                terminer = { termine = true },
            ),
        )
    }

    private fun TestScope.demarrer(banc: Banc): Banc = banc.also { runCurrent() }

    @Test
    fun `parcours complet du createur de l'espace (EF-ONB-01 a 03)`() = runTest(dispatcher) {
        val banc = demarrer(Banc())
        val vm = banc.vm
        assertEquals(EtapeParcours.Profil, vm.etat.value.etape)

        vm.changerPrenom("  Yassine ")
        assertFalse("sexe manquant", vm.etat.value.profilValide)
        vm.choisirSexe(Sexe.Homme)
        assertTrue(vm.etat.value.profilValide)
        vm.validerProfil()
        runCurrent()
        assertEquals(Profil("Yassine", Sexe.Homme), banc.profils.lire().moi)
        assertEquals(EtapeParcours.Espace, vm.etat.value.etape)

        vm.creerEspace()
        runCurrent()
        assertEquals(EtapeParcours.Invitation, vm.etat.value.etape)
        assertEquals("ABCD2345", vm.etat.value.code)
        assertEquals("Invitation", banc.profils.lire().parcours?.etape)

        // Myla rejoint : son profil arrive par Signal.
        banc.profils.recevoirProfil("f", Profil("Myla", Sexe.Femme))
        runCurrent()
        assertEquals("Myla", vm.etat.value.partenaire?.prenom)
        vm.continuerApresInvitation()
        runCurrent()
        assertEquals(EtapeParcours.Appairage, vm.etat.value.etape)

        vm.continuerApresAppairage()
        vm.notificationsTraitees()
        vm.sauvegardeTraitee()
        runCurrent()
        assertEquals(EtapeParcours.Fin, vm.etat.value.etape)
        vm.terminer(ouvrirCycle = false)
        advanceUntilIdle()
        assertTrue(banc.termine)
        assertTrue(vm.etat.value.termine)
        assertNull("parcours effacé", banc.profils.lire().parcours)
    }

    @Test
    fun `prenom vide ou trop long refuse (EF-ONB-02)`() = runTest(dispatcher) {
        val vm = demarrer(Banc()).vm
        vm.choisirSexe(Sexe.Femme)
        vm.changerPrenom("   ")
        assertFalse(vm.etat.value.profilValide)
        vm.validerProfil()
        runCurrent()
        assertEquals("Écris ton prénom", vm.etat.value.erreurPrenom)
        vm.changerPrenom("a".repeat(31))
        vm.validerProfil()
        runCurrent()
        assertEquals(EtapeParcours.Profil, vm.etat.value.etape)
    }

    @Test
    fun `rejoindre par QR code, code normalise (EF-ONB-04)`() = runTest(dispatcher) {
        val banc = demarrer(Banc(EtatProfils(moi = Profil("Myla", Sexe.Femme))))
        val vm = banc.vm
        assertEquals(EtapeParcours.Espace, vm.etat.value.etape)
        vm.ouvrirRejoindre()
        vm.codeLu("COCOONING:abcd2345")
        runCurrent()
        assertEquals(listOf("ABCD2345"), banc.messagerie.codesRejoints)
        assertEquals(EtapeParcours.Appairage, vm.etat.value.etape)
    }

    @Test
    fun `serveur injoignable, message clair et on reste sur l'ecran`()= runTest(dispatcher) {
        val banc = demarrer(Banc(EtatProfils(moi = Profil("Myla", Sexe.Femme))))
        banc.messagerie.refusRejoindre = ErreurReseau.HorsLigne(RuntimeException("coupé"))
        val vm = banc.vm
        vm.ouvrirRejoindre()
        vm.changerSaisieCode("abcd 2345")
        vm.rejoindre()
        runCurrent()
        assertEquals(EtapeParcours.Rejoindre, vm.etat.value.etape)
        assertTrue(vm.etat.value.erreur!!.contains("Connexion impossible"))
    }

    @Test
    fun `plus tard, l'appli s'utilise seule (choix de Yassine)`()= runTest(dispatcher) {
        val vm = demarrer(Banc(EtatProfils(moi = Profil("Myla", Sexe.Femme)))).vm
        vm.plusTard()
        runCurrent()
        assertEquals(EtapeParcours.Notifications, vm.etat.value.etape)
    }

    @Test
    fun `reprise a la meme etape apres fermeture`() = runTest(dispatcher) {
        val etat = EtatProfils(
            moi = Profil("Yassine", Sexe.Homme),
            parcours = fr.agdc.cocooning.core.profil.EtatParcours("Invitation", "ABCD2345", Long.MAX_VALUE),
        )
        val banc = demarrer(Banc(etat, EtatInscription.Inscrit))
        val vm = banc.vm
        assertEquals(EtapeParcours.Invitation, vm.etat.value.etape)
        assertEquals("ABCD2345", vm.etat.value.code)
        assertFalse(vm.etat.value.codeExpire)
        // L'arrivée du partenaire arrête l'attente.
        banc.profils.recevoirProfil("f", Profil("Myla", Sexe.Femme))
        advanceUntilIdle()
        assertEquals("Myla", vm.etat.value.partenaire?.prenom)
    }

    @Test
    fun `ancienne installation deja inscrite, profil puis suite sans espace`()= runTest(dispatcher) {
        val vm = demarrer(Banc(inscription = EtatInscription.Inscrit)).vm
        vm.changerPrenom("Myla")
        vm.choisirSexe(Sexe.Femme)
        vm.validerProfil()
        runCurrent()
        assertEquals(EtapeParcours.Notifications, vm.etat.value.etape)
    }

    @Test
    fun `code d'invitation lisible et QR reconnu`() {
        assertEquals("ABCD 2345", CodeInvitation.afficher("ABCD2345"))
        assertEquals("ABCD2345", CodeInvitation.depuisQr(CodeInvitation.pourQr("ABCD2345")))
        assertEquals("ABCD2345", CodeInvitation.normaliser("abcd-2345 "))
    }
}
