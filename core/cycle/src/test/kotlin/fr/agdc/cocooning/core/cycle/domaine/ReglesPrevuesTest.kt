package fr.agdc.cocooning.core.cycle.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReglesPrevuesTest {

    private val debut = LocalDate.of(2026, 11, 20)

    @Test
    fun `trois regles prevues a la duree habituelle`() {
        val etat = CalculateurCycle.etat(
            listOf(CycleSaisi(1, debut, debut.plusDays(4))),
            ParametresCycle(dureeCycle = 28, dureeRegles = 5),
            LocalDate.of(2026, 12, 3),
        )
        val periodes = ReglesPrevues.periodes(etat, LocalDate.of(2026, 12, 3))
        assertEquals(3, periodes.size)
        assertEquals(debut.plusDays(28), periodes[0].start)
        assertEquals(debut.plusDays(32), periodes[0].endInclusive)
        assertEquals(debut.plusDays(56), periodes[1].start)
    }

    @Test
    fun `sans donnees, rien`() {
        assertTrue(ReglesPrevues.periodes(EtatCycle.SansDonnees, LocalDate.of(2026, 12, 3)).isEmpty())
    }

    @Test
    fun `une prevision deja passee n'apparait plus`() {
        val etat = CalculateurCycle.etat(
            listOf(CycleSaisi(1, debut, debut.plusDays(4))),
            ParametresCycle(dureeCycle = 28, dureeRegles = 5),
            LocalDate.of(2026, 12, 30),
        )
        val periodes = ReglesPrevues.periodes(etat, LocalDate.of(2026, 12, 30))
        assertEquals(2, periodes.size)
    }
}
