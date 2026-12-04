package fr.agdc.cocooning.feature.cycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.cycle.domaine.Bilan
import fr.agdc.cocooning.core.cycle.domaine.BilanCycles
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.DetectionOvulation
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.domaine.EtatCycle
import fr.agdc.cocooning.core.cycle.domaine.ModePause
import fr.agdc.cocooning.core.cycle.domaine.PauseSuivi
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import fr.agdc.cocooning.core.cycle.domaine.SignauxMedicaux
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** États de l'onglet Cycle. */
sealed interface CycleUiState {
    data object Chargement : CycleUiState

    /** Madame n'a pas encore fait la saisie du premier lancement (EF-CYC-02). */
    data object PremiereSaisie : CycleUiState

    /**
     * @param etat état du cycle aujourd'hui.
     * @param bilan historique et moyennes, recalculés à chaque correction.
     */
    data class Pret(
        val aujourdhui: LocalDate,
        val etat: EtatCycle,
        val bilan: BilanCycles,
        val parametres: ParametresCycle,
        /** Questionnaire du jour, nul s'il n'est pas commencé. */
        val jourNote: Journee? = null,
        val reglagesQuestionnaire: ReglagesQuestionnaire = ReglagesQuestionnaire(),
        /** Ovulation du cycle en cours repérée par les signes, seulement si madame les note. */
        val ovulationSignes: DetectionOvulation.Ovulation? = null,
        /** Signaux à montrer à un médecin (EF-CYC-11), vides s'il n'y en a pas ou si madame les a masqués. */
        val signaux: List<SignalMedical> = emptyList(),
    ) : CycleUiState

    data class Erreur(val message: String) : CycleUiState
}

/** Vue d'ensemble du cycle : état du jour, moyennes et historique à corriger. */
class CycleViewModel(private val dependances: DependancesCycle) : ViewModel() {

    val etat: StateFlow<CycleUiState> = combine(
        dependances.jours,
        dependances.depot.historique(),
        dependances.depot.parametresDeclares(),
        combine(dependances.journal.journees(), dependances.journal.signauxMasques(), ::Pair),
        dependances.journal.reglages(),
    ) { aujourdhui, historique, declares, (journees, masques), reglages ->
        if (declares == null) {
            CycleUiState.PremiereSaisie
        } else {
            val etat = CalculateurCycle.etat(historique, declares, aujourdhui)
            val signaux = SignauxMedicaux.detecter(historique, journees, etat, aujourdhui)
            CycleUiState.Pret(
                aujourdhui = aujourdhui,
                etat = etat,
                bilan = Bilan.calculer(historique, declares, aujourdhui),
                parametres = declares,
                jourNote = journees.firstOrNull { it.date == aujourdhui },
                reglagesQuestionnaire = reglages,
                ovulationSignes = (etat as? EtatCycle.Suivi)
                    ?.takeIf { reglages.signesOvulation }
                    ?.let { DetectionOvulation.detecter(journees, it.debut, null) },
                signaux = signaux.takeUnless { it.toSet() == masques }.orEmpty(),
            )
        }
    }
        .catch { emit(CycleUiState.Erreur("Ton suivi n'a pas pu se charger. Réessaie dans un instant.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CycleUiState.Chargement)

    /** « Masquer » : la carte des signaux reste cachée tant que la liste ne change pas. */
    fun masquerSignaux() {
        val pret = etat.value as? CycleUiState.Pret ?: return
        if (pret.signaux.isEmpty()) return
        viewModelScope.launch {
            try {
                dependances.journal.masquerSignaux(pret.signaux.toSet())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Rien de grave : la carte reste affichée.
            }
        }
    }

    /** Active ou coupe le mode « projet bébé » (EF-CYC-15). */
    fun projetBebe(actif: Boolean) {
        viewModelScope.launch { dependances.depot.changerProjetBebe(actif) }
    }

    /** Met le suivi en pause (EF-CYC-14), ou le reprend avec [mode] nul. */
    fun changerPause(mode: ModePause?) {
        val pret = etat.value as? CycleUiState.Pret ?: return
        viewModelScope.launch { dependances.depot.changerPause(mode?.let { PauseSuivi(it, pret.aujourdhui) }) }
    }

    companion object {
        fun fabrique(dependances: DependancesCycle): ViewModelProvider.Factory = viewModelFactory {
            initializer { CycleViewModel(dependances) }
        }
    }
}
