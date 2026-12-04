package fr.agdc.cocooning.core.notes.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChangementNoteTest {
    private fun le(temps: Long, auteur: String = "madame") = Estampille(temps, auteur)

    private val vide = nouvelleNote("n1", le(1))
    private val courses = vide.appliquer(Brouillon(titre = "Courses"), le(2))

    @Test
    fun `une note vide de l'autre ne dit rien, elle devient ajoutee une fois ecrite`() {
        assertNull(changement(null, vide, vide, "monsieur"))
        assertEquals(GenreChangement.Ajoutee, changement(vide, courses, courses, "monsieur")?.genre)
        assertEquals(ChangementNote("n1", "Courses", "madame", GenreChangement.Ajoutee), changement(null, courses, courses, "monsieur"))
    }

    @Test
    fun `rien pour ses propres ecritures ni quand rien ne change`() {
        assertNull(changement(null, courses, courses, "madame"))
        assertNull(changement(courses, courses, courses, "monsieur"))
    }

    @Test
    fun `modifiee puis supprimee, avec le titre d'avant`() {
        val samedi = courses.appliquer(Brouillon(titre = "Courses samedi"), le(3))
        assertEquals(GenreChangement.Modifiee, changement(courses, samedi, samedi, "monsieur")?.genre)
        val supprimee = samedi.supprimerDefinitivement(le(4))
        assertEquals(ChangementNote("n1", "Courses samedi", "madame", GenreChangement.Supprimee), changement(samedi, supprimee, supprimee, "monsieur"))
        // Jamais vue, ou déjà supprimée : rien à annoncer.
        assertNull(changement(null, supprimee, supprimee, "monsieur"))
        assertNull(changement(supprimee, supprimee.supprimerDefinitivement(le(5)), supprimee, "monsieur"))
    }

    @Test
    fun `les changements d'une meme note se resument en un`() {
        val attente = LinkedHashMap<String, ChangementNote>()
        attente.ajouter(ChangementNote("n1", "Courses", "madame", GenreChangement.Ajoutee))
        attente.ajouter(ChangementNote("n1", "Courses samedi", "madame", GenreChangement.Modifiee))
        assertEquals(ChangementNote("n1", "Courses samedi", "madame", GenreChangement.Ajoutee), attente["n1"])
        attente.ajouter(ChangementNote("n1", "Courses samedi", "madame", GenreChangement.Supprimee))
        assertNull("ajoutée puis supprimée avant d'être vue", attente["n1"])

        attente.ajouter(ChangementNote("n2", "Idées", "madame", GenreChangement.Modifiee))
        attente.ajouter(ChangementNote("n2", "", "madame", GenreChangement.Supprimee))
        assertEquals(ChangementNote("n2", "Idées", "madame", GenreChangement.Supprimee), attente["n2"])
    }

    @Test
    fun `mise a la corbeille comme une suppression, restauration comme un ajout`() {
        val jetee = courses.mettreALaCorbeille(le(5))
        assertEquals(GenreChangement.Supprimee, changement(courses, jetee, jetee, "monsieur")?.genre)
        val restauree = jetee.restaurer(le(6))
        assertEquals(GenreChangement.Ajoutee, changement(jetee, restauree, restauree, "monsieur")?.genre)
    }
}
