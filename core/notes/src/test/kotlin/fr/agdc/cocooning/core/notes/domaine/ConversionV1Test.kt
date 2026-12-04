package fr.agdc.cocooning.core.notes.domaine

import fr.agdc.cocooning.core.notes.domaine.ancien.DocumentNoteV1
import fr.agdc.cocooning.core.notes.domaine.ancien.ElementListeV1
import fr.agdc.cocooning.core.notes.domaine.ancien.dossierNecessaire
import fr.agdc.cocooning.core.notes.domaine.ancien.versFormat2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversionV1Test {
    private fun e(temps: Long, auteur: String = "madame") = Estampille(temps, auteur)

    private fun element(id: String, texte: String, position: Double, cochee: Boolean = false, supprime: Boolean = false, t: Long = 3) =
        ElementListeV1(id, Registre(texte, e(t)), Registre(cochee, e(t)), Registre(position, e(t)), Registre(supprime, e(t)))

    private val v1 = DocumentNoteV1(
        id = "n1",
        creeLe = e(1),
        titre = Registre("Courses", e(2, "monsieur")),
        texte = Registre("Pour samedi\nSans oublier", e(4)),
        couleur = Registre("Menthe", e(2)),
        categorie = Registre("Courses", e(5)),
        epinglee = Registre(true, e(6)),
        supprimee = Registre(false, e(1)),
        elements = listOf(
            element("c1", "Lait", 0.0, cochee = true),
            element("c2", "Œufs", 1.0),
            element("c3", "Ancien", 2.0, supprime = true),
        ).associateBy { it.id },
    )

    @Test
    fun `rien ne se perd et l'affichage reste le meme`() {
        val note = v1.versFormat2().versNote()
        assertEquals("Courses", note.titre)
        assertEquals("Pour samedi\nSans oublier", note.texte)
        assertEquals(CouleurNote.Menthe, note.couleur)
        assertEquals(CategorieNote.Courses, note.categorie)
        assertTrue(note.epinglee)
        assertEquals(listOf(Case("c1", "Lait", true), Case("c2", "Œufs", false)), note.cases)
        assertEquals("Le dernier auteur et l'heure ne bougent pas", e(6), v1.versFormat2().derniereModification)
    }

    @Test
    fun `deux telephones convertissent pareil, la fusion ne double rien`() {
        val a = v1.versFormat2()
        val b = v1.copy().versFormat2()
        assertEquals(a, b)
        assertEquals(a, a.fusionner(b))
        assertEquals(3, a.blocs.count { it.value.type == TypeBloc.CASE })
    }

    @Test
    fun `une ecriture faite apres la conversion gagne sur la note d'origine reconvertie`() {
        val convertie = v1.versFormat2()
        val modifiee = convertie.appliquer(Brouillon.depuis(convertie.versNote()).copy(texte = "Pour dimanche"), e(50, "monsieur"))
        assertEquals("Pour dimanche", modifiee.fusionner(v1.versFormat2()).versNote().texte)
        // L'autre téléphone, encore au format 1, coche une case plus tard : elle arrive aussi.
        val cocheeAilleurs = v1.copy(elements = v1.elements + ("c2" to element("c2", "Œufs", 1.0, cochee = true, t = 60))).versFormat2()
        val fusion = modifiee.fusionner(cocheeAilleurs).versNote()
        assertEquals("Pour dimanche", fusion.texte)
        assertTrue(fusion.cases.first { it.id == "c2" }.cochee)
    }

    @Test
    fun `categorie autre sans dossier, note supprimee reste supprimee`() {
        val autre = v1.copy(categorie = Registre("Autre", e(5)), supprimee = Registre(true, e(7))).versFormat2()
        assertNull(autre.dossier.valeur)
        assertTrue(autre.supprimee.valeur)
        assertFalse(autre.visible)
        assertNull(v1.copy(categorie = Registre("Autre", e(5))).dossierNecessaire())
        assertEquals("cat-Courses", v1.dossierNecessaire()?.id)
    }
}
