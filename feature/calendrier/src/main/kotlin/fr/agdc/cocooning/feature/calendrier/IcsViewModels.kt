package fr.agdc.cocooning.feature.calendrier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.Occurrences
import fr.agdc.cocooning.core.agenda.domaine.ReglesDansAgenda
import fr.agdc.cocooning.core.agenda.ics.AnalyseurIcs
import fr.agdc.cocooning.core.agenda.ics.ErreurIcs
import fr.agdc.cocooning.core.agenda.ics.EvenementIcs
import fr.agdc.cocooning.core.agenda.ics.FichiersIcs
import fr.agdc.cocooning.core.agenda.ics.GenerateurIcs
import fr.agdc.cocooning.core.agenda.ics.ResultatIcs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate

/** Période proposée à l'export, à partir d'aujourd'hui ; [Tout] reprend aussi le passé. */
enum class PeriodeExport(val libelle: String, val mois: Long?) {
    TroisMois("3 mois", 3),
    UnAn("1 an", 12),
    Tout("Tout", null),
}

/**
 * @param evenements ceux de la période, dans l'ordre de leur prochaine occurrence.
 * @param exclus décochés par l'utilisateur.
 * @param cycleDisponible des règles prévues s'affichent dans ce calendrier : le choix est proposé.
 * @param avecCycle les ajouter au fichier ; coupé par défaut, jamais retenu d'une fois sur l'autre.
 */
data class ExportIcsUiState(
    val periode: PeriodeExport = PeriodeExport.TroisMois,
    val evenements: List<Evenement> = emptyList(),
    val exclus: Set<String> = emptySet(),
    val cycleDisponible: Boolean = false,
    val avecCycle: Boolean = false,
    val charge: Boolean = false,
) {
    val choisis: List<Evenement> get() = evenements.filterNot { it.id in exclus }
    val vide: Boolean get() = choisis.isEmpty() && !(avecCycle && cycleDisponible)
}

/** Export .ics (EF-CAL-07) : des évènements choisis d'une période, vers un fichier. */
class ExportIcsViewModel(private val dependances: DependancesCalendrier) : ViewModel() {
    private val choix = MutableStateFlow(ExportIcsUiState())

    /** Mêmes règles que le calendrier : les siennes si elle les y a mises, et celles partagées avec monsieur. */
    private val cycle = combine(
        dependances.reglesPrevues,
        dependances.reglages.reglages,
        dependances.cycleDisponible,
        dependances.reglesPartagees,
    ) { periodes, r, dispo, partagees -> ((if (r.reglesCycle && dispo) periodes else emptyList()) + partagees).distinct() }

    private var periodesCycle: List<ClosedRange<LocalDate>> = emptyList()

    val etat: StateFlow<ExportIcsUiState> =
        combine(choix, dependances.depot.evenements(), dependances.jours, cycle) { c, evenements, aujourdhui, periodes ->
            val dans = dansPeriode(evenements, c.periode, aujourdhui)
            periodesCycle = periodes.filter { c.periode.mois == null || (it.endInclusive >= aujourdhui && it.start < aujourdhui.plusMonths(c.periode.mois)) }
            c.copy(evenements = dans, cycleDisponible = periodesCycle.isNotEmpty(), charge = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportIcsUiState())

    fun periode(p: PeriodeExport) = choix.update { it.copy(periode = p, exclus = emptySet()) }

    fun basculer(id: String) = choix.update { it.copy(exclus = if (id in it.exclus) it.exclus - id else it.exclus + id) }

    fun tout(coche: Boolean) = choix.update { c -> c.copy(exclus = if (coche) emptySet() else etat.value.evenements.map { it.id }.toSet()) }

    fun cycle(avec: Boolean) = choix.update { it.copy(avecCycle = avec) }

    /** Le texte du fichier, nul s'il n'y a rien à exporter. */
    fun texte(): String? {
        val e = etat.value
        if (e.vide) return null
        val regles = if (e.avecCycle && e.cycleDisponible) ReglesDansAgenda.evenements(periodesCycle, dependances.zone()) else emptyList()
        return GenerateurIcs.generer(e.choisis + regles, Instant.now())
    }

    private fun dansPeriode(evenements: List<Evenement>, periode: PeriodeExport, aujourdhui: LocalDate): List<Evenement> {
        val mois = periode.mois ?: return evenements.sortedBy { it.horaire.premierJour }
        val de = aujourdhui.atStartOfDay()
        val a = aujourdhui.plusMonths(mois).atStartOfDay()
        return evenements.mapNotNull { e -> Occurrences.entre(e, de, a, dependances.zone()).firstOrNull()?.let { e to it.debut } }
            .sortedBy { it.second }
            .map { it.first }
    }

    companion object {
        fun fabrique(dependances: DependancesCalendrier): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExportIcsViewModel(dependances) }
        }
    }
}

