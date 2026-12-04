package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Partage du cycle (EF-CYC-12, EF-NTF-01 et 03). Les données du cycle restent sur le téléphone de
 * madame ; seul un résumé filtré, construit sur son téléphone selon ses réglages, part chez
 * monsieur par la messagerie Signal. Jamais l'historique, les durées ni la contraception.
 */

/** La phase telle que monsieur la voit. */
@Serializable
enum class PhasePartagee { Menstruelle, Folliculaire, Ovulatoire, Luteale }

/**
 * Ce que madame partage, donnée par donnée. Tout est coupé par défaut : rien ne part sans son
 * choix.
 *
 * @param phase la phase du jour.
 * @param ovulation la période d'ovulation, à part : coupée, ces jours sont montrés comme la fin
 *   de la phase folliculaire, qui dure jusqu'à l'ovulation (cahier, section 5.2).
 * @param regles la fourchette des prochaines règles, jamais un nombre de jours de retard.
 * @param conseilsCoupes phases dont madame a relu et coupé le conseil (section 5.3).
 * @param fertilite la fenêtre fertile et les jours favorables, seulement en mode « projet bébé »
 *   (EF-CYC-15).
 * @param reglesAgenda les prochaines règles prévues écrites dans l'agenda de monsieur (EF-CAL-06),
 *   un accord à part : coupé, aucune de ces dates ne part.
 */
@Serializable
data class ReglagesPartageCycle(
    val phase: Boolean = false,
    val ovulation: Boolean = false,
    val regles: Boolean = false,
    val conseilsCoupes: Set<PhasePartagee> = emptySet(),
    val fertilite: Boolean = false,
    val reglesAgenda: Boolean = false,
) {
    val actif: Boolean get() = phase || regles || fertilite || reglesAgenda
}

/** Une période de jours, du premier au dernier compris, en jours depuis 1970. */
@Serializable
data class PeriodePartagee(val du: Long, val au: Long) {
    val jours: ClosedRange<LocalDate> get() = LocalDate.ofEpochDay(du)..LocalDate.ofEpochDay(au)
}

/**
 * Le résumé que reçoit monsieur. Les dates sont des jours depuis 1970 (`LocalDate.toEpochDay`).
 *
 * @param phase nulle si madame ne la partage pas, ou si elle n'a encore rien saisi.
 * @param conseil madame laisse le conseil de cette phase s'afficher.
 * @param reglesDu début de la fourchette des prochaines règles, nul si non partagée.
 * @param reglesImminentes la fourchette est passée : « d'un jour à l'autre », sans dates.
 * @param fertileDu fenêtre fertile estimée (projet bébé, EF-CYC-15), nulle si non partagée.
 * @param favorableDu jours les plus favorables, dans la fenêtre.
 * @param reglesPrevues prochaines règles prévues pour son agenda (EF-CAL-06), vide si non partagées.
 */
@Serializable
data class ResumeCycle(
    val phase: PhasePartagee? = null,
    val conseil: Boolean = false,
    val reglesDu: Long? = null,
    val reglesAu: Long? = null,
    val reglesImminentes: Boolean = false,
    val fertileDu: Long? = null,
    val fertileAu: Long? = null,
    val favorableDu: Long? = null,
    val favorableAu: Long? = null,
    val reglesPrevues: List<PeriodePartagee> = emptyList(),
) {
    val fourchette: ClosedRange<LocalDate>?
        get() = if (reglesDu != null && reglesAu != null) LocalDate.ofEpochDay(reglesDu)..LocalDate.ofEpochDay(reglesAu) else null

    val fenetreFertile: ClosedRange<LocalDate>?
        get() = if (fertileDu != null && fertileAu != null) LocalDate.ofEpochDay(fertileDu)..LocalDate.ofEpochDay(fertileAu) else null

    val joursFavorables: ClosedRange<LocalDate>?
        get() = if (favorableDu != null && favorableAu != null) LocalDate.ofEpochDay(favorableDu)..LocalDate.ofEpochDay(favorableAu) else null

    /** Rien à montrer : partage actif mais pas encore de données. */
    val vide: Boolean
        get() = phase == null && fourchette == null && !reglesImminentes && fenetreFertile == null && reglesPrevues.isEmpty()
}

