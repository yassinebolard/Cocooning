package fr.agdc.cocooning.feature.messages

import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepositoryLocal
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.messagerie.donnees.SourceMessagesMemoire
import fr.agdc.cocooning.core.reseau.CodeSecuritePartenaire
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.VerificationCode
import fr.agdc.cocooning.core.reseau.EtatInscription
import fr.agdc.cocooning.core.reseau.RapportSynchro
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import fr.agdc.cocooning.protocole.api.ErreurApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun avant() = Dispatchers.setMain(dispatcher)

    @After
    fun apres() = Dispatchers.resetMain()

    private class FauxService(var etatInitial: EtatInscription = EtatInscription.Inscrit) : ServiceMessagerie {
        val moi = IdMembre("moi")
        val elle = IdMembre("elle")
        val conversation = IdConversation("couple")
        val depot = MessagerieRepositoryLocal(SourceMessagesMemoire(), moi)
        var synchros = 0
        var horsLigne = false
        var erreurInscription: Exception? = null
        val accuses = mutableListOf<List<IdMessage>>()

        override suspend fun etat() = etatInitial
        override suspend fun creerEspace(): Pair<String, Long> {
            erreurInscription?.let { throw it }
            etatInitial = EtatInscription.Inscrit
            return "ABCD2345" to 0
        }
        override suspend fun rejoindre(code: String) {
            erreurInscription?.let { throw it }
        }
        override suspend fun reprendre() = Unit
        override suspend fun moi() = moi
        override fun conversation(): Flow<List<Message>> = depot.conversation(conversation)
        override suspend fun ecrire(texte: String, reponseA: IdMessage?) = depot.ecrire(conversation, listOf(elle), texte, reponseA)
        override suspend fun reessayer(id: IdMessage) = depot.reessayer(id)
        override suspend fun envoyerMedia(piece: fr.agdc.cocooning.core.messagerie.domaine.PieceJointe, reponseA: IdMessage?) =
            depot.ecrireMedia(conversation, listOf(elle), piece, reponseA)
        override suspend fun telechargerMedias() = Unit
        override suspend fun supprimerPourMoi(id: IdMessage) = depot.supprimerPourMoi(id)
        override suspend fun supprimerPourTous(id: IdMessage) = depot.supprimerPourTous(id)
        override suspend fun reagir(id: IdMessage, emoji: String?) = depot.reagir(id, emoji)
        override suspend fun modifier(id: IdMessage, texte: String) = depot.modifier(id, texte)
        override suspend fun synchroniser(): RapportSynchro {
            synchros++
            if (horsLigne) throw ErreurReseau.HorsLigne(IOException())
            depot.aEnvoyer().forEach { depot.marquerEnvoye(it.id) }
            return RapportSynchro()
        }
        override suspend fun accuserLecture(messages: List<Message>) {
            accuses += messages.map { it.id }
        }
        override fun nonLus(): Flow<Int> = depot.nonLus(conversation)
        override suspend fun marquerLus(messages: List<Message>) {
            depot.marquerLus(messages.map { it.id })
        }
        var verification = VerificationCode.NonVerifie
        var chiffres: String? = "12345 67890 12345 67890 12345 67890 12345 67890 12345 67890 12345 67890"
        var partenaireInscrit = true
        override suspend fun codeSecurite() =
            if (partenaireInscrit) CodeSecuritePartenaire(elle, chiffres, verification) else null
        override suspend fun confirmerCode(membre: IdMembre) {
            verification = VerificationCode.Verifie
        }
        override suspend fun ignorerChangements() {
            if (verification == VerificationCode.Change) verification = VerificationCode.NonVerifie
        }
        override suspend fun codeAChange() = verification == VerificationCode.Change
    }

    private fun TestScope.vm(service: ServiceMessagerie) = MessagesViewModel(service, intervalleSynchro = 1_000).also { runCurrent() }

    @Test
    fun `non inscrit, creation de l'espace puis code affiche`() = runTest(dispatcher) {
        val service = FauxService(EtatInscription.NonInscrit)
        val vm = vm(service)
        assertEquals(MessagesUiState.Inscription(), vm.etat.value)
        vm.creerEspace()
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("ABCD2345", etat.invitation)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `code invalide, message clair`() = runTest(dispatcher) {
        val service = FauxService(EtatInscription.NonInscrit)
        service.erreurInscription = ErreurReseau.Http(404, ErreurApi("invitation_invalide", ""))
        val vm = vm(service)
        vm.rejoindre("FAUXCODE")
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Inscription
        assertTrue(etat.erreur!!.contains("inconnu"))
        vm.rejoindre("  ")
        assertTrue((vm.etat.value as MessagesUiState.Inscription).erreur!!.contains("Saisis"))
    }

    @Test
    fun `envoyer vide la saisie, enregistre et synchronise`() = runTest(dispatcher) {
        val service = FauxService()
        val vm = vm(service)
        vm.modifierSaisie("Bonsoir")
        vm.envoyer()
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("", etat.saisie)
        assertEquals(ContenuMessage.Texte("Bonsoir"), etat.messages.single().contenu)
        assertTrue(service.synchros >= 2)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `hors ligne signale, puis efface au retour du reseau`() = runTest(dispatcher) {
        val service = FauxService()
        service.horsLigne = true
        val vm = vm(service)
        assertTrue((vm.etat.value as MessagesUiState.Conversation).horsLigne)
        service.horsLigne = false
        advanceTimeBy(1_001)
        runCurrent()
        assertTrue(!(vm.etat.value as MessagesUiState.Conversation).horsLigne)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `accuse lu une seule fois par message affiche`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("e1"), service.conversation, service.elle, "Coucou", null, Instant.EPOCH))
        val vm = vm(service)
        val messages = (vm.etat.value as MessagesUiState.Conversation).messages
        vm.messagesAffiches(messages)
        vm.messagesAffiches(messages)
        runCurrent()
        assertEquals(listOf(listOf(IdMessage("e1"))), service.accuses)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `un texte refuse est rendu a la saisie`() = runTest(dispatcher) {
        val service = object : ServiceMessagerie by FauxService() {
            override suspend fun ecrire(texte: String, reponseA: IdMessage?) =
                ResultatMessagerie.Refuse(fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie.AucunDestinataire)
        }
        val vm = vm(service)
        vm.modifierSaisie("Perdu ?")
        vm.envoyer()
        runCurrent()
        assertEquals("Perdu ?", (vm.etat.value as MessagesUiState.Conversation).saisie)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `les messages affiches sortent des non lus, le repere reste pour l'ouverture`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("e1"), service.conversation, service.elle, "Coucou", null, Instant.EPOCH))
        service.depot.recevoir(MessageEntrant(IdMessage("e2"), service.conversation, service.elle, "Tu es là ?", null, Instant.EPOCH.plusSeconds(5)))
        assertEquals(2, service.nonLus().first())
        val vm = vm(service)
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals(IdMessage("e1"), etat.debutNonLus)
        assertEquals(2, etat.nombreNonLus)

        vm.messagesAffiches(etat.messages)
        runCurrent()
        assertEquals(0, service.nonLus().first())
        // Les messages ont changé (lus), le repère ne bouge pas pendant cette ouverture.
        val apres = vm.etat.value as MessagesUiState.Conversation
        assertEquals(IdMessage("e1"), apres.debutNonLus)
        assertTrue(apres.messages.all { it.luLe != null })
        vm.viewModelScope_annuler()
    }

    @Test
    fun `l'alerte nouveau telephone vient du compte et se met de cote`() = runTest(dispatcher) {
        val service = FauxService()
        service.verification = VerificationCode.Change
        val vm = vm(service)
        assertTrue((vm.etat.value as MessagesUiState.Conversation).telephoneChange)
        vm.ignorerChangementTelephone()
        runCurrent()
        assertEquals(VerificationCode.NonVerifie, service.verification)
        advanceTimeBy(1_001)
        runCurrent()
        assertTrue(!(vm.etat.value as MessagesUiState.Conversation).telephoneChange)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `code de securite compare puis confirme`() = runTest(dispatcher) {
        val service = FauxService()
        service.verification = VerificationCode.Change
        val vm = CodeSecuriteViewModel(service).also { runCurrent() }
        val code = vm.etat.value as CodeSecuriteUiState.Code
        assertEquals(12, code.groupes.size)
        assertEquals(VerificationCode.Change, code.verification)

        vm.signalerDifference()
        assertTrue((vm.etat.value as CodeSecuriteUiState.Code).differents)
        vm.confirmer()
        runCurrent()
        val confirme = vm.etat.value as CodeSecuriteUiState.Code
        assertEquals(VerificationCode.Verifie, confirme.verification)
        assertTrue(!confirme.differents)
        assertTrue(!service.codeAChange())
    }

    @Test
    fun `code de securite sans partenaire ou sans cle`() = runTest(dispatcher) {
        val service = FauxService()
        service.partenaireInscrit = false
        assertEquals(CodeSecuriteUiState.SansPartenaire, CodeSecuriteViewModel(service).also { runCurrent() }.etat.value)
        service.partenaireInscrit = true
        service.chiffres = null
        assertEquals(CodeSecuriteUiState.Indisponible, CodeSecuriteViewModel(service).also { runCurrent() }.etat.value)
    }

    private class FausseEcriture : fr.agdc.cocooning.core.reseau.EcritureConversation {
        override val partenaireEcrit = kotlinx.coroutines.flow.MutableStateFlow(false)
        val saisies = mutableListOf<String>()
        var arrets = 0
        override fun saisieModifiee(texte: String) {
            saisies += texte
        }
        override fun arret() {
            arrets++
        }
    }

    @Test
    fun `en train d'ecrire, frappe signalee, arret a l'envoi, partenaire affiche`() = runTest(dispatcher) {
        val ecriture = FausseEcriture()
        val vm = MessagesViewModel(FauxService(), intervalleSynchro = 1_000, ecriture = ecriture).also { runCurrent() }
        vm.modifierSaisie("Bon")
        assertEquals(listOf("Bon"), ecriture.saisies)
        vm.envoyer()
        assertEquals(1, ecriture.arrets)
        ecriture.partenaireEcrit.value = true
        runCurrent()
        assertTrue((vm.etat.value as MessagesUiState.Conversation).partenaireEcrit)
        ecriture.partenaireEcrit.value = false
        runCurrent()
        assertTrue(!(vm.etat.value as MessagesUiState.Conversation).partenaireEcrit)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `supprimer pour moi puis pour nous deux`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r"), service.conversation, service.elle, "Bonjour", null, Instant.EPOCH))
        val vm = vm(service)
        vm.modifierSaisie("Coucou")
        vm.envoyer()
        runCurrent()
        val messages = (vm.etat.value as MessagesUiState.Conversation).messages
        assertEquals(2, messages.size)

        vm.supprimerPourMoi(messages.first { !it.sortant })
        runCurrent()
        assertEquals(1, (vm.etat.value as MessagesUiState.Conversation).messages.size)

        vm.supprimerPourTous(messages.first { it.sortant })
        runCurrent()
        val reste = (vm.etat.value as MessagesUiState.Conversation).messages.single()
        assertTrue(reste.supprimePourTous)
        assertEquals(1, service.depot.operationsAEnvoyer().size)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `recherche dans l'historique, a jour quand un message arrive`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r1"), service.conversation, service.elle, "On fait des crêpes ?", null, Instant.EPOCH))
        val vm = vm(service)
        vm.ouvrirRecherche()
        vm.chercherMessages("crepe")
        assertEquals(listOf("r1"), (vm.etat.value as MessagesUiState.Conversation).recherche!!.resultats.map { it.id.valeur })
        service.depot.recevoir(
            MessageEntrant(IdMessage("r2"), service.conversation, service.elle, "Crêpes ce soir", null, Instant.EPOCH.plusSeconds(60)),
        )
        runCurrent()
        assertEquals(listOf("r2", "r1"), (vm.etat.value as MessagesUiState.Conversation).recherche!!.resultats.map { it.id.valeur })
        vm.fermerRecherche()
        assertEquals(null, (vm.etat.value as MessagesUiState.Conversation).recherche)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `extrait avec le mot en gras`() {
        val extrait = extraitSurligne("Tu as pensé au pain ?", "pense")
        assertEquals("Tu as pensé au pain ?", extrait.text)
        assertEquals(1, extrait.spanStyles.size)
        assertEquals(6, extrait.spanStyles.single().start)
        assertEquals(11, extrait.spanStyles.single().end)
    }

    @Test
    fun `repondre en citant puis reagir`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r"), service.conversation, service.elle, "On sort ?", null, Instant.EPOCH))
        val vm = vm(service)
        val recu = (vm.etat.value as MessagesUiState.Conversation).messages.single()
        assertEquals(service.moi, (vm.etat.value as MessagesUiState.Conversation).moi)

        vm.citer(recu)
        assertEquals(recu.id, (vm.etat.value as MessagesUiState.Conversation).repondreA?.id)
        vm.modifierSaisie("Oui !")
        vm.envoyer()
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals(null, etat.repondreA)
        assertEquals(recu.id, etat.messages.single { it.sortant }.reponseA)

        vm.reagir(recu, "❤️")
        runCurrent()
        val avecReaction = (vm.etat.value as MessagesUiState.Conversation).messages.single { it.id == recu.id }
        assertEquals("❤️", avecReaction.reactions.single { it.membre == service.moi }.emoji)
        vm.reagir(recu, null)
        runCurrent()
        assertTrue((vm.etat.value as MessagesUiState.Conversation).messages.single { it.id == recu.id }.reactions.isEmpty())
        vm.viewModelScope_annuler()
    }

    @Test
    fun `la citation tombe si le message cite est supprime`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r"), service.conversation, service.elle, "On sort ?", null, Instant.EPOCH))
        val vm = vm(service)
        val recu = (vm.etat.value as MessagesUiState.Conversation).messages.single()
        vm.citer(recu)
        service.depot.recevoirSuppression(recu.id, service.elle)
        runCurrent()
        assertEquals(null, (vm.etat.value as MessagesUiState.Conversation).repondreA)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `double tap pose la reaction rapide puis la retire`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r"), service.conversation, service.elle, "Bonne nuit", null, Instant.EPOCH))
        val vm = vm(service)
        fun recu() = (vm.etat.value as MessagesUiState.Conversation).messages.single()
        vm.reactionRapide(recu(), "👍")
        runCurrent()
        assertEquals(listOf("👍"), recu().reactions.map { it.emoji })
        vm.reactionRapide(recu(), "👍")
        runCurrent()
        assertTrue(recu().reactions.isEmpty())
        vm.viewModelScope_annuler()
    }

    @Test
    fun `modifier un message met son texte dans la saisie, l'annuler rend le brouillon`() = runTest(dispatcher) {
        val service = FauxService()
        val vm = vm(service)
        vm.modifierSaisie("Rendez-vous à 20 h")
        vm.envoyer()
        runCurrent()
        vm.modifierSaisie("brouillon en cours")
        val mien = (vm.etat.value as MessagesUiState.Conversation).messages.single()

        vm.commencerModification(mien)
        var etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("Rendez-vous à 20 h", etat.saisie)
        assertEquals(mien.id, etat.enModification?.id)
        vm.annulerModification()
        etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("brouillon en cours", etat.saisie)
        assertEquals(null, etat.enModification)

        vm.commencerModification(mien)
        vm.modifierSaisie("Rendez-vous à 21 h")
        vm.envoyer()
        runCurrent()
        etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("brouillon en cours", etat.saisie)
        val apres = etat.messages.single()
        assertEquals(ContenuMessage.Texte("Rendez-vous à 21 h"), apres.contenu)
        assertTrue(apres.modifieLe != null)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `le message d'un autre ne se modifie pas`() = runTest(dispatcher) {
        val service = FauxService()
        service.depot.recevoir(MessageEntrant(IdMessage("r"), service.conversation, service.elle, "Coucou", null, Instant.now()))
        val vm = vm(service)
        vm.commencerModification((vm.etat.value as MessagesUiState.Conversation).messages.single())
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals(null, etat.enModification)
        assertEquals("", etat.saisie)
        vm.viewModelScope_annuler()
    }

    @Test
    fun `qui a reagi, moi d abord sous le nom Toi puis le prenom du partenaire`() {
        val reactions = listOf(
            fr.agdc.cocooning.core.messagerie.domaine.Reaction(IdMembre("elle"), "😂"),
            fr.agdc.cocooning.core.messagerie.domaine.Reaction(IdMembre("moi"), "❤️"),
        )
        val membres = mapOf("elle" to ApparenceMembre("Myla", 0xFF6B4FBB))
        val lignes = auteursReactions(reactions, IdMembre("moi"), membres, "ton partenaire")
        assertEquals(listOf("Toi" to "❤️", "Myla" to "😂"), lignes.map { it.nom to it.reaction.emoji })
        assertTrue(lignes.first().moi)
        // Prénom pas encore reçu : celui connu de l'écran.
        assertEquals("ton partenaire", auteursReactions(reactions.take(1), IdMembre("moi"), emptyMap(), "ton partenaire").single().nom)
    }

    @Test
    fun `resume d'un message cite`() {
        assertEquals("Message indisponible", resumeContenu(null))
    }

    @Test
    fun `libelle d'ecriture court`() {
        assertEquals("Marie écrit…", texteEcriture("Marie"))
    }

    /** Service qui fournit le GIF demandé, et dont l'envoi d'un média peut planter. */
    private fun serviceMedia(envoiPlante: Boolean = false): ServiceMessagerie {
        val base = FauxService()
        return object : ServiceMessagerie by base {
            override suspend fun fichierGif(url: String) = byteArrayOf(1, 2, 3)
            override suspend fun envoyerMedia(piece: fr.agdc.cocooning.core.messagerie.domaine.PieceJointe, reponseA: IdMessage?): ResultatMessagerie =
                if (envoiPlante) throw IllegalStateException("base fermée") else base.envoyerMedia(piece, reponseA)
        }
    }

    private val gif = fr.agdc.cocooning.protocole.api.GifApi("1", "a", "u", 10, 10, 3)

    @Test
    fun `video non convertie, message clair et rien d'envoye`() = runTest(dispatcher) {
        val vm = MessagesViewModel(
            serviceMedia(),
            intervalleSynchro = 1_000,
            preparerGif = { fr.agdc.cocooning.core.medias.MediaPrepare.Echec(fr.agdc.cocooning.core.medias.ConversionVideoImpossible(null)) },
        ).also { runCurrent() }
        vm.choisirGif(gif)
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals(MessagesViewModel.TEXTE_VIDEO_NON_CONVERTIE, etat.erreurEnvoi)
        assertEquals(0, etat.preparations)
        assertTrue(etat.messages.isEmpty())
        vm.viewModelScope_annuler()
    }

    @Test
    fun `un envoi de media qui plante ne fait pas planter l'appli`() = runTest(dispatcher) {
        val piece = fr.agdc.cocooning.core.messagerie.domaine.PieceJointe(
            type = fr.agdc.cocooning.core.messagerie.domaine.TypeMedia.Video,
            mime = "video/mp4",
            taille = 3,
            cle = ByteArray(32),
            empreinte = ByteArray(32),
            fichier = "f",
            etat = fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe.ATeleverser,
        )
        val vm = MessagesViewModel(
            serviceMedia(envoiPlante = true),
            intervalleSynchro = 1_000,
            preparerGif = { fr.agdc.cocooning.core.medias.MediaPrepare.Pret(piece) },
        ).also { runCurrent() }
        vm.choisirGif(gif)
        runCurrent()
        val etat = vm.etat.value as MessagesUiState.Conversation
        assertEquals("Ce média n'a pas pu être enregistré.", etat.erreurEnvoi)
        assertEquals(0, etat.preparations)
        vm.viewModelScope_annuler()
    }

    /** La boucle de synchronisation tourne sans fin : on la coupe avant la fin du test. */
    @Suppress("RestrictedApi")
    private fun MessagesViewModel.viewModelScope_annuler() {
        androidx.lifecycle.ViewModelStore().apply { put("vm", this@viewModelScope_annuler) }.clear()
    }
}