/** Un évènement du fichier dans l'aperçu : déjà dans le calendrier, ou à ajouter si [choisi]. */
data class LigneImport(val evenement: EvenementIcs, val dejaLa: Boolean, val choisi: Boolean)

sealed interface ImportIcsUiState {
    data object Chargement : ImportIcsUiState

    data class Erreur(val message: String) : ImportIcsUiState

    /** @param prive destination : ce téléphone seulement, ou le calendrier commun. */
    data class Pret(val lignes: List<LigneImport>, val ignores: Int, val prive: Boolean = false, val enCours: Boolean = false) : ImportIcsUiState {
        val aAjouter: Int get() = lignes.count { it.choisi && !it.dejaLa }
    }
}

/**
 * Import .ics (EF-CAL-07) : le fichier est lu sur le téléphone, montré, puis seuls les évènements
 * cochés sont ajoutés. Un évènement déjà importé (même UID) n'est jamais ajouté deux fois.
 *
 * @param lire lit le fichier choisi (hors fil principal) ; peut lever [FichiersIcs.FichierTropGros].
 */
class ImportIcsViewModel(private val dependances: DependancesCalendrier, private val lire: suspend () -> String) : ViewModel() {
    private val _etat = MutableStateFlow<ImportIcsUiState>(ImportIcsUiState.Chargement)
    val etat: StateFlow<ImportIcsUiState> = _etat.asStateFlow()

    init {
        viewModelScope.launch { charger() }
    }

    private suspend fun charger() {
        val texte = try {
            withContext(Dispatchers.IO) { lire() }
        } catch (_: FichiersIcs.FichierTropGros) {
            _etat.value = ImportIcsUiState.Erreur(ErreurIcs.TropGros.message)
            return
        } catch (_: Exception) {
            _etat.value = ImportIcsUiState.Erreur(ErreurIcs.Illisible.message)
            return
        }
        when (val lu = withContext(Dispatchers.Default) { AnalyseurIcs.analyser(texte, dependances.zone()) }) {
            is ResultatIcs.Echec -> _etat.value = ImportIcsUiState.Erreur(lu.erreur.message)
            is ResultatIcs.Lu -> {
                val existants = dependances.depot.evenements().first().map { it.id }.toSet()
                val lignes = lu.evenements
                    .sortedBy { it.brouillon.horaire.premierJour }
                    .map { LigneImport(it, dejaLa = it.id in existants, choisi = it.id !in existants) }
                _etat.value = ImportIcsUiState.Pret(lignes, lu.ignores)
            }
        }
    }

    fun basculer(id: String) = modifier { p ->
        p.copy(lignes = p.lignes.map { if (it.evenement.id == id && !it.dejaLa) it.copy(choisi = !it.choisi) else it })
    }

    fun prive(prive: Boolean) = modifier { it.copy(prive = prive) }

    /** Ajoute les évènements cochés, puis [ensuite] avec le message à annoncer. */
    fun importer(ensuite: (String) -> Unit) {
        val p = _etat.value as? ImportIcsUiState.Pret ?: return
        if (p.enCours || p.aAjouter == 0) return
        _etat.value = p.copy(enCours = true)
        viewModelScope.launch {
            var ajoutes = 0
            p.lignes.filter { it.choisi && !it.dejaLa }.forEach { ligne ->
                if (dependances.depot.importer(ligne.evenement.id, ligne.evenement.brouillon.copy(prive = p.prive))) ajoutes++
            }
            ensuite(
                when (ajoutes) {
                    0 -> "Déjà dans le calendrier."
                    1 -> "1 évènement ajouté."
                    else -> "$ajoutes évènements ajoutés."
                },
            )
        }
    }

    private fun modifier(changement: (ImportIcsUiState.Pret) -> ImportIcsUiState.Pret) =
        _etat.update { (it as? ImportIcsUiState.Pret)?.takeUnless { p -> p.enCours }?.let(changement) ?: it }

    companion object {
        fun fabrique(dependances: DependancesCalendrier, lire: suspend () -> String): ViewModelProvider.Factory = viewModelFactory {
            initializer { ImportIcsViewModel(dependances, lire) }
        }
    }
}
