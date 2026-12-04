package fr.agdc.cocooning.core.cycle.domaine

import java.time.LocalDate

/**
 * Affinage de la date d'ovulation par les signes que madame note (EF-CYC-05).
 *
 * Deux indices, du plus sûr au moins sûr :
 * - la montée de température : trois relevés de suite au-dessus des six précédents, le troisième
 *   d'au moins 0,2 °C ; l'ovulation est située la veille du premier relevé haut ;
 * - le premier test LH positif du cycle : l'ovulation suit le pic, elle est située le lendemain.
 *
 * Le résultat reste une estimation : il ne remplace ni un avis médical ni une contraception, et il
 * ne sert qu'à l'affichage chez madame (le résumé partagé n'en tient pas compte).
 */
object DetectionOvulation {

    /** Relevés de référence avant la montée. */
    const val RELEVES_AVANT = 6

    /** Relevés hauts de suite. */
    const val RELEVES_HAUTS = 3

    /** Écart minimal du dernier relevé haut, en centièmes de degré. */
    const val ECART_MIN = 20

    enum class Indice { Temperature, TestLh }

    data class Ovulation(val date: LocalDate, val indice: Indice)

    /**
     * Ovulation repérée dans le cycle qui commence le [debut] (et finit la veille de [finExclue],
     * ou aujourd'hui pour le cycle en cours), nulle si les signes ne suffisent pas.
     */
    fun detecter(journees: List<Journee>, debut: LocalDate, finExclue: LocalDate?): Ovulation? {
        val duCycle = journees
            .filter { !it.date.isBefore(debut) && (finExclue == null || it.date.isBefore(finExclue)) }
            .sortedBy { it.date }
        return parTemperature(duCycle) ?: parTestLh(duCycle)
    }

    private fun parTemperature(journees: List<Journee>): Ovulation? {
        val releves = journees.mapNotNull { j -> j.temperature?.let { j.date to it } }
        for (i in RELEVES_AVANT..releves.size - RELEVES_HAUTS) {
            val plafond = releves.subList(i - RELEVES_AVANT, i).maxOf { it.second }
            val hauts = releves.subList(i, i + RELEVES_HAUTS)
            if (hauts.all { it.second > plafond } && hauts.last().second >= plafond + ECART_MIN) {
                return Ovulation(hauts.first().first.minusDays(1), Indice.Temperature)
            }
        }
        return null
    }

    private fun parTestLh(journees: List<Journee>): Ovulation? =
        journees.firstOrNull { it.testLh == TestLh.Positif }?.let { Ovulation(it.date.plusDays(1), Indice.TestLh) }
}
