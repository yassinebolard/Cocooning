package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.core.chiffrement.MoteurSignal
import fr.agdc.cocooning.core.chiffrement.StockageSignalMemoire
import fr.agdc.cocooning.core.messagerie.donnees.CleCouple
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.ReglesMessages
import fr.agdc.cocooning.core.messagerie.domaine.StatutMessage
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepositoryLocal
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.messagerie.donnees.SourceMessagesMemoire
import fr.agdc.cocooning.core.messagerie.donnees.EvenementRecu
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deux téléphones complets (dépôt local, vrai libsignal, clé d'appareil, synchroniseur) qui
 * s'écrivent à travers un serveur en mémoire. Le serveur ne voit passer que des octets chiffrés.
 */
class SynchroniseurTest {

    private val serveur = FauxServeur()

    private inner class Telephone(val compte: MagasinCompte = MagasinCompteMemoire()) {
        val cle = CleAppareilMemoire()
        val moteur = MoteurSignal(StockageSignalMemoire())
        private var depotCree: MessagerieRepositoryLocal? = null
        val depot: MessagerieRepositoryLocal
            get() = depotCree ?: runBlocking {
                MessagerieRepositoryLocal(SourceMessagesMemoire(), IdMembre(compte.lire()!!.membre))
            }.also { depotCree = it }
        val clesRecues = mutableListOf<CleCouple>()
        val donneesRecues = mutableListOf<EvenementRecu>()
        val synchro = Synchroniseur(
            serveur, cle, compte, moteur, { depot },
            contexte = Dispatchers.Unconfined,
            surClesCouple = { cles, _ -> clesRecues += cles },
            surDonneesMembre = { donneesRecues += it },
        )

        suspend fun membre() = IdMembre(compte.lire()!!.membre)
        suspend fun appareil() = compte.lire()!!.appareil

        suspend fun ecrire(a: Telephone, texte: String, reponseA: Message? = null): Message =
            (depot.ecrire(synchro.conversation()!!, listOf(a.membre()), texte, reponseA?.id) as ResultatMessagerie.Fait).message

        suspend fun messages() = depot.conversation(synchro.conversation()!!).first()
    }

    private suspend fun couple(): Pair<Telephone, Telephone> {
        val yassine = Telephone()
        val alex = Telephone()
        val code = yassine.synchro.creerEspace().code
        alex.synchro.rejoindre(code)
        return yassine to alex
    }

    @Test
    fun `conversation chiffree de bout en bout avec accuses recu et lu`() = runBlocking {
        val (yassine, alex) = couple()
        assertEquals(yassine.synchro.conversation(), alex.synchro.conversation())
        assertEquals(100, serveur.preClesRestantes(alex.appareil()))

        val question = yassine.ecrire(alex, "Tu rentres à quelle heure ?")
        assertEquals(1, yassine.synchro.synchroniser().envoyes)
        assertEquals(99, serveur.preClesRestantes(alex.appareil()))
        assertEquals(EtatEnvoi.Envoye, yassine.messages().single().etatEnvoi)

        assertEquals(1, alex.synchro.synchroniser().recus)
        val recue = alex.messages().single()
        assertEquals(ContenuMessage.Texte("Tu rentres à quelle heure ?"), recue.contenu)
        assertEquals(yassine.membre(), recue.auteur)
        assertEquals(question.id, recue.id)

        // L'accusé « reçu » envoyé par Alex arrive chez Yassine.
        yassine.synchro.synchroniser()
        assertEquals(StatutMessage.Recu, ReglesMessages.statut(yassine.messages().single()))

        // Alex affiche la conversation : accusé « lu ».
        alex.synchro.accuserLecture(alex.messages())
        yassine.synchro.synchroniser()
        assertEquals(StatutMessage.Lu, ReglesMessages.statut(yassine.messages().single()))

        // Réponse citée, dans l'autre sens.
        alex.ecrire(yassine, "Vers 19 h", reponseA = recue)
        alex.synchro.synchroniser()
        yassine.synchro.synchroniser()
        val reponse = yassine.messages().single { !it.sortant }
        assertEquals(ContenuMessage.Texte("Vers 19 h"), reponse.contenu)
        assertEquals(question.id, reponse.reponseA)
        assertTrue("Plus rien en attente", serveur.enBoite(yassine.appareil()) == 0 && serveur.enBoite(alex.appareil()) <= 1)
    }

    @Test
    fun `profil et humeur envoyes par Signal dans les deux sens, hors de la conversation`() = runBlocking {
        val yassine = Telephone()
        val code = yassine.synchro.creerEspace().code
        assertNull("personne à qui l'envoyer", yassine.synchro.envoyerProfil("Yassine", ContenuClair.Sexe.Homme))
        assertTrue(yassine.synchro.appareilsDesAutres().isEmpty())

        val alex = Telephone()
        alex.synchro.rejoindre(code)
        assertEquals(setOf(alex.appareil()), yassine.synchro.appareilsDesAutres())
        assertEquals(setOf(alex.appareil()), yassine.synchro.envoyerProfil("Yassine", ContenuClair.Sexe.Homme))
        assertEquals(setOf(yassine.appareil()), alex.synchro.envoyerProfil("Alex", ContenuClair.Sexe.Femme))

        // Le mari envoie aussi ses besoins et son humeur (EF-NTF-08).
        assertNotNull(yassine.synchro.envoyerHumeur(ContenuClair.Humeur(listOf("humeur.fatigue", "besoin.calme"))))
        alex.synchro.synchroniser()
        yassine.synchro.synchroniser()

        val profilRecu = alex.donneesRecues.filterIsInstance<EvenementRecu.Profil>().single()
        assertEquals("Yassine", profilRecu.prenom)
        assertEquals(ContenuClair.Sexe.Homme, profilRecu.sexe)
        assertEquals(yassine.membre(), profilRecu.auteur)
        val humeur = alex.donneesRecues.filterIsInstance<EvenementRecu.Humeur>().single()
        assertEquals(listOf("humeur.fatigue", "besoin.calme"), humeur.puces)
        assertFalse(humeur.efface)
        assertEquals("Alex", yassine.donneesRecues.filterIsInstance<EvenementRecu.Profil>().single().prenom)
        assertTrue("rien dans la conversation", alex.messages().isEmpty() && yassine.messages().isEmpty())
    }

    @Test
    fun `cles de couple envoyees a l'autre membre par Signal, notes deposees chiffrees`() = runBlocking {
        val yassine = Telephone()
        val code = yassine.synchro.creerEspace().code
        val cle = CleCouple("0a1b", ByteArray(32) { it.toByte() })
        assertFalse("personne à qui l'envoyer", yassine.synchro.envoyerClesCouple(listOf(cle)))

        val alex = Telephone()
        alex.synchro.rejoindre(code)
        assertTrue(yassine.synchro.envoyerClesCouple(listOf(cle)))
        alex.synchro.synchroniser()
        assertEquals(listOf(cle), alex.clesRecues)
        assertTrue("rien dans la conversation", alex.messages().isEmpty())

        val depot = yassine.synchro.deposerNote("note-1", 0, byteArrayOf(1, 2, 3))
        assertEquals(depot.seq, alex.synchro.releverNotes(0).notes.single().seq)
        val refus = assertThrows(ErreurReseau.Http::class.java) { runBlocking { alex.synchro.deposerNote("note-1", 0, byteArrayOf(4)) } }
        assertEquals("version_depassee", refus.erreur?.code)
        assertEquals(depot.seq, refus.erreur?.note?.seq)
    }

    @Test
    fun `reaction a mon message remontee pour la notification, pas celle a son propre message`() = runBlocking {
        val (yassine, alex) = couple()
        val question = yassine.ecrire(alex, "On commande des sushis ?")
        yassine.synchro.synchroniser()
        alex.synchro.synchroniser()
        val reponse = alex.ecrire(yassine, "Oui !")
        alex.depot.reagir(question.id, "🍣")
        alex.synchro.synchroniser()

        val rapport = yassine.synchro.synchroniser()
        val reaction = rapport.reactions.single()
        assertEquals(alex.membre(), reaction.membre)
        assertEquals("🍣", reaction.emoji)
        assertEquals(question.id, reaction.message.id)

        // Yassine réagit au message de Alex : rien à notifier chez lui, une réaction chez elle.
        yassine.depot.reagir(reponse.id, "❤️")
        assertTrue(yassine.synchro.synchroniser().reactions.isEmpty())
        assertEquals("❤️", alex.synchro.synchroniser().reactions.single().emoji)

        // Réaction retirée : elle remonte sans emoji, pour effacer la notification.
        alex.depot.reagir(question.id, null)
        alex.synchro.synchroniser()
        assertNull(yassine.synchro.synchroniser().reactions.single().emoji)
    }

    @Test
    fun `hors ligne, le message attend puis part une seule fois`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.ecrire(alex, "Écrit dans le métro")
        serveur.horsLigne = true
        assertThrows(ErreurReseau.HorsLigne::class.java) { runBlocking { yassine.synchro.synchroniser() } }
        assertEquals(EtatEnvoi.EnAttente, yassine.messages().single().etatEnvoi)

        serveur.horsLigne = false
        assertEquals(1, yassine.synchro.synchroniser().envoyes)
        assertEquals(0, yassine.synchro.synchroniser().envoyes)
        assertEquals(1, alex.synchro.synchroniser().recus)
        assertEquals(1, alex.messages().size)
    }

    @Test
    fun `jeton perdu par le serveur, nouvelle authentification sans rien demander`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.ecrire(alex, "Coucou")
        serveur.oublierJetons()
        assertEquals(1, yassine.synchro.synchroniser().envoyes)
    }

    @Test
    fun `nouveau telephone de Alex restaure depuis la sauvegarde`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.ecrire(alex, "Avant")
        yassine.synchro.synchroniser()
        alex.synchro.synchroniser()
        val ancienAppareil = alex.appareil()

        // La sauvegarde rapporte le compte et son secret, mais ni la clé d'appareil ni les clés Signal.
        val restaure = Telephone(MagasinCompteMemoire(alex.compte.lire()))
        assertTrue(restaure.synchro.doitReprendre())
        restaure.synchro.reprendreApresRestauration()
        assertTrue(restaure.appareil() != ancienAppareil)
        assertTrue(!restaure.synchro.doitReprendre())

        yassine.ecrire(restaure, "Après")
        val rapport = yassine.synchro.synchroniser()
        assertEquals(1, rapport.envoyes)
        assertEquals(setOf(restaure.membre()), rapport.identitesChangees)

        restaure.synchro.synchroniser()
        assertEquals(ContenuMessage.Texte("Après"), restaure.messages().single().contenu)

        // L'ancien secret ne sert plus : un vol de l'ancienne sauvegarde ne permet pas de reprendre le compte.
        val voleur = Telephone(MagasinCompteMemoire(alex.compte.lire()))
        val refus = assertThrows(ErreurReseau.Http::class.java) { runBlocking { voleur.synchro.reprendreApresRestauration() } }
        assertEquals(403, refus.statut)
    }

    @Test
    fun `meme code de securite sur les deux telephones, avant tout message`() = runBlocking {
        val yassine = Telephone()
        val code = yassine.synchro.creerEspace().code
        assertNull("Personne n'a encore rejoint", yassine.synchro.codeSecurite())
        val alex = Telephone()
        alex.synchro.rejoindre(code)

        val chezYassine = yassine.synchro.codeSecurite()!!
        val chezAlex = alex.synchro.codeSecurite()!!
        assertEquals(alex.membre(), chezYassine.membre)
        assertEquals(yassine.membre(), chezAlex.membre)
        assertEquals(12, chezYassine.groupes.size)
        assertTrue(chezYassine.groupes.all { it.length == 5 && it.all(Char::isDigit) })
        assertEquals(chezYassine.chiffres, chezAlex.chiffres)
        assertEquals(VerificationCode.NonVerifie, chezYassine.verification)

        // Le paquet de clés lu pour le code a ouvert la session : le premier message s'en sert.
        yassine.ecrire(alex, "Coucou")
        assertEquals(1, yassine.synchro.synchroniser().envoyes)
        assertEquals(1, alex.synchro.synchroniser().recus)

        yassine.synchro.confirmerCode(alex.membre())
        assertEquals(VerificationCode.Verifie, yassine.synchro.codeSecurite()!!.verification)

        // Hors ligne, le code vient de la clé déjà retenue.
        serveur.horsLigne = true
        val horsLigne = yassine.synchro.codeSecurite()!!
        assertTrue(horsLigne.horsLigne)
        assertEquals(chezYassine.chiffres, horsLigne.chiffres)
    }

    @Test
    fun `nouveau telephone, nouveau code a comparer meme s'il etait verifie`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.ecrire(alex, "Avant")
        yassine.synchro.synchroniser()
        alex.synchro.synchroniser()
        val ancienCode = yassine.synchro.codeSecurite()!!.chiffres
        yassine.synchro.confirmerCode(alex.membre())

        val restaure = Telephone(MagasinCompteMemoire(alex.compte.lire()))
        restaure.synchro.reprendreApresRestauration()
        yassine.ecrire(restaure, "Après")
        yassine.synchro.synchroniser()

        assertEquals(setOf(alex.membre()), yassine.synchro.codesChanges())
        val nouveau = yassine.synchro.codeSecurite()!!
        assertEquals(VerificationCode.Change, nouveau.verification)
        assertTrue(nouveau.chiffres != ancienCode)
        assertEquals(nouveau.chiffres, restaure.synchro.codeSecurite()!!.chiffres)

        yassine.synchro.ignorerChangement(alex.membre())
        assertEquals(emptySet<IdMembre>(), yassine.synchro.codesChanges())
        assertEquals(VerificationCode.NonVerifie, yassine.synchro.codeSecurite()!!.verification)
    }

    @Test
    fun `code d'invitation faux refuse`() = runBlocking {
        Telephone().synchro.creerEspace()
        val erreur = assertThrows(ErreurReseau.Http::class.java) { runBlocking { Telephone().synchro.rejoindre("FAUX") } }
        assertEquals(404, erreur.statut)
    }
}
