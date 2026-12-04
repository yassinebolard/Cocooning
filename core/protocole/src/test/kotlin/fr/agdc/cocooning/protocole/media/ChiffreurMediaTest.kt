package fr.agdc.cocooning.protocole.media

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChiffreurMediaTest {
    private val cle = ChiffreurMedia.nouvelleCle()
    private val segment = ChiffreurMedia.TAILLE_SEGMENT

    private fun chiffrer(clair: ByteArray, cle: ByteArray = this.cle): Pair<ByteArray, ChiffreurMedia.Resultat> {
        val sortie = ByteArrayOutputStream()
        val resultat = ChiffreurMedia.chiffrer(clair.inputStream(), sortie, cle)
        return sortie.toByteArray() to resultat
    }

    private fun dechiffrer(blob: ByteArray, cle: ByteArray = this.cle): ByteArray =
        ByteArrayOutputStream().also { ChiffreurMedia.dechiffrer(blob.inputStream(), it, cle) }.toByteArray()

    @Test
    fun `aller et retour pour toutes les tailles de bord`() {
        for (taille in listOf(0, 1, 15, segment - 1, segment, segment + 1, 2 * segment, 3 * segment + 7)) {
            val clair = Random(taille).nextBytes(taille)
            val (blob, resultat) = chiffrer(clair)
            assertEquals(ChiffreurMedia.tailleChiffree(taille.toLong()), blob.size.toLong(), "taille $taille")
            assertEquals(blob.size.toLong(), resultat.taille)
            assertEquals(taille.toLong(), ChiffreurMedia.tailleClaire(blob.size.toLong()))
            assertContentEquals(MessageDigest.getInstance("SHA-256").digest(blob), resultat.empreinte)
            assertContentEquals(clair, dechiffrer(blob), "taille $taille")
        }
    }

    @Test
    fun `deux chiffrements du meme fichier different`() {
        val clair = ByteArray(100)
        assertEquals(false, chiffrer(clair).first.contentEquals(chiffrer(clair).first))
    }

    @Test
    fun `mauvaise cle refusee`() {
        val (blob, _) = chiffrer(ByteArray(10))
        assertFailsWith<MediaInvalide> { dechiffrer(blob, ChiffreurMedia.nouvelleCle()) }
    }

    @Test
    fun `octet modifie refuse`() {
        val (blob, _) = chiffrer(Random(1).nextBytes(2 * segment + 10))
        blob[ChiffreurMedia.TAILLE_ENTETE + segment + 5] = (blob[ChiffreurMedia.TAILLE_ENTETE + segment + 5] + 1).toByte()
        assertFailsWith<MediaInvalide> { dechiffrer(blob) }
    }

    @Test
    fun `blob tronque a une frontiere de segment refuse`() {
        val (blob, _) = chiffrer(Random(2).nextBytes(2 * segment + 10))
        val tronque = blob.copyOf(ChiffreurMedia.TAILLE_ENTETE + 2 * ChiffreurMedia.TAILLE_SEGMENT_CHIFFRE)
        // Les deux premiers segments sont intacts, mais le second n'était pas marqué « dernier ».
        assertFailsWith<MediaInvalide> { dechiffrer(tronque) }
    }

    @Test
    fun `segments echanges refuses`() {
        val (blob, _) = chiffrer(Random(3).nextBytes(3 * segment))
        val e = ChiffreurMedia.TAILLE_ENTETE
        val s = ChiffreurMedia.TAILLE_SEGMENT_CHIFFRE
        val echange = blob.copyOf()
        System.arraycopy(blob, e, echange, e + s, s)
        System.arraycopy(blob, e + s, echange, e, s)
        assertFailsWith<MediaInvalide> { dechiffrer(echange) }
    }

    @Test
    fun `version inconnue refusee`() {
        val (blob, _) = chiffrer(ByteArray(3))
        blob[0] = 9
        assertFailsWith<MediaInvalide> { dechiffrer(blob) }
    }

    @Test
    fun `lecture a une position quelconque`() {
        val clair = Random(4).nextBytes(3 * segment + 123)
        val (blob, _) = chiffrer(clair)
        val fichier = File.createTempFile("media", ".bin").apply { deleteOnExit(); writeBytes(blob) }
        LecteurMediaChiffre(RandomAccessFile(fichier, "r"), cle).use { lecteur ->
            assertEquals(clair.size.toLong(), lecteur.tailleClaire)
            for (position in listOf(0L, 10L, segment - 3L, segment.toLong(), 3L * segment + 100)) {
                val tampon = ByteArray(50)
                val n = lecteur.lire(position, tampon, 0, tampon.size)
                val attendu = clair.copyOfRange(position.toInt(), minOf(clair.size, position.toInt() + n))
                assertContentEquals(attendu, tampon.copyOf(n), "position $position")
            }
            assertEquals(-1, lecteur.lire(clair.size.toLong(), ByteArray(4), 0, 4))
        }
    }

    @Test
    fun `taille claire impossible refusee`() {
        assertFailsWith<MediaInvalide> { ChiffreurMedia.tailleClaire(ChiffreurMedia.TAILLE_ENTETE + 5L) }
        assertFailsWith<MediaInvalide> {
            ChiffreurMedia.tailleClaire(ChiffreurMedia.TAILLE_ENTETE + ChiffreurMedia.TAILLE_SEGMENT_CHIFFRE + 3L)
        }
    }
}