class TexteTropGrosTest {
    @org.junit.Test
    fun `chaque type a sa limite expliquee`() {
        fr.agdc.cocooning.core.messagerie.domaine.TypeMedia.entries.forEach {
            org.junit.Assert.assertTrue(MessagesViewModel.texteTropGros(it).contains("au plus"))
        }
    }
}

class RetourCaptureTest {
    @org.junit.Test
    fun `retour de l'appareil photo`() {
        // Validé par l'appareil photo : envoyé.
        org.junit.Assert.assertEquals(RetourCapture.Envoyer, retourCapture(valide = true, taille = 1_000, lisible = true))
        // Annulé avant de filmer : rien.
        org.junit.Assert.assertEquals(RetourCapture.Effacer, retourCapture(valide = false, taille = 0, lisible = false))
        org.junit.Assert.assertEquals(RetourCapture.Effacer, retourCapture(valide = true, taille = 0, lisible = false))
        // Appareil photo de l'émulateur planté après avoir fini d'écrire la vidéo : on demande.
        org.junit.Assert.assertEquals(RetourCapture.Proposer, retourCapture(valide = false, taille = 3_227_888, lisible = true))
        // Fichier entamé mais illisible : effacé.
        org.junit.Assert.assertEquals(RetourCapture.Effacer, retourCapture(valide = false, taille = 500, lisible = false))
    }
}
