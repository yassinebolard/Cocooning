package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.notes.domaine.ChangementNote
import fr.agdc.cocooning.core.notes.domaine.GenreChangement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationsNotesTest {
    private val prenoms = mapOf("m1" to "Myla", "m2" to "Yassine")
    private val prenom: (String) -> String = { prenoms[it] ?: "Ton partenaire" }

    private fun c(id: String, titre: String, genre: GenreChangement, auteur: String = "m1") = ChangementNote(id, titre, auteur, genre)

    @Test
    fun `une note, avec ou sans titre`() {
        assertEquals("Myla a ajouté « Courses »", NotificationsNotes.texte(listOf(c("a", "Courses", GenreChangement.Ajoutee)), prenom))
        assertEquals("Myla a modifié une note", NotificationsNotes.texte(listOf(c("a", "", GenreChangement.Modifiee)), prenom))
        assertEquals("Ton partenaire a supprimé « Idées »", NotificationsNotes.texte(listOf(c("a", "Idées", GenreChangement.Supprimee, "inconnu")), prenom))
    }

    @Test
    fun `plusieurs notes`() {
        val deux = listOf(c("a", "Courses", GenreChangement.Ajoutee), c("b", "Idées", GenreChangement.Modifiee))
        assertEquals("Myla a modifié 2 notes", NotificationsNotes.texte(deux, prenom))
        assertEquals(
            "Myla a ajouté 2 notes",
            NotificationsNotes.texte(listOf(c("a", "", GenreChangement.Ajoutee), c("b", "", GenreChangement.Ajoutee)), prenom),
        )
        assertEquals(
            "2 notes modifiées",
            NotificationsNotes.texte(listOf(c("a", "", GenreChangement.Modifiee), c("b", "", GenreChangement.Modifiee, "m2")), prenom),
        )
        assertNull(NotificationsNotes.texte(emptyList(), prenom))
    }

    @Test
    fun `les changements s'accumulent jusqu'a l'ouverture de l'onglet`() {
        val notifications = NotificationsNotes()
        assertEquals("Myla a ajouté « Courses »", notifications.ajouter(listOf(c("a", "Courses", GenreChangement.Ajoutee)), prenom))
        assertEquals("Myla a modifié 2 notes", notifications.ajouter(listOf(c("b", "Idées", GenreChangement.Modifiee)), prenom))
        notifications.oublier()
        assertEquals("Myla a modifié « Idées »", notifications.ajouter(listOf(c("b", "Idées", GenreChangement.Modifiee)), prenom))
        // Ajoutée puis supprimée avant d'être vue : plus rien à dire de celle-là.
        notifications.oublier()
        notifications.ajouter(listOf(c("c", "Test", GenreChangement.Ajoutee)), prenom)
        assertNull(notifications.ajouter(listOf(c("c", "Test", GenreChangement.Supprimee)), prenom))
    }
}
