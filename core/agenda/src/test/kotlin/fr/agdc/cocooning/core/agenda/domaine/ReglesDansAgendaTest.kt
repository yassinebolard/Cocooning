package fr.agdc.cocooning.core.agenda.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Règles prévues dans le calendrier (EF-CAL-06). */
class ReglesDansAgendaTest {

    private val periode = LocalDate.of(2026, 12, 18)..LocalDate.of(2026, 12, 22)

    @Test
    fun `occurrence discrete, sur des journees, sans action`() {
        val occ = ReglesDansAgenda.occurrences(listOf(periode), LocalDate.of(2026, 12, 1).atStartOfDay(), LocalDate.of(2027, 1, 1).atStartOfDay()).single()
        assertEquals("Cycle", occ.titre)
        assertTrue(occ.journee)
        assertNull(occ.idEvenement)
        assertTrue(occ.touche(LocalDate.of(2026, 12, 22)))
        assertTrue(!occ.touche(LocalDate.of(2026, 12, 23)))
    }

    @Test
    fun `hors de la fenetre, rien`() {
        assertTrue(ReglesDansAgenda.occurrences(listOf(periode), LocalDate.of(2027, 1, 1).atStartOfDay(), LocalDate.of(2027, 2, 1).atStartOfDay()).isEmpty())
    }

    @Test
    fun `copie locale privee, reconnaissable`() {
        val evenement = ReglesDansAgenda.evenements(listOf(periode), ZoneId.of("Europe/Paris")).single()
        assertTrue(evenement.prive)
        assertTrue(ReglesDansAgenda.estCycle(evenement.id))
        assertEquals("2026-12-22", evenement.horaire.fin)
        assertNull(evenement.rappelMinutes)
    }
}