/**
 * Ce que madame a envoyé en dernier.
 *
 * @param resume nul pour un partage coupé (le résumé a été effacé chez monsieur).
 * @param appareils appareils des destinataires qui l'ont reçu : un nouveau téléphone de monsieur
 *   le reçoit à la synchro suivante.
 */
@Serializable
data class EnvoiCycle(val resume: ResumeCycle?, val appareils: Set<String> = emptySet())

/**
 * Ce que monsieur veut recevoir, réglé sur son téléphone (EF-NTF-04).
 *
 * @param joursAvantRegles délai de l'alerte avant les règles prévues (EF-NTF-03), nul pour aucune alerte.
 */
@Serializable
data class AlertesCycle(
    val changementPhase: Boolean = true,
    val joursAvantRegles: Int? = 2,
) {
    companion object {
        val DELAIS = listOf(1, 2, 3, 5)
    }
}

/** Conseils de phase à monsieur (cahier, section 5.3), relus et coupables un par un par madame. */
object ConseilsCycle {
    fun conseil(phase: PhasePartagee, prenom: String): String = when (phase) {
        PhasePartagee.Menstruelle ->
            "Les règles de $prenom ont commencé. Une bouillotte, un thé chaud ou prendre en charge le dîner peut l'aider."
        PhasePartagee.Folliculaire ->
            "L'énergie de $prenom revient souvent dans cette période. Bon moment pour proposer une sortie."
        PhasePartagee.Ovulatoire -> "Période d'ovulation estimée pour $prenom."
        PhasePartagee.Luteale ->
            "$prenom entre dans la seconde moitié de son cycle. Patience, écoute et petites attentions sont souvent appréciées."
    }

    /** Phrase sans conseil, quand madame a coupé celui de la phase. */
    fun sansConseil(phase: PhasePartagee, prenom: String): String = "$prenom est en ${nom(phase)}."

    fun nom(phase: PhasePartagee): String = when (phase) {
        PhasePartagee.Menstruelle -> "phase menstruelle"
        PhasePartagee.Folliculaire -> "phase folliculaire"
        PhasePartagee.Ovulatoire -> "phase ovulatoire"
        PhasePartagee.Luteale -> "phase lutéale"
    }

    /** Texte de la notification de phase (EF-NTF-01). */
    fun notificationPhase(resume: ResumeCycle, prenom: String): String? {
        val phase = resume.phase ?: return null
        return if (resume.conseil) conseil(phase, prenom) else sansConseil(phase, prenom)
    }

    /**
     * Alerte avant les règles (EF-NTF-03) : « Les règles de Alex sont attendues dans 2 à 4 jours. »
     * Nulle quand la fourchette n'est pas partagée ou déjà commencée.
     */
    fun alerteRegles(resume: ResumeCycle, prenom: String, aujourdhui: LocalDate): String? {
        val plage = resume.fourchette ?: return null
        val du = ChronoUnit.DAYS.between(aujourdhui, plage.start)
        val au = ChronoUnit.DAYS.between(aujourdhui, plage.endInclusive)
        if (du < 0) return null
        val quand = when {
            du == 0L -> "à partir d'aujourd'hui"
            du == au -> if (du == 1L) "demain" else "dans $du jours"
            du == 1L -> "à partir de demain"
            else -> "dans $du à $au jours"
        }
        val conseil = if (resume.conseil) " Patience, écoute et petites attentions sont souvent appréciées." else ""
        return "Les règles de $prenom sont attendues $quand.$conseil"
    }

    /** L'alerte est due aujourd'hui : on est à [delai] jours ou moins du début de la fourchette. */
    fun alerteDue(resume: ResumeCycle, delai: Int?, aujourdhui: LocalDate): Boolean {
        val debut = resume.fourchette?.start ?: return false
        if (delai == null) return false
        val dans = ChronoUnit.DAYS.between(aujourdhui, debut)
        return dans in 0..delai.toLong()
    }
}
