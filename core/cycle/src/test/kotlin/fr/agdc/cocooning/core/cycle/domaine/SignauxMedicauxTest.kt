package fr.agdc.cocooning.core.cycle.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SignauxMedicauxTest {

    private val depart = LocalDate.of(2026, 1, 5)
    private val parametres = ParametresCycle()

    /**
     * Historique dont les cycles terminés durent [durees] jours, suivi d'un cycle en cours commencé
     * il y a [jourCourant] - 1 jours. Règles de [regles] jours (5 par défaut).
     */
    private fun historique(durees: List<Int>, regles: List<Int?> = durees.map { 5 } + 5): List<CycleSaisi> {
        var debut = depart
        val debuts = buildList {
            add(debut)
            durees.forEach { debut = debut.plusDays(it.toLong()); add(debut) }
        }
        return debuts.mapIndexed { i, d ->
            CycleSaisi(i + 1L, d, regles.getOrNull(i)?.let { d.plusDays(it - 1L) })
        }
    }

    private fun detecter(
        cycles: List<CycleSaisi>,
        journees: List<Journee> = emptyList(),
        aujourdhui: LocalDate = cycles.maxOf { it.debut }.plusDays(2),
        mode: ModeSuivi = ModeSuivi.Cycle,
    ): List<SignalMedical> =
        SignauxMedicaux.detecter(cycles, journees, CalculateurCycle.etat(cycles, parametres, aujourdhui), aujourdhui, mode)

    private fun debuts(cycles: List<CycleSaisi>) = cycles.map { it.debut }

    // Règle 1 : cycles irréguliers

    @Test
    fun `cycles reguliers, aucun signal`() {
        assertEquals(emptyList<SignalMedical>(), detecter(historique(listOf(28, 29, 27, 28, 30, 28))))
    }

    @Test
    fun `trois cycles tous tres courts ou tres longs`() {
        assertTrue(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(28, 22, 23, 21))))
        assertTrue(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(40, 41, 40))))
        // Mélange court et long : chaque cycle sort de la plage.
        assertTrue(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(23, 39, 23))))
    }

    @Test
    fun `bornes 24 et 38 jours ne comptent pas`() {
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(24, 24, 24))))
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(38, 38, 38))))
        // Deux sur trois seulement.
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(22, 22, 28))))
    }

    @Test
    fun `ecart de 9 jours toleree, 10 non`() {
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(25, 34, 30))))
        assertTrue(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(25, 35, 30))))
    }

    @Test
    fun `ecart sur les 6 derniers cycles seulement`() {
        // Le cycle de 37 jours est le septième en partant de la fin : il ne compte plus.
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(37, 28, 29, 28, 30, 27, 28))))
        assertTrue(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(28, 37, 29, 28, 30, 27, 28))))
    }

    @Test
    fun `moins de trois cycles termines, pas de signal`() {
        assertEquals(emptyList<SignalMedical>(), detecter(historique(listOf(22, 40))))
        assertEquals(emptyList<SignalMedical>(), detecter(historique(emptyList())))
    }

    @Test
    fun `duree invraisemblable ignoree`() {
        // 70 jours : des règles oubliées, pas un cycle réel.
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(historique(listOf(28, 70, 29, 28))))
    }

    // Règle 2 : règles longues ou abondantes

    @Test
    fun `regles de 9 jours parmi les trois dernieres`() {
        val cycles = historique(listOf(28, 28, 28), regles = listOf(5, 9, 5, 5))
        assertTrue(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles))
    }

    @Test
    fun `regles de 8 jours ne comptent pas`() {
        val cycles = historique(listOf(28, 28, 28), regles = listOf(8, 8, 8, 5))
        assertFalse(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles))
    }

    @Test
    fun `regles longues du cycle en cours ignorees`() {
        val cycles = historique(listOf(28, 28, 28), regles = listOf(5, 5, 5, 10))
        assertFalse(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles, aujourdhui = cycles.last().debut.plusDays(12)))
    }

    @Test
    fun `flux tres abondant ou caillots sur deux des trois derniers cycles`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val deux = listOf(
            Journee(d[0].plusDays(1), flux = Flux.TresAbondant),
            Journee(d[2].plusDays(1), flux = Flux.Moyen, caillots = true),
        )
        assertTrue(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles, deux))
        val un = listOf(Journee(d[1].plusDays(1), flux = Flux.TresAbondant), Journee(d[1].plusDays(2), caillots = true))
        assertFalse(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles, un))
        val abondant = listOf(Journee(d[0].plusDays(1), flux = Flux.Abondant), Journee(d[1].plusDays(1), flux = Flux.Abondant))
        assertFalse(SignalMedical.ReglesLonguesOuAbondantes in detecter(cycles, abondant))
    }

    // Règle 3 : douleurs qui augmentent

    private fun douleurs(cycles: List<CycleSaisi>, niveaux: List<Int>, dernier: Antidouleur?): List<Journee> {
        val d = debuts(cycles)
        return niveaux.mapIndexed { i, n ->
            Journee(d[i].plusDays(1), intensiteDouleur = n, antidouleur = if (i == niveaux.lastIndex) dernier else null)
        }
    }

    @Test
    fun `douleur qui augmente et pas calmee`() {
        val cycles = historique(listOf(28, 28, 28))
        assertTrue(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(4, 5, 6), Antidouleur.Non)))
    }

    @Test
    fun `douleur forte des 7 sur 10 meme sans hausse`() {
        val cycles = historique(listOf(28, 28, 28))
        assertTrue(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(8, 8, 7), Antidouleur.Non)))
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(6, 6, 6), Antidouleur.Non)))
    }

    @Test
    fun `douleur calmee ou antidouleur pas pris, pas de signal`() {
        val cycles = historique(listOf(28, 28, 28))
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(4, 5, 8), Antidouleur.Oui)))
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(4, 5, 8), Antidouleur.PasPris)))
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, douleurs(cycles, listOf(4, 5, 8), null)))
    }

    @Test
    fun `douleur absente d'un cycle ou hors des regles, pas de signal`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val trou = listOf(
            Journee(d[0].plusDays(1), intensiteDouleur = 4),
            Journee(d[2].plusDays(1), intensiteDouleur = 8, antidouleur = Antidouleur.Non),
        )
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, trou))
        // Au milieu du deuxième cycle : ce ne sont pas des douleurs de règles.
        val horsRegles = trou + Journee(d[1].plusDays(14), intensiteDouleur = 6)
        assertFalse(SignalMedical.DouleursQuiAugmentent in detecter(cycles, horsRegles))
        val pendant = trou + Journee(d[1].plusDays(4), intensiteDouleur = 6)
        assertTrue(SignalMedical.DouleursQuiAugmentent in detecter(cycles, pendant))
    }

    // Règle 4 : humeur difficile en fin de cycle

    /** Fin de cycle difficile avant les règles du [regles], meilleure humeur après. */
    private fun finDifficile(regles: LocalDate, concentration: Concentration = Concentration.Oui, apres: Humeur = Humeur.Bien) = listOf(
        Journee(regles.minusDays(3), humeur = Humeur.Mal, emotions = setOf(Emotion.Irritable), concentration = concentration),
        Journee(regles.minusDays(2), humeur = Humeur.TresMal, emotions = setOf(Emotion.Triste)),
        Journee(regles.minusDays(1), humeur = Humeur.Moyen),
        Journee(regles.plusDays(2), humeur = apres),
    )

    @Test
    fun `humeur difficile deux fins de cycle de suite`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val journees = finDifficile(d[2]) + finDifficile(d[3])
        assertTrue(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, journees, aujourdhui = d[3].plusDays(5)))
    }

    @Test
    fun `une seule fin de cycle difficile, pas de signal`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val journees = finDifficile(d[1]) + finDifficile(d[3])
        assertFalse(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, journees, aujourdhui = d[3].plusDays(5)))
    }

    @Test
    fun `sans gene de concentration ou sans mieux apres, pas de signal`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val aujourdhui = d[3].plusDays(5)
        val sansConcentration = finDifficile(d[2]) + finDifficile(d[3], concentration = Concentration.UnPeu)
        assertFalse(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, sansConcentration, aujourdhui))
        val sansMieux = finDifficile(d[2]) + finDifficile(d[3], apres = Humeur.TresMal)
        assertFalse(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, sansMieux, aujourdhui))
        val unSeulJour = finDifficile(d[2]) + finDifficile(d[3]).filterNot { it.humeur == Humeur.TresMal }
        assertFalse(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, unSeulJour, aujourdhui))
    }

    @Test
    fun `humeur mal sans emotion difficile ne compte pas`() {
        val cycles = historique(listOf(28, 28, 28))
        val d = debuts(cycles)
        val joyeuse = finDifficile(d[3]).map { if (it.humeur == Humeur.TresMal) it.copy(emotions = setOf(Emotion.Joyeuse)) else it }
        assertFalse(SignalMedical.HumeurDifficileFinDeCycle in detecter(cycles, finDifficile(d[2]) + joyeuse, d[3].plusDays(5)))
    }

    // Règle 5 : retard

    @Test
    fun `retard de 8 jours apres la fourchette`() {
        val cycles = historique(listOf(28, 28, 28, 28, 28, 28))
        val etat = CalculateurCycle.etat(cycles, parametres, cycles.last().debut) as EtatCycle.Suivi
        val borne = etat.prochainesRegles.endInclusive
        assertFalse(SignalMedical.RetardDeRegles in detecter(cycles, aujourdhui = borne.plusDays(7)))
        assertTrue(SignalMedical.RetardDeRegles in detecter(cycles, aujourdhui = borne.plusDays(8)))
    }

    @Test
    fun `retard compte meme avec un seul cycle saisi`() {
        val cycles = historique(emptyList())
        val etat = CalculateurCycle.etat(cycles, parametres, cycles.last().debut) as EtatCycle.Suivi
        assertEquals(listOf(SignalMedical.RetardDeRegles), detecter(cycles, aujourdhui = etat.prochainesRegles.endInclusive.plusDays(8)))
    }

    // Modes et données

    @Test
    fun `grossesse ou pause coupent tous les signaux`() {
        val cycles = historique(listOf(22, 22, 22), regles = listOf(10, 10, 10, 5))
        val aujourdhui = cycles.last().debut.plusDays(60)
        assertEquals(
            listOf(SignalMedical.CyclesIrreguliers, SignalMedical.ReglesLonguesOuAbondantes, SignalMedical.RetardDeRegles),
            detecter(cycles, aujourdhui = aujourdhui),
        )
        assertEquals(emptyList<SignalMedical>(), detecter(cycles, aujourdhui = aujourdhui, mode = ModeSuivi.Grossesse))
        assertEquals(emptyList<SignalMedical>(), detecter(cycles, aujourdhui = aujourdhui, mode = ModeSuivi.Pause))
    }

    @Test
    fun `cinq signaux dans l'ordre`() {
        val cycles = historique(listOf(22, 22, 22), regles = listOf(9, 5, 5, 5))
        val d = debuts(cycles)
        val journees = douleurs(cycles, listOf(3, 5, 7), Antidouleur.Non) + finDifficile(d[2]) + finDifficile(d[3])
        val etat = CalculateurCycle.etat(cycles, parametres, d[3]) as EtatCycle.Suivi
        val aujourdhui = etat.prochainesRegles.endInclusive.plusDays(8)
        assertEquals(SignalMedical.entries, detecter(cycles, journees, aujourdhui))
    }

    @Test
    fun `sans aucune saisie, aucun signal`() {
        val aujourdhui = LocalDate.of(2026, 12, 1)
        assertEquals(emptyList<SignalMedical>(), SignauxMedicaux.detecter(emptyList(), emptyList(), EtatCycle.SansDonnees, aujourdhui))
    }

    @Test
    fun `saisies futures ignorees`() {
        val cycles = historique(listOf(22, 22, 22))
        // Aujourd'hui avant le dernier début : seuls deux cycles sont terminés.
        val aujourdhui = cycles.last().debut.minusDays(1)
        assertFalse(SignalMedical.CyclesIrreguliers in detecter(cycles, aujourdhui = aujourdhui))
    }
}
