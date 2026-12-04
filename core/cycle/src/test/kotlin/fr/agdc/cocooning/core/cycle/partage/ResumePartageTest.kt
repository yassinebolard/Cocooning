package fr.agdc.cocooning.core.cycle.partage

import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Detresse
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.PartageJour
import fr.agdc.cocooning.core.cycle.domaine.ReglesPrevues
import fr.agdc.cocooning.core.profil.PeriodePartagee
import fr.agdc.cocooning.core.cycle.domaine.Phase
import fr.agdc.cocooning.core.cycle.domaine.SignauxMedicaux
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ResumePartageTest {
    private val debut = LocalDate.of(2026, 11, 1)
    private val historique = listOf(CycleSaisi(1, debut, debut.plusDays(4)))
    private val parametres = ParametresCycle()

    private fun etatLe(jour: Int): EtatCycle.Suivi =
        CalculateurCycle.etat(historique, parametres, debut.plusDays(jour - 1L)) as EtatCycle.Suivi

    /** Premier jour du cycle où le calculateur donne [phase]. */
    private fun jourDe(phase: Phase): Int = (1..40).first { etatLe(it).phase == phase }

    @Test
    fun `rien de coche, rien ne part`() {
        assertNull(ResumePartage.construire(etatLe(3), ReglagesPartageCycle()))
        // Les conseils seuls ne partagent rien.
        assertNull(ResumePartage.construire(etatLe(3), ReglagesPartageCycle(conseilsCoupes = setOf(PhasePartagee.Luteale))))
    }

    @Test
    fun `la phase seule ne dit rien des regles`() {
        val resume = ResumePartage.construire(etatLe(2), ReglagesPartageCycle(phase = true))!!
        assertEquals(PhasePartagee.Menstruelle, resume.phase)
        assertTrue(resume.conseil)
        assertNull(resume.fourchette)
        assertFalse(resume.reglesImminentes)
    }

    @Test
    fun `les regles seules ne disent rien de la phase`() {
        val etat = etatLe(10)
        val resume = ResumePartage.construire(etat, ReglagesPartageCycle(regles = true))!!
        assertNull(resume.phase)
        assertFalse(resume.conseil)
        assertEquals(etat.prochainesRegles, resume.fourchette)
    }

    @Test
    fun `sans le partage de l'ovulation, ces jours restent folliculaires`() {
        val jour = jourDe(Phase.Ovulatoire)
        val masque = ResumePartage.construire(etatLe(jour), ReglagesPartageCycle(phase = true))!!
        assertEquals(PhasePartagee.Folliculaire, masque.phase)
        val montre = ResumePartage.construire(etatLe(jour), ReglagesPartageCycle(phase = true, ovulation = true))!!
        assertEquals(PhasePartagee.Ovulatoire, montre.phase)
    }

    @Test
    fun `un conseil coupe ne part pas`() {
        val jour = jourDe(Phase.Luteale)
        val resume = ResumePartage.construire(
            etatLe(jour),
            ReglagesPartageCycle(phase = true, conseilsCoupes = setOf(PhasePartagee.Luteale)),
        )!!
        assertEquals(PhasePartagee.Luteale, resume.phase)
        assertFalse(resume.conseil)
    }

    @Test
    fun `un retard ne donne jamais de dates ni de nombre de jours`() {
        val etat = etatLe(40)
        assertTrue(etat.joursDeRetard > 0)
        val resume = ResumePartage.construire(etat, ReglagesPartageCycle(regles = true))!!
        assertTrue(resume.reglesImminentes)
        assertNull(resume.reglesDu)
        assertNull(resume.reglesAu)
    }

    @Test
    fun `regles prevues dans son agenda, coupe par defaut`() {
        assertFalse(ReglagesPartageCycle().reglesAgenda)
        // Tout le reste partagé, mais pas l'agenda : aucune date de règles prévues ne part.
        val sansAgenda = ResumePartage.construire(etatLe(10), ReglagesPartageCycle(phase = true, ovulation = true, regles = true))!!
        assertTrue(sansAgenda.reglesPrevues.isEmpty())
    }

    @Test
    fun `regles prevues dans son agenda, seulement avec l'accord a part`() {
        val etat = etatLe(10)
        val aujourdhui = debut.plusDays(9)
        val resume = ResumePartage.construire(etat, ReglagesPartageCycle(reglesAgenda = true), aujourdhui = aujourdhui)!!
        val attendues = ReglesPrevues.periodes(etat, aujourdhui).map { PeriodePartagee(it.start.toEpochDay(), it.endInclusive.toEpochDay()) }
        assertEquals(ReglesPrevues.NOMBRE, attendues.size)
        assertEquals(attendues, resume.reglesPrevues)
        assertFalse(resume.vide)
        // L'accord à part ne partage rien d'autre.
        assertNull(resume.phase)
        assertNull(resume.fourchette)
        assertFalse(resume.reglesImminentes)
    }

    @Test
    fun `en retard, aucun jour prevu deja passe ne part`() {
        val etat = etatLe(40)
        val aujourdhui = debut.plusDays(39)
        val resume = ResumePartage.construire(etat, ReglagesPartageCycle(reglesAgenda = true), aujourdhui = aujourdhui)!!
        assertTrue(resume.reglesPrevues.all { LocalDate.ofEpochDay(it.du).isAfter(aujourdhui) })
    }

    @Test
    fun `partage actif sans aucune saisie, resume vide`() {
        val resume = ResumePartage.construire(EtatCycle.SansDonnees, ReglagesPartageCycle(phase = true, regles = true))
        assertEquals(ResumeCycle(), resume)
        assertTrue(resume!!.vide)
    }

    @Test
    fun `ni signaux medicaux, ni detresse, ni antidouleur dans ce qui part`() {
        // Le résumé ne porte que ces champs : rien des signaux ni du questionnaire. Les champs
        // fertile et favorable ne partent qu'en projet bébé, si madame les partage (EF-CYC-15) ;
        // les règles prévues seulement avec son accord à part pour l'agenda (EF-CAL-06).
        val champs = ResumeCycle::class.java.declaredFields.filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(
            setOf(
                "phase", "conseil", "reglesDu", "reglesAu", "reglesImminentes",
                "fertileDu", "fertileAu", "favorableDu", "favorableAu", "reglesPrevues",
            ),
            champs,
        )

        // Historique avec des signaux et une journée en détresse : [ResumePartage.construire] ne reçoit que
        // l'état du jour, et rien de tout cela ne paraît dans ce qui part.
        val cycles = (0..3).map { i -> CycleSaisi(i + 1L, debut.plusDays(22L * i), debut.plusDays(22L * i + 9)) }
        val aujourdhui = cycles.last().debut.plusDays(60)
        val etat = CalculateurCycle.etat(cycles, parametres, aujourdhui)
        val journees = listOf(
            Journee(aujourdhui, humeur = Humeur.TresMal, intensiteDouleur = 9, antidouleur = Antidouleur.Non, flux = Flux.TresAbondant),
        )
        val signaux = SignauxMedicaux.detecter(cycles, journees, etat, aujourdhui)
        assertTrue(signaux.isNotEmpty())
        assertTrue(Detresse.declenchee(journees, aujourdhui))
        val tout = ReglagesPartageCycle(phase = true, ovulation = true, regles = true)
        val resume = ResumePartage.construire(etat, tout)!!
        val texte = resume.toString().lowercase()
        listOf("signal", "detresse", "antidouleur", "3114", "douleur", "humeur").forEach { assertFalse(it, it in texte) }

        // Les besoins du jour envoyés à sa demande ne portent ni l'humeur, ni la douleur, ni l'antidouleur.
        assertNull(PartageJour.envoi(journees.single(), avecHumeur = true, le = 0))
    }
}
