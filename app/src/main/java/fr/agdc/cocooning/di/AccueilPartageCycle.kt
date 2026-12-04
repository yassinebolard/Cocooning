package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.designsystem.components.PhaseCycle
import fr.agdc.cocooning.feature.accueil.ResumeCycle as CycleAccueil

/**
 * La carte du cycle de sa partenaire sur l'accueil de monsieur (EF-CYC-12) : seulement sa phase
 * et ses prochaines règles, si elle les partage. Jamais l'agenda ni la fenêtre fertile, qui
 * restent dans l'onglet Cycle. Nulle quand elle ne partage rien de cela.
 */
internal fun cartePartageCycle(etat: EtatProfils): CycleAccueil.Partage? {
    val (membre, resume) = etat.resumesCycle.entries.firstOrNull { it.key in etat.autres } ?: return null
    val prenom = etat.autres[membre]?.prenom ?: return null
    val phase = resume.phase?.versDesign()
    val regles = resume.fourchette
    if (phase == null && regles == null && !resume.reglesImminentes) return null
    return CycleAccueil.Partage(prenom, phase, regles, resume.reglesImminentes)
}

private fun PhasePartagee.versDesign(): PhaseCycle = when (this) {
    PhasePartagee.Menstruelle -> PhaseCycle.Menstruelle
    PhasePartagee.Folliculaire -> PhaseCycle.Folliculaire
    PhasePartagee.Ovulatoire -> PhaseCycle.Ovulatoire
    PhasePartagee.Luteale -> PhaseCycle.Luteale
}
