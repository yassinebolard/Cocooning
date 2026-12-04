package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/*
 * Graphiques du cycle (EF-CYC-10) : durée des cycles, humeur, énergie et douleur au fil du temps.
 *
 * Tout se calcule sur le téléphone de madame à partir de son historique et de son journal.
 * Rien de ces séries ne part chez monsieur : elles ne font pas partie du résumé partagé (EF-CYC-12).
 */

/** Période affichée par les graphiques au jour le jour. */
enum class PeriodeGraphique(val jours: Int) { UnMois(30), TroisMois(90), SixMois(180) }

/** Une valeur notée un jour donné. */
data class PointJour(val date: LocalDate, val valeur: Int)

/**
 * Valeurs d'une réponse du questionnaire sur la période, de la plus ancienne à la plus récente.
 *
 * @param echelle bornes de la réponse (1 à 5 pour l'humeur, 0 à 10 pour la douleur).
 */
data class SerieJours(val points: List<PointJour>, val echelle: IntRange) {
    val vide: Boolean get() = points.isEmpty()

    /** Moyenne arrondie au dixième, nulle sans valeur. */
    val moyenne: Double? get() = if (points.isEmpty()) null else arrondiDixieme(points.map { it.valeur }.average())

    val minimum: Int? get() = points.minOfOrNull { it.valeur }
    val maximum: Int? get() = points.maxOfOrNull { it.valeur }

    /**
     * Morceaux de courbe : deux jours notés sont reliés seulement s'ils sont séparés d'au plus
     * [Evolution.ECART_RELIE] jours, pour ne pas inventer de tendance là où rien n'a été noté.
     */
    fun morceaux(): List<List<PointJour>> {
        val resultat = mutableListOf<MutableList<PointJour>>()
        points.forEach { point ->
            val dernier = resultat.lastOrNull()?.last()
            if (dernier != null && CalculateurCycle.joursEntre(dernier.date, point.date) <= Evolution.ECART_RELIE) {
                resultat.last() += point
            } else {
                resultat += mutableListOf(point)
            }
        }
        return resultat
    }
}

/**
 * Un cycle terminé (les règles suivantes sont saisies).
 *
 * @param retenu sa durée est plausible (15 à 60 jours) : elle compte dans la moyenne du graphique.
 */
data class DureeCycleGraphique(val debut: LocalDate, val jours: Int, val retenu: Boolean)

/**
 * Ce que montrent les graphiques.
 *
 * @param du premier jour de la période, inclus.
 * @param au dernier jour de la période (aujourd'hui), inclus.
 * @param durees les [Evolution.CYCLES_MONTRES] derniers cycles terminés, du plus ancien au plus récent.
 * @param moyenneDuree moyenne des durées retenues, arrondie au dixième.
 * @param regles jours de règles qui touchent la période, pour situer les courbes dans le cycle.
 */
data class EvolutionCycle(
    val periode: PeriodeGraphique,
    val du: LocalDate,
    val au: LocalDate,
    val durees: List<DureeCycleGraphique>,
    val moyenneDuree: Double?,
    val humeur: SerieJours,
    val energie: SerieJours,
    val douleur: SerieJours,
    val regles: List<ClosedRange<LocalDate>>,
)

object Evolution {

    /** Cycles terminés montrés dans le graphique des durées. */
    const val CYCLES_MONTRES = 12

    /** Écart maximal, en jours, entre deux jours notés reliés par la courbe. */
    const val ECART_RELIE = 3

    val ECHELLE_HUMEUR = 1..5
    val ECHELLE_ENERGIE = Journee.ENERGIE
    val ECHELLE_DOULEUR = Journee.INTENSITE

    /**
     * @param dureeRegles durée habituelle des règles, pour les règles dont la fin n'est pas saisie.
     */
    fun calculer(
        historique: List<CycleSaisi>,
        journees: List<Journee>,
        periode: PeriodeGraphique,
        aujourdhui: LocalDate,
        dureeRegles: Int = ParametresCycle().dureeRegles,
    ): EvolutionCycle {
        val du = aujourdhui.minusDays(periode.jours.toLong() - 1)
        val dansPeriode = journees
            .filter { !it.date.isBefore(du) && !it.date.isAfter(aujourdhui) }
            .sortedBy { it.date }

        fun serie(echelle: IntRange, valeur: (Journee) -> Int?) = SerieJours(
            points = dansPeriode.mapNotNull { j -> valeur(j)?.takeIf { it in echelle }?.let { PointJour(j.date, it) } },
            echelle = echelle,
        )

        val cycles = historique.filter { !it.debut.isAfter(aujourdhui) }.sortedBy { it.debut }
        val durees = cycles.zipWithNext { a, b ->
            val jours = CalculateurCycle.joursEntre(a.debut, b.debut)
            DureeCycleGraphique(a.debut, jours, jours in CalculateurCycle.CYCLE_PLAUSIBLE)
        }.takeLast(CYCLES_MONTRES)
        val retenues = durees.filter { it.retenu }.map { it.jours }

        val regles = cycles.mapNotNull { c ->
            val fin = c.finRegles ?: c.debut.plusDays(dureeRegles.toLong() - 1)
            val finBornee = minOf(fin, aujourdhui)
            if (finBornee.isBefore(du) || finBornee.isBefore(c.debut)) null else maxOf(c.debut, du)..finBornee
        }

        return EvolutionCycle(
            periode = periode,
            du = du,
            au = aujourdhui,
            durees = durees,
            moyenneDuree = if (retenues.isEmpty()) null else arrondiDixieme(retenues.average()),
            humeur = serie(ECHELLE_HUMEUR) { it.humeur?.niveau },
            energie = serie(ECHELLE_ENERGIE) { it.energie },
            douleur = serie(ECHELLE_DOULEUR) { it.intensiteDouleur },
            regles = regles,
        )
    }
}

private fun arrondiDixieme(valeur: Double): Double = Math.round(valeur * 10) / 10.0
