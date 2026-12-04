package fr.agdc.cocooning.core.agenda.donnees

import fr.agdc.cocooning.core.agenda.domaine.BrouillonEvenement
import fr.agdc.cocooning.core.agenda.domaine.CouleurEvenement
import fr.agdc.cocooning.core.agenda.domaine.Horaire
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AgendaRepositoryLocalTest {
    private var horloge = 1_000L
    private var ids = 0
    private val source = SourceAgendaMemoire()
    private var ecritures = 0
    private val depot = AgendaRepositoryLocal(source, { "yassine" }, { ecritures++ }, { horloge }, { "e${++ids}" })

    private val brouillon = BrouillonEvenement(
        titre = " Dîner ",
        lieu = "Chez nous",
        horaire = Horaire.heures(LocalDateTime.parse("2026-12-05T20:00"), LocalDateTime.parse("2026-12-05T22:00"), ZoneId.of("Europe/Paris")),
    )

    @Test
    fun `creer, modifier et supprimer, a envoyer a chaque fois`() = runTest {
        val id = depot.creer(brouillon)
        assertEquals("Dîner", depot.evenement(id).first()!!.titre)
        assertTrue(source.evenement(id)!!.aEnvoyer)

        depot.marquerEnvoye(source.evenement(id)!!.document, 1)
        assertFalse(source.evenement(id)!!.aEnvoyer)
        horloge = 2_000
        depot.modifier(id, brouillon.copy(couleur = CouleurEvenement.Menthe))
        assertTrue(source.evenement(id)!!.aEnvoyer)
        assertEquals(CouleurEvenement.Menthe, depot.evenement(id).first()!!.couleur)

        depot.supprimer(id)
        assertNull(depot.evenement(id).first())
        assertTrue("la suppression part au serveur", source.evenement(id)!!.aEnvoyer)
        assertEquals(3, ecritures)
    }

    @Test
    fun `un evenement prive ne part jamais`() = runTest {
        val id = depot.creer(brouillon.copy(prive = true))
        assertTrue(depot.aEnvoyer().isEmpty())
        depot.modifier(id, brouillon.copy(prive = true, titre = "Surprise"))
        assertTrue(depot.aEnvoyer().isEmpty())
        // Devenu partagé : il part.
        assertEquals(id, depot.modifier(id, brouillon.copy(prive = false)))
        assertEquals(listOf(id), depot.aEnvoyer().map { it.document.id })
    }

    @Test
    fun `un evenement deja partage qui devient prive est retire chez l'autre et recree ici`() = runTest {
        val id = depot.creer(brouillon)
        depot.marquerEnvoye(source.evenement(id)!!.document, 1)
        val nouveau = depot.modifier(id, brouillon.copy(prive = true))
        assertNotEquals(id, nouveau)
        assertTrue("pierre tombale envoyée", source.evenement(id)!!.document.supprime.valeur)
        assertEquals(listOf(id), depot.aEnvoyer().map { it.document.id })
        val evenements = depot.evenements().first()
        assertEquals(listOf(nouveau), evenements.map { it.id })
        assertTrue(evenements.single().prive)
    }

    @Test
    fun `importer - pas de doublon, prive jamais envoye, une pierre tombale ne bloque pas`() = runTest {
        assertTrue(depot.importer("ics1", brouillon))
        assertFalse(depot.importer("ics1", brouillon.copy(titre = "Autre")))
        assertEquals("Dîner", depot.evenement("ics1").first()!!.titre)
        assertTrue(source.evenement("ics1")!!.aEnvoyer)

        assertTrue(depot.importer("ics2", brouillon.copy(prive = true)))
        assertFalse(source.evenement("ics2")!!.aEnvoyer)

        depot.supprimer("ics1")
        assertTrue(depot.importer("ics1", brouillon))
        assertEquals(2, depot.evenements().first().size)
        assertFalse(depot.importer("ics1", brouillon))
    }
}
