package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/*
 * Signaux à montrer à un médecin (EF-CYC-11, cahier des charges section 5.5).
 *
 * Des repères, jamais un diagnostic : l'application suggère doucement d'en parler. Tout est calculé
 * sur le téléphone de madame, à partir de son historique local ; aucun signal ne part chez monsieur,
 * au serveur ni dans une notification.
 */

/** Les situations de la section 5.5, dans l'ordre d'affichage. */
enum class SignalMedical {
    CyclesIrreguliers,
    ReglesLonguesOuAbondantes,
    DouleursQuiAugmentent,

    /** Possible trouble dysphorique prémenstruel : le mot n'est jamais affiché. */
    HumeurDifficileFinDeCycle,
    RetardDeRegles,
}

/**
 * Mode du suivi. Seul [Cycle] existe dans l'application pour l'instant ; grossesse et pause
 * coupent les signaux (sauf l'aide en cas de détresse, qui ne dépend pas du mode).
 */
enum class ModeSuivi { Cycle, Grossesse, Pause }

object SignauxMedicaux {

    /** En dessous, un cycle est très court (24 jours est encore habituel). */
    const val CYCLE_COURT = 24

    /** Au-dessus, un cycle est très long (38 jours est encore habituel). */
    const val CYCLE_LONG = 38

    /** Écart toléré entre le plus court et le plus long des derniers cycles. */
    const val ECART_MAX = 9

    /** Règles plus longues que ce nombre de jours. */
    const val REGLES_MAX = 8

    /** Douleur jugée forte d'emblée, sur 10. */
    const val DOULEUR_FORTE = 7

    /** Jours de retard au-delà de la fourchette prévue. */
    const val RETARD_MAX = 7

    /** Jours observés avant et après le début des règles pour l'humeur. */
    const val JOURS_AUTOUR_REGLES = 7

    private val EMOTIONS_DIFFICILES = setOf(Emotion.Triste, Emotion.Anxieuse, Emotion.Irritable, Emotion.Debordee)

    /**
     * Les signaux du jour [aujourdhui], dans l'ordre de [SignalMedical]. Seuls les cycles terminés
     * comptent, sauf pour le retard. Sans assez de données, la liste est vide.
     *
     * @param etat état du cycle aujourd'hui (pour la fourchette des prochaines règles).
     */
    fun detecter(
        historique: List<CycleSaisi>,
        journees: List<Journee>,
        etat: EtatCycle,
        aujourdhui: LocalDate,
        mode: ModeSuivi = ModeSuivi.Cycle,
    ): List<SignalMedical> {
        if (mode != ModeSuivi.Cycle) return emptyList()
        val cycles = historique.filter { !it.debut.isAfter(aujourdhui) }.sortedBy { it.debut }
        val termines = cycles.zipWithNext { a, b -> Termine(a, b.debut) }
        val parDate = journees.filter { !it.date.isAfter(aujourdhui) }.associateBy { it.date }
        val dureeRegles = (etat as? EtatCycle.Suivi)?.dureeReglesHabituelle?.jours ?: ParametresCycle.DUREE_REGLES_PAR_DEFAUT
        return buildList {
            if (cyclesIrreguliers(termines)) add(SignalMedical.CyclesIrreguliers)
            if (reglesLonguesOuAbondantes(termines, parDate)) add(SignalMedical.ReglesLonguesOuAbondantes)
            if (douleursQuiAugmentent(termines, parDate, dureeRegles)) add(SignalMedical.DouleursQuiAugmentent)
            if (humeurDifficile(termines, parDate)) add(SignalMedical.HumeurDifficileFinDeCycle)
            if (etat is EtatCycle.Suivi && etat.joursDeRetard > RETARD_MAX) add(SignalMedical.RetardDeRegles)
        }
    }

    /** Un cycle terminé : de son début à la veille de [suivant]. */
    private data class Termine(val cycle: CycleSaisi, val suivant: LocalDate) {
        val duree: Int get() = CalculateurCycle.joursEntre(cycle.debut, suivant)

        /** Durée plausible : hors de 15 à 60 jours, des règles ont sans doute été oubliées. */
        val plausible: Boolean get() = duree in CalculateurCycle.CYCLE_PLAUSIBLE

