package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.PeriodePartagee
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.designsystem.components.PhaseCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AccueilPartageCycleTest {
    private val lui = EtatProfils(moi = Profil("Hugo", Sexe.Homme), autres = mapOf("elle" to Profil("Alex", Sexe.Femme)))

    private fun avec(resume: ResumeCycle) = lui.copy(resumesCycle = mapOf("elle" to resume))

    @Test
    fun `rien recu, pas de carte`() {
        assertNull(cartePartageCycle(lui))
    }

    @Test
    fun `phase partagee, carte de la phase`() {
        val carte = cartePartageCycle(avec(ResumeCycle(phase = PhasePartagee.Menstruelle)))!!
        assertEquals("Alex", carte.prenom)
        assertEquals(PhaseCycle.Menstruelle, carte.phase)
        assertNull(carte.prochainesRegles)
    }

    @Test
    fun `regles seules, carte sans phase`() {
        val du = LocalDate.of(2026, 12, 10)
        val carte = cartePartageCycle(avec(ResumeCycle(reglesDu = du.toEpochDay(), reglesAu = du.plusDays(3).toEpochDay())))!!
        assertNull(carte.phase)
        assertEquals(du..du.plusDays(3), carte.prochainesRegles)
    }

    @Test
    fun `seulement l'agenda ou rien encore, pas de carte`() {
        assertNull(cartePartageCycle(avec(ResumeCycle())))
        assertNull(cartePartageCycle(avec(ResumeCycle(reglesPrevues = listOf(PeriodePartagee(20_000, 20_004))))))
    }

    @Test
    fun `resume d'un membre parti, pas de carte`() {
        assertNull(cartePartageCycle(lui.copy(autres = emptyMap(), resumesCycle = mapOf("elle" to ResumeCycle(phase = PhasePartagee.Luteale)))))
    }
}
