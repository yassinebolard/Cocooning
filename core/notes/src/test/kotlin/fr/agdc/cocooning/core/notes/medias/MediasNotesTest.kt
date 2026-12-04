package fr.agdc.cocooning.core.notes.medias

import fr.agdc.cocooning.core.notes.domaine.BlocVue
import fr.agdc.cocooning.core.notes.domaine.Dessin
import fr.agdc.cocooning.core.notes.domaine.OutilDessin
import fr.agdc.cocooning.core.notes.domaine.Trait
import fr.agdc.cocooning.core.notes.domaine.gommer
import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.PieceJointe
import fr.agdc.cocooning.core.notes.domaine.TypeBloc
import fr.agdc.cocooning.core.notes.domaine.appliquer
import fr.agdc.cocooning.core.notes.domaine.nouvelleNote
import fr.agdc.cocooning.core.notes.domaine.versBrouillon
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.Base64
import java.util.UUID

class MediasNotesTest {
    @get:Rule
    val dossiers = TemporaryFolder()

    /** Serveur en mémoire, morceaux de 1 000 octets, qui peut couper le réseau. */
    private class FauxServeur : ServeurMedias {
        class Media(val taille: Long, val morceaux: MutableMap<Int, ByteArray> = mutableMapOf(), var termine: Boolean = false)
        val medias = mutableMapOf<String, Media>()
        val supprimes = mutableListOf<String>()
        var horsLigneApres = Int.MAX_VALUE
        private fun appel() { if (horsLigneApres-- <= 0) throw IOException("hors ligne") }

        override suspend fun creer(id: String, taille: Long) { appel(); medias[id] = Media(taille) }
        override suspend fun etat(id: String): EtatDistant? { appel(); return medias[id]?.let { EtatDistant(it.taille, 1000, it.morceaux.keys.sorted(), it.termine) } }
        override suspend fun envoyer(id: String, numero: Int, octets: ByteArray) { appel(); medias.getValue(id).morceaux[numero] = octets }
        override suspend fun terminer(id: String) { appel(); medias.getValue(id).termine = true }
        override suspend fun telecharger(id: String, numero: Int) = run { appel(); medias.getValue(id).morceaux.getValue(numero) }
        override suspend fun supprimer(id: String) { appel(); supprimes += id; medias.remove(id) }
    }

    /** Chiffre [clair] dans [dossier] comme le fait la préparation d'une image. */
    private fun preparer(medias: MediasNotes, clair: ByteArray): PieceJointe {
        val id = UUID.randomUUID().toString()
        val cle = ChiffreurMedia.nouvelleCle()
        val blob = medias.fichier(id).apply { parentFile.mkdirs() }
        blob.outputStream().use { ChiffreurMedia.chiffrer(clair.inputStream(), it, cle) }
        return PieceJointe(id, Base64.getEncoder().encodeToString(cle), MediasNotes.empreinte(blob), "image/webp", blob.length())
    }

    @Test
    fun `envoi repris apres une coupure puis lu en clair sur l'autre telephone`() = runTest {
        val serveur = FauxServeur()
        val moi = MediasNotes(dossiers.newFolder("moi"), serveur)
        val elle = MediasNotes(dossiers.newFolder("elle"), serveur)
        val clair = ByteArray(3500) { it.toByte() }
        val piece = preparer(moi, clair)
        moi.aEnvoyer(piece.media)

        // Pas encore sur le serveur : en attente chez elle.
        assertNull(elle.lire(piece))
        serveur.horsLigneApres = 3
        moi.envoyer()
        assertFalse(serveur.medias.getValue(piece.media).termine)
        serveur.horsLigneApres = Int.MAX_VALUE
        moi.envoyer()
        assertTrue(serveur.medias.getValue(piece.media).termine)
        assertArrayEquals(clair, elle.lire(piece))
    }

    @Test
    fun `un blob falsifie est refuse`() = runTest {
        val serveur = FauxServeur()
        val moi = MediasNotes(dossiers.newFolder("moi"), serveur)
        val elle = MediasNotes(dossiers.newFolder("elle"), serveur)
        val piece = preparer(moi, ByteArray(500) { 7 })
        moi.aEnvoyer(piece.media)
        moi.envoyer()
        serveur.medias.getValue(piece.media).morceaux.getValue(0)[20] = 0x55
        assertNull(elle.lire(piece))
    }

    @Test
    fun `image retiree de la note supprimee du serveur une seule fois`() = runTest {
        val serveur = FauxServeur()
        val moi = MediasNotes(dossiers.newFolder("moi"), serveur)
        val piece = preparer(moi, ByteArray(10))
        moi.aEnvoyer(piece.media)
        moi.envoyer()
        val t = Estampille(1, "moi")
        val vide = nouvelleNote("n", t)
        val base = vide.versBrouillon()
        val avec = vide.appliquer(base.copy(blocs = listOf(BlocVue("i", TypeBloc.IMAGE, piece = piece))), base, t)
        moi.menage(listOf(avec), delaiOrphelin = 0)
        assertTrue(moi.fichier(piece.media).isFile)
        assertEquals(emptyList<String>(), serveur.supprimes)

        val sans = avec.appliquer(base, avec.versBrouillon(), Estampille(2, "moi"))
        moi.menage(listOf(sans), delaiOrphelin = 0)
        moi.menage(listOf(sans), delaiOrphelin = 0)
        assertEquals(listOf(piece.media), serveur.supprimes)
        assertFalse(moi.fichier(piece.media).isFile)
    }

    @Test
    fun `dessin repris - l'ancienne version est supprimee, la nouvelle gardee`() = runTest {
        val serveur = FauxServeur()
        val moi = MediasNotes(dossiers.newFolder("moi"), serveur)
        val elle = MediasNotes(dossiers.newFolder("elle"), serveur)
        val dessin = Dessin(traits = listOf(Trait(OutilDessin.STYLO, 0xFF000000, 4f, listOf(0.1f, 0.1f, 0.5f, 0.9f, 0.9f, 1f))))
        val ancienne = moi.ajouter(dessin.encoder(), Dessin.TYPE, vignette = moi.ajouter(ByteArray(64) { 1 }, "image/png"))
        moi.envoyer()
        assertEquals(dessin, Dessin.decoder(elle.lire(ancienne)!!))
        val nouvelle = moi.ajouter(Dessin().encoder(), Dessin.TYPE)
        moi.oublier(ancienne)
        val t = Estampille(1, "moi")
        val vide = nouvelleNote("n", t)
        val base = vide.versBrouillon()
        val note = vide.appliquer(base.copy(blocs = listOf(BlocVue("d", TypeBloc.DESSIN, piece = nouvelle))), base, t)
        moi.envoyer()
        moi.menage(listOf(note))
        assertEquals(setOf(ancienne.media, ancienne.vignette!!.media), serveur.supprimes.toSet())
        assertTrue(serveur.medias.containsKey(nouvelle.media))
        assertEquals(dessin, dessin.gommer(0.5f, 0.1f, 0.02f))
        assertEquals(0, dessin.gommer(0.9f, 0.9f, 0.02f).traits.size)
    }
}
