package fr.agdc.cocooning.core.profil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ConseilsCycleTest {
    private val aujourdhui = LocalDate.of(2026, 11, 29)

    private fun fourchette(du: Long, au: Long, conseil: Boolean = false) = ResumeCycle(
        phase = PhasePartagee.Luteale,
        conseil = conseil,
        reglesDu = aujourdhui.plusDays(du).toEpochDay(),
        reglesAu = aujourdhui.plusDays(au).toEpochDay(),
    )

    @Test
    fun `notification de phase avec ou sans conseil`() {
        val avec = ConseilsCycle.notificationPhase(ResumeCycle(PhasePartagee.Menstruelle, conseil = true), "Alex")
        assertEquals(ConseilsCycle.conseil(PhasePartagee.Menstruelle, "Alex"), avec)
        assertEquals("Alex est en phase lutéale.", ConseilsCycle.notificationPhase(ResumeCycle(PhasePartagee.Luteale), "Alex"))
        assertNull(ConseilsCycle.notificationPhase(ResumeCycle(reglesImminentes = true), "Alex"))
    }

    @Test
    fun `alerte avant les regles`() {
        assertEquals("Les règles de Alex sont attendues dans 2 à 4 jours.", ConseilsCycle.alerteRegles(fourchette(2, 4), "Alex", aujourdhui))
        assertEquals("Les règles de Alex sont attendues à partir de demain.", ConseilsCycle.alerteRegles(fourchette(1, 3), "Alex", aujourdhui))
        assertEquals("Les règles de Alex sont attendues à partir d'aujourd'hui.", ConseilsCycle.alerteRegles(fourchette(0, 2), "Alex", aujourdhui))
        assertTrue(ConseilsCycle.alerteRegles(fourchette(2, 4, conseil = true), "Alex", aujourdhui)!!.endsWith("appréciées."))
        assertNull(ConseilsCycle.alerteRegles(fourchette(-1, 2), "Alex", aujourdhui))
    }

    @Test
    fun `alerte due selon le delai`() {
        assertTrue(ConseilsCycle.alerteDue(fourchette(2, 4), 2, aujourdhui))
        assertFalse(ConseilsCycle.alerteDue(fourchette(3, 5), 2, aujourdhui))
        assertFalse(ConseilsCycle.alerteDue(fourchette(2, 4), null, aujourdhui))
        assertFalse(ConseilsCycle.alerteDue(ResumeCycle(PhasePartagee.Luteale), 5, aujourdhui))
    }
}