        fun jours(): Sequence<LocalDate> = generateSequence(cycle.debut) { it.plusDays(1) }.takeWhile { it.isBefore(suivant) }

        /** Jours de règles : jusqu'à la fin saisie, sinon la durée habituelle. */
        fun joursDeRegles(dureeHabituelle: Int): Sequence<LocalDate> {
            val fin = cycle.finRegles ?: cycle.debut.plusDays((dureeHabituelle - 1).toLong())
            return jours().takeWhile { !it.isAfter(fin) }
        }
    }

    /** Les 3 derniers cycles tous hors de 24 à 38 jours, ou plus de 9 jours d'écart sur les 6 derniers. */
    private fun cyclesIrreguliers(termines: List<Termine>): Boolean {
        val durees = termines.filter { it.plausible }.map { it.duree }
        val trois = durees.takeLast(3)
        if (trois.size == 3 && trois.all { it < CYCLE_COURT || it > CYCLE_LONG }) return true
        val six = durees.takeLast(CalculateurCycle.FENETRE)
        return six.size >= 3 && six.max() - six.min() > ECART_MAX
    }

    /** Des règles de plus de 8 jours parmi les 3 dernières, ou un flux très abondant (ou des caillots) sur 2 des 3 derniers cycles. */
    private fun reglesLonguesOuAbondantes(termines: List<Termine>, parDate: Map<LocalDate, Journee>): Boolean {
        val trois = termines.takeLast(3)
        val longues = trois.any { t ->
            t.cycle.finRegles?.let { CalculateurCycle.joursEntreInclus(t.cycle.debut, it) > REGLES_MAX } == true
        }
        val abondants = trois.count { t ->
            t.jours().any { d -> parDate[d]?.let { it.flux == Flux.TresAbondant || it.caillots } == true }
        }
        return longues || abondants >= 2
    }

    /**
     * Douleur pendant les règles des 3 derniers cycles, plus forte au dernier qu'au premier (ou d'au
     * moins 7 sur 10), et pas calmée par un antidouleur au moins une fois pendant le dernier.
     */
    private fun douleursQuiAugmentent(termines: List<Termine>, parDate: Map<LocalDate, Journee>, dureeRegles: Int): Boolean {
        val trois = termines.takeLast(3)
        if (trois.size < 3) return false
        val maxima = trois.map { t ->
            t.joursDeRegles(dureeRegles).mapNotNull { parDate[it]?.intensiteDouleur }.filter { it > 0 }.maxOrNull()
        }
        if (maxima.any { it == null }) return false
        val premier = maxima.first()!!
        val dernier = maxima.last()!!
        if (dernier <= premier && dernier < DOULEUR_FORTE) return false
        return trois.last().joursDeRegles(dureeRegles).any { parDate[it]?.antidouleur == Antidouleur.Non }
    }

    /**
     * Sur les 2 derniers cycles : dans les 7 jours avant les règles, au moins 2 jours « mal » ou
     * « très mal » avec une émotion difficile et au moins un « oui » à la concentration ; l'humeur
     * va mieux, en moyenne, dans les 7 jours qui suivent le début des règles.
     */
    private fun humeurDifficile(termines: List<Termine>, parDate: Map<LocalDate, Journee>): Boolean {
        val deux = termines.takeLast(2)
        return deux.size == 2 && deux.all { finDeCycleDifficile(it.suivant, parDate) }
    }

    private fun finDeCycleDifficile(regles: LocalDate, parDate: Map<LocalDate, Journee>): Boolean {
        val n = JOURS_AUTOUR_REGLES.toLong()
        val avant = (1..n).mapNotNull { parDate[regles.minusDays(it)] }
        val apres = (0 until n).mapNotNull { parDate[regles.plusDays(it)] }
        val joursDifficiles = avant.count { j ->
            (j.humeur == Humeur.Mal || j.humeur == Humeur.TresMal) && j.emotions.any { it in EMOTIONS_DIFFICILES }
        }
        if (joursDifficiles < 2) return false
        if (avant.none { it.concentration == Concentration.Oui }) return false
        val moyenneAvant = avant.mapNotNull { it.humeur?.niveau }.average()
        val moyenneApres = apres.mapNotNull { it.humeur?.niveau }.takeIf { it.isNotEmpty() }?.average() ?: return false
        return moyenneApres > moyenneAvant
    }
}
