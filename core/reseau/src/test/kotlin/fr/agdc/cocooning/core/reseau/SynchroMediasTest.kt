package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.core.chiffrement.MoteurSignal
import fr.agdc.cocooning.core.chiffrement.StockageSignalMemoire
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatEnvoi
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepositoryLocal
import fr.agdc.cocooning.core.messagerie.donnees.ResultatMessagerie
import fr.agdc.cocooning.core.messagerie.donnees.SourceMessagesMemoire
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.random.Random

/** Photo envoyée par morceaux chiffrés, reprise après coupure, falsification et purge. */
class SynchroMediasTest {
    private val serveur = FauxServeur().apply { tailleMorceau = 10_000 }

    private inner class Telephone {
        val compte = MagasinCompteMemoire()
        val dossier: File = Files.createTempDirectory("medias").toFile().apply { deleteOnExit() }
        private var depotCree: MessagerieRepositoryLocal? = null
        val depot: MessagerieRepositoryLocal
            get() = depotCree ?: runBlocking { MessagerieRepositoryLocal(SourceMessagesMemoire(), IdMembre(compte.lire()!!.membre)) }
                .also { depotCree = it }
        val synchro = Synchroniseur(
            serveur, CleAppareilMemoire(), compte, MoteurSignal(StockageSignalMemoire()), { depot },
            contexte = Dispatchers.Unconfined,
            dossierMedias = dossier,
        )

        suspend fun membre() = IdMembre(compte.lire()!!.membre)
        suspend fun messages() = depot.conversation(synchro.conversation()!!).first()

        /** Chiffre [clair] dans le dossier des médias, comme le fait la préparation dans l'appli. */
        suspend fun envoyerPhoto(a: Telephone, clair: ByteArray): Message {
            val cle = ChiffreurMedia.nouvelleCle()
            val nom = UUID.randomUUID().toString()
            val resultat = File(dossier, nom).outputStream().use { ChiffreurMedia.chiffrer(clair.inputStream(), it, cle) }
            val piece = PieceJointe(
                TypeMedia.Image, "image/webp", resultat.taille, cle, resultat.empreinte, nom, EtatPieceJointe.ATeleverser,
                largeur = 800, hauteur = 600, vignette = byteArrayOf(1, 2),
            )
            return (depot.ecrireMedia(synchro.conversation()!!, listOf(a.membre()), piece) as ResultatMessagerie.Fait).message
        }

        fun lire(piece: PieceJointe): ByteArray = ByteArrayOutputStream().also { sortie ->
            File(dossier, piece.fichier).inputStream().use { ChiffreurMedia.dechiffrer(it, sortie, piece.cle) }
        }.toByteArray()
    }

    private suspend fun couple(): Pair<Telephone, Telephone> {
        val yassine = Telephone()
        val alex = Telephone()
        alex.synchro.rejoindre(yassine.synchro.creerEspace().code)
        return yassine to alex
    }

    private fun Message.piece() = (contenu as ContenuMessage.Media).piece

    @Test
    fun `photo envoyee, reprise apres coupure, recue et dechiffree`() = runBlocking {
        val (yassine, alex) = couple()
        val photo = Random(1).nextBytes(45_000)
        yassine.envoyerPhoto(alex, photo)

        // Coupure au troisième morceau : rien n'est perdu, le message reste en attente.
        serveur.coupureAuMorceau = 2
        assertEquals(0, yassine.synchro.synchroniser().envoyes)
        val enCours = yassine.messages().single()
        assertEquals(EtatEnvoi.EnAttente, enCours.etatEnvoi)
        assertEquals(2, serveur.morceauxEnvoyes)

        // Reprise : seuls les morceaux manquants repartent.
        assertEquals(1, yassine.synchro.synchroniser().envoyes)
        assertEquals(5, serveur.morceauxEnvoyes)
        assertEquals(EtatPieceJointe.Prete, yassine.messages().single().piece().etat)

        assertEquals(1, alex.synchro.synchroniser().recus)
        val recue = alex.messages().single().piece()
        assertEquals(EtatPieceJointe.Prete, recue.etat)
        assertEquals(800, recue.largeur)
        assertArrayEquals(photo, alex.lire(recue))
        assertTrue("purge du serveur autorisée", recue.idServeur in serveur.mediasRecus)
    }

    @Test
    fun `media falsifie sur le serveur refuse`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.envoyerPhoto(alex, Random(2).nextBytes(5_000))
        yassine.synchro.synchroniser()
        serveur.falsifierMedia()
        alex.synchro.synchroniser()
        val recue = alex.messages().single().piece()
        assertEquals(EtatPieceJointe.Indisponible, recue.etat)
        assertTrue(alex.dossier.listFiles().isNullOrEmpty())
    }

    @Test
    fun `media purge du serveur indisponible, sans bloquer les textes`() = runBlocking {
        val (yassine, alex) = couple()
        yassine.envoyerPhoto(alex, Random(3).nextBytes(5_000))
        yassine.synchro.synchroniser()
        serveur.purgerMedias()
        alex.synchro.synchroniser()
        assertEquals(EtatPieceJointe.Indisponible, alex.messages().single().piece().etat)
    }

    @Test
    fun `fichier local disparu met le message en echec`() = runBlocking {
        val (yassine, alex) = couple()
        val message = yassine.envoyerPhoto(alex, Random(4).nextBytes(100))
        File(yassine.dossier, message.piece().fichier).delete()
        yassine.synchro.synchroniser()
        assertEquals(EtatEnvoi.Echec, yassine.messages().single().etatEnvoi)
    }
}
