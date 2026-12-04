package fr.agdc.cocooning.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.agdc.cocooning.core.profil.EcransCycle
import fr.agdc.cocooning.core.profil.ProtectionCaptures
import fr.agdc.cocooning.designsystem.Dimens
import fr.agdc.cocooning.designsystem.EcranProtege
import fr.agdc.cocooning.designsystem.components.LoadingState
import fr.agdc.cocooning.di.ConteneurApp
import fr.agdc.cocooning.feature.cycle.ActionsPartageCycle
import fr.agdc.cocooning.feature.cycle.PartageCycleViewModel
import fr.agdc.cocooning.feature.cycle.RappelPointDuJourRoute
import fr.agdc.cocooning.feature.cycle.ReglagesQuestionnaireViewModel
import fr.agdc.cocooning.feature.cycle.ReglagesAlertesCycleContenu
import fr.agdc.cocooning.feature.cycle.ReglagesPartageCycleContenu
import fr.agdc.cocooning.feature.cycle.ResumesRecusViewModel

/*
 * Les blocs de réglages du cycle, branchés à leurs ViewModels, pour les écrans qui les montrent
 * ailleurs que dans l'onglet Cycle : configuration guidée (EF-ONB-14 et 15) et Réglages >
 * Notifications. Les mêmes composants que l'onglet Cycle, jamais une copie.
 */

/** Ce que madame partage de son cycle (EF-CYC-12). */
@Composable
internal fun PartageCycleIntegre(conteneur: ConteneurApp) {
    // L'aperçu montre la phase du jour : mêmes règles de capture que l'onglet Cycle (ENF-SEC-08).
    val profils by conteneur.etatProfils.collectAsStateWithLifecycle()
    EcranProtege(ProtectionCaptures.cycleProtege(EcransCycle.mode(profils.moi, profils.autres), profils.captures))
    val vm: PartageCycleViewModel = viewModel(factory = PartageCycleViewModel.fabrique(conteneur.dependancesPartageCycle))
    val etat by vm.etat.collectAsStateWithLifecycle()
    val ui = etat
    if (ui == null) {
        LoadingState(Modifier.padding(Dimens.Space5))
    } else {
        ReglagesPartageCycleContenu(
            etat = ui,
            actions = ActionsPartageCycle(
                onPhase = vm::partagerPhase,
                onOvulation = vm::partagerOvulation,
                onRegles = vm::partagerRegles,
                onFertilite = vm::partagerFertilite,
                onReglesAgenda = vm::partagerReglesAgenda,
                onConseil = vm::conseil,
                onToutCouper = vm::toutCouper,
            ),
        )
    }
}

/** Ce que monsieur veut recevoir du cycle de sa partenaire (EF-NTF-01 et 03). */
@Composable
internal fun AlertesCycleIntegrees(conteneur: ConteneurApp) {
    val vm: ResumesRecusViewModel = viewModel(factory = ResumesRecusViewModel.fabrique(conteneur.profilsAffiches, conteneur.jours))
    val etat by vm.etat.collectAsStateWithLifecycle()
    val alertes = etat?.alertes ?: return
    ReglagesAlertesCycleContenu(alertes = alertes, onPrevenirPhase = vm::prevenirPhase, onDelai = vm::delaiAvantRegles)
}

/** Le rappel du questionnaire de madame et son heure (EF-NTF-04), le même que dans l'onglet Cycle. */
@Composable
internal fun PointDuJourIntegre(conteneur: ConteneurApp) {
    val vm: ReglagesQuestionnaireViewModel = viewModel(factory = ReglagesQuestionnaireViewModel.fabrique(conteneur.dependancesCycle))
    RappelPointDuJourRoute(vm)
}
