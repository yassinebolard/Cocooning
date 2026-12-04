package fr.agdc.cocooning.core.cycle.partage

import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.Phase
import fr.agdc.cocooning.core.cycle.domaine.ProjetBebe
import fr.agdc.cocooning.core.cycle.domaine.ReglesPrevues
import fr.agdc.cocooning.core.profil.PeriodePartagee
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import java.time.LocalDate

/**
 * Le résumé filtré envoyé à monsieur (EF-CYC-12), construit sur le téléphone de madame à partir
 * de l'état du jour seulement, jamais de l'historique. Ce qui n'est pas coché ne part pas.
 */
object ResumePartage {
    /**
     * Nul quand madame ne partage rien : le résumé est alors effacé chez monsieur. Sans aucune
     * saisie, le résumé est vide (rien à montrer, mais le partage est actif).
     */
    fun construire(
        etat: EtatCycle,
        reglages: ReglagesPartageCycle,
        projetBebe: Boolean = false,
        aujourdhui: LocalDate = LocalDate.now(),
    ): ResumeCycle? {
        if (!reglages.actif) return null
        val suivi = etat as? EtatCycle.Suivi ?: return ResumeCycle()
        // Fenêtre fertile : seulement en projet bébé et si madame la partage (EF-CYC-15).
        val fertilite = if (reglages.fertilite && projetBebe) ProjetBebe.jours(suivi, aujourdhui) else null
        val phase = if (reglages.phase) suivi.phase.partagee(reglages.ovulation) else null
        // Fourchette passée : « d'un jour à l'autre », jamais un nombre de jours de retard.
        val enRetard = suivi.joursDeRetard > 0
        val plage = suivi.prochainesRegles.takeIf { reglages.regles && !enRetard }
        // Agenda de monsieur (EF-CAL-06), accord à part. Seulement les règles pas encore commencées
        // selon la prévision : un jour prévu déjà passé trahirait un retard.
        val agenda = if (reglages.reglesAgenda) {
            ReglesPrevues.periodes(suivi, aujourdhui)
                .filter { it.start.isAfter(aujourdhui) }
                .map { PeriodePartagee(it.start.toEpochDay(), it.endInclusive.toEpochDay()) }
        } else {
            emptyList()
        }
        return ResumeCycle(
            phase = phase,
            conseil = phase != null && phase !in reglages.conseilsCoupes,
            reglesDu = plage?.start?.toEpochDay(),
            reglesAu = plage?.endInclusive?.toEpochDay(),
            reglesImminentes = reglages.regles && enRetard,
            fertileDu = fertilite?.fenetre?.start?.toEpochDay(),
            fertileAu = fertilite?.fenetre?.endInclusive?.toEpochDay(),
            favorableDu = fertilite?.favorables?.start?.toEpochDay(),
            favorableAu = fertilite?.favorables?.endInclusive?.toEpochDay(),
            reglesPrevues = agenda,
        )
    }

    /** Sans le partage de l'ovulation, ces jours restent la fin de la phase folliculaire. */
    fun Phase.partagee(ovulation: Boolean): PhasePartagee = when (this) {
        Phase.Menstruelle -> PhasePartagee.Menstruelle
        Phase.Folliculaire -> PhasePartagee.Folliculaire
        Phase.Ovulatoire -> if (ovulation) PhasePartagee.Ovulatoire else PhasePartagee.Folliculaire
        Phase.Luteale -> PhasePartagee.Luteale
    }
}
