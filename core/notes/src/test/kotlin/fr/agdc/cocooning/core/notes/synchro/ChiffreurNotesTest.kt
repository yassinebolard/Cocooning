package fr.agdc.cocooning.core.notes.synchro

import fr.agdc.cocooning.core.notes.domaine.Brouillon
import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.Registre
import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.dossierDeCategorie
import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.appliquer
import fr.agdc.cocooning.core.notes.domaine.nouvelleNote
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChiffreurNotesTest {
    private val cle = TrousseauCouple.nouvelleCle()
    private val trousseau = TrousseauCouple(mapOf(cle))
    private val document = nouvelleNote("n1", Estampille(1, "a")).appliquer(Brouillon(titre = "Code du portail : 4521"), Estampille(2, "a"))

    @Test
    fun `aller-retour`() = runTest {
        val chiffreur = ChiffreurCarnet("espace") { trousseau }
        val octets = chiffreur.chiffrer(document)
        assertFalse("4521" in octets.toString(Charsets.ISO_8859_1))
        assertEquals(document, chiffreur.dechiffrer("n1", octets))
    }

    @Test
    fun `octets alteres, autre note, autre espace ou cle inconnue, tout est illisible`() = runTest {
        val octets = ChiffreurCarnet("espace") { trousseau }.chiffrer(document)
        val altere = octets.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() }
        assertNull(ChiffreurCarnet("espace") { trousseau }.dechiffrer("n1", altere))
        assertNull("une note ne se fait pas passer pour une autre", ChiffreurCarnet("espace") { trousseau }.dechiffrer("n2", octets))
        assertNull(ChiffreurCarnet("autre-espace") { trousseau }.dechiffrer("n1", octets))
        assertNull(ChiffreurCarnet("espace") { TrousseauCouple(mapOf(TrousseauCouple.nouvelleCle())) }.dechiffrer("n1", octets))
        assertNull(ChiffreurCarnet("espace") { trousseau }.dechiffrer("n1", byteArrayOf(9, 9)))
    }

    @Test
    fun `la cle active est la plus petite, et un trousseau s'enrichit sans doublon`() {
        val a = "0000" to ByteArray(32)
        val b = "ffff" to ByteArray(32) { 1 }
        val (avecB, nouveau) = TrousseauCouple(mapOf(b)).avec(mapOf(a))
        assertTrue(nouveau)
        assertEquals("0000", avecB.active!!.first)
        assertFalse(avecB.avec(mapOf(a, b)).second)
        assertFalse("une clé de mauvaise taille est ignorée", avecB.avec(mapOf("x" to ByteArray(3))).second)
    }

    @Test
    fun `dossier aller-retour, et l'ancien format ne se lit pas comme le nouveau`() = runTest {
        val dossier = dossierDeCategorie(CategorieNote.Maison)!!
        val carnet = ChiffreurCarnet("espace") { trousseau }
        assertEquals(dossier, carnet.dechiffrer(dossier.id, carnet.chiffrer(dossier)))

        val quand = Estampille(1, "a")
        val v1 = DocumentNoteV1("n1", quand, Registre("t", quand), Registre("", quand), Registre("Nuage", quand), Registre("Autre", quand), Registre(false, quand), Registre(false, quand))
        val octetsV1 = ChiffreurNotes("espace") { trousseau }.chiffrer(v1)
        assertEquals(v1, ChiffreurNotes("espace") { trousseau }.dechiffrer("n1", octetsV1))
        assertNull("données associées différentes", carnet.dechiffrer("n1", octetsV1))
    }
}
