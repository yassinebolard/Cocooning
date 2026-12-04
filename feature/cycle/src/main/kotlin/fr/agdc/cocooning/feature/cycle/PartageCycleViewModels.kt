package fr.agdc.cocooning.feature.cycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.cycle.partage.ResumePartage
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.PhasePartagee
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.ResumeCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.changerAlertesCycle
import fr.agdc.cocooning.core.profil.changerPartageCycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Ce que madame partage avec son partenaire (EF-CYC-12), au-dessus de l'onglet Cycle. */
@Serializable
data object PartageCycleCle : NavKey

/**
 * Ce dont le partage du cycle a besoin, fourni par l'application.
 *
 * @param demanderSynchro fait partir le nouveau résumé au plus tôt.
 */
class DependancesPartageCycle(
    val cycle: DependancesCycle,
    val profils: MagasinProfils,
    val demanderSynchro: () -> Unit,
)

/**
 * @param partenaire prénom de l'homme de l'espace qui reçoit le résumé, nul s'il n'a pas encore rejoint.
 * @param apercu exactement ce qu'il voit, nul si rien n'est partagé.
 */
data class PartageCycleUi(
    val aujourdhui: LocalDate,
    val reglages: ReglagesPartageCycle,
    val partenaire: String?,
    val apercu: ResumeCycle?,
    val prenom: String,
    /** Mode « projet bébé » actif : la fenêtre fertile peut se partager (EF-CYC-15). */
    val projetBebe: Boolean = false,
)

/** Réglages du partage chez madame. Chaque changement est enregistré et part tout de suite. */
class PartageCycleViewModel(private val dependances: DependancesPartageCycle) : ViewModel() {
    private val depot = dependances.cycle.depot

    val etat: StateFlow<PartageCycleUi?> = combine<LocalDate, List<CycleSaisi>, ParametresCycle, EtatProfils, PartageCycleUi?>(
        dependances.cycle.jours,
        depot.historique(),
        depot.parametres(),
        dependances.profils.etat,
    ) { aujourdhui, historique, parametres, profils ->
        val etatCycle = CalculateurCycle.etat(historique, parametres, aujourdhui)
        PartageCycleUi(
            aujourdhui = aujourdhui,
            reglages = profils.partageCycle,
            partenaire = profils.autres.values.firstOrNull { it.sexe == Sexe.Homme }?.prenom,
            apercu = ResumePartage.construire(etatCycle, profils.partageCycle, parametres.projetBebe, aujourdhui),
            prenom = profils.moi?.prenom.orEmpty().ifBlank { "Toi" },
            projetBebe = parametres.projetBebe,
        )
    }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun partagerPhase(oui: Boolean) = changer { it.copy(phase = oui, ovulation = it.ovulation && oui) }

    fun partagerOvulation(oui: Boolean) = changer { it.copy(ovulation = oui && it.phase) }

    fun partagerRegles(oui: Boolean) = changer { it.copy(regles = oui) }

    fun partagerFertilite(oui: Boolean) = changer { it.copy(fertilite = oui) }

    /** Accord à part : coupé, les jours déjà écrits dans son agenda en sont retirés. */
    fun partagerReglesAgenda(oui: Boolean) = changer { it.copy(reglesAgenda = oui) }

    fun conseil(phase: PhasePartagee, actif: Boolean) = changer {
        it.copy(conseilsCoupes = if (actif) it.conseilsCoupes - phase else it.conseilsCoupes + phase)
    }

    /** Coupe tout d'un geste : le résumé est effacé chez lui à la synchro suivante. */
    fun toutCouper() = changer { ReglagesPartageCycle(conseilsCoupes = it.conseilsCoupes) }

    private fun changer(transformation: (ReglagesPartageCycle) -> ReglagesPartageCycle) {
        viewModelScope.launch {
            val avant = dependances.profils.etat.first().partageCycle
            val apres = transformation(avant)
            if (apres == avant) return@launch
            dependances.profils.changerPartageCycle(apres)
            dependances.demanderSynchro()
        }
    }

    companion object {
        fun fabrique(dependances: DependancesPartageCycle): ViewModelProvider.Factory = viewModelFactory {
            initializer { PartageCycleViewModel(dependances) }
        }
    }
}

/** Le résumé d'une partenaire, nul si elle ne partage rien. */
data class ResumeRecu(val prenom: String, val resume: ResumeCycle?)

data class ResumesRecusUi(
    val aujourdhui: LocalDate,
    val resumes: List<ResumeRecu>,
    val alertes: AlertesCycle,
)

/**
 * Onglet Cycle d'un homme : les résumés reçus et ses propres réglages de notification. Ne touche
 * jamais au dépôt du cycle, pour ne pas créer de base chez lui (EF-ONB-07).
 *
 * @param jours date du jour, réémise à minuit.
 */
class ResumesRecusViewModel(
    private val profils: MagasinProfils,
    jours: Flow<LocalDate>,
) : ViewModel() {

    val etat: StateFlow<ResumesRecusUi?> = combine(jours, profils.etat) { aujourdhui, etat ->
        ResumesRecusUi(
            aujourdhui = aujourdhui,
            resumes = etat.autres.filterValues { it.sexe == Sexe.Femme }
                .map { (membre, profil) -> ResumeRecu(profil.prenom, etat.resumesCycle[membre]) },
            alertes = etat.alertesCycle,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun prevenirPhase(oui: Boolean) = changer { it.copy(changementPhase = oui) }

    /** Nul pour aucune alerte avant les règles. */
    fun delaiAvantRegles(jours: Int?) = changer { it.copy(joursAvantRegles = jours) }

    private fun changer(transformation: (AlertesCycle) -> AlertesCycle) {
        viewModelScope.launch { profils.changerAlertesCycle(transformation(profils.etat.map { it.alertesCycle }.first())) }
    }

    companion object {
        fun fabrique(profils: MagasinProfils, jours: Flow<LocalDate>): ViewModelProvider.Factory = viewModelFactory {
            initializer { ResumesRecusViewModel(profils, jours) }
        }
    }
}
