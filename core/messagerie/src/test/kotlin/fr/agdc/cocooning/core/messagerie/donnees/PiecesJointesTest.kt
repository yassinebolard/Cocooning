package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.ErreurMessagerie
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class PiecesJointesTest {
    private val yassine = IdMembre("yassine")
    private val myla = IdMembre("myla")
    private val couple = IdConversation("couple")
    private val t0: Instant = Instant.parse("2026-11-30T19:00:00Z")
    private val source = SourceMessagesMemoire()
    private var compteur = 0
    private val depot = MessagerieRepositoryLocal(source, yassine, Clock.fixed(t0, ZoneOffset.UTC), { IdMessage("m${++compteur}") })

    private fun piece(type: TypeMedia = TypeMedia.Vocal, taille: Long = 40_000, dureeMs: Long = 5_000) = PieceJointe(
        type = type,
        mime = "audio/ogg",
        taille = taille,
        cle = ByteArray(32) { 1 },
        empreinte = ByteArray(32) { 2 },
        fichier = "f1",
        etat = EtatPieceJointe.ATeleverser,
        dureeMs = dureeMs,
        vignette = byteArrayOf(9),
    )

    @Test
    fun `un vocal ecrit attend d'etre depose puis s'encode avec l'identifiant serveur`() = runTest {
        val message = (depot.ecrireMedia(couple, listOf(myla), piece()) as ResultatMessagerie.Fait).message
        assertEquals(listOf(message.id), depot.piecesDansEtat(EtatPieceJointe.ATeleverser).map { it.id })
        depot.modifierPiece(message.id, EtatPieceJointe.Prete, "blob-1")
        val depose = depot.aEnvoyer().single()
        assertEquals("blob-1", (depose.contenu as ContenuMessage.Media).piece.idServeur)

        // L'autre téléphone lit le même contenu : pièce à télécharger, nom local neuf.
        val evenement = FormatMessages.lire(FormatMessages.sortant(depose), yassine) as EvenementRecu.NouveauMessage
        val recue = evenement.message.piece!!
        assertEquals(EtatPieceJointe.ATelecharger, recue.etat)
        assertEquals("blob-1", recue.idServeur)
        assertNotEquals("f1", recue.fichier)
        assertArrayEquals(ByteArray(32) { 1 }, recue.cle)
        assertEquals(5_000L, recue.dureeMs)
        assertEquals(setOf("f1"), depot.fichiersUtilises())
    }

    @Test
    fun `un media trop gros est refuse a l'envoi comme a la reception`() = runTest {
        val gros = piece(TypeMedia.Image, taille = 30_000_000)
        assertEquals(
            ResultatMessagerie.Refuse(ErreurMessagerie.MediaTropGros),
            depot.ecrireMedia(couple, listOf(myla), gros),
        )
        val vocalTropLong = piece(dureeMs = 20 * 60 * 1000L)
        assertTrue(depot.ecrireMedia(couple, listOf(myla), vocalTropLong) is ResultatMessagerie.Refuse)
    }

    @Test
    fun `un media recu est range a telecharger, et sa suppression efface la piece`() = runTest {
        val evenement = FormatMessages.lire(
            FormatMessages.sortant(
                (MessagerieRepositoryLocal(SourceMessagesMemoire(), myla, nouvelId = { IdMessage("x") })
                    .ecrireMedia(couple, listOf(yassine), piece()) as ResultatMessagerie.Fait).message
                    .let { it.copy(contenu = ContenuMessage.Media(piece().copy(EtatPieceJointe.Prete, "blob-2"))) },
            ),
            myla,
        )
        depot.appliquer(evenement)
        val recu = depot.piecesDansEtat(EtatPieceJointe.ATelecharger).single()
        assertEquals(myla, recu.auteur)
        depot.supprimerPourMoi(recu.id)
        assertEquals(emptySet<String>(), depot.fichiersUtilises())
    }
}
