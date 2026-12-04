package fr.agdc.cocooning.feature.cycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.cycle.domaine.CalculateurCycle
import fr.agdc.cocooning.core.cycle.domaine.Detresse
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.PartageJour
import fr.agdc.cocooning.core.cycle.domaine.Question
import fr.agdc.cocooning.core.cycle.domaine.Questionnaire
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

sealed interface QuestionnaireUiState {
    data object Chargement : QuestionnaireUiState

    /**
     * @param questions celles du jour, selon la phase de ce jour-là (EF-CYC-07).
     * @param derniereTemperature dernière température notée avant ce jour, point de départ du compteur.
     */
    data class Pret(
        val date: LocalDate,
        val aujourdhui: LocalDate,
        val questions: List<Question>,
        val journee: Journee,
        val reglages: ReglagesQuestionnaire,
        val derniereTemperature: Int?,
        val erreur: String? = null,
        /** Prénom du partenaire, nul si personne n'a rejoint l'espace. */
        val partenaire: String? = null,
        /** Le partage est proposé : jour d'aujourd'hui avec au moins un besoin ou une émotion partageable. */
        val partageable: Boolean = false,
        /** Annonce du dernier envoi, nulle avant. */
        val envoye: String? = null,
        /** Carte du 3114 montrée après « Terminé » (section 5.5), à la place des questions. */
        val aide3114: Boolean = false,
    ) : QuestionnaireUiState

    data class Erreur(val message: String) : QuestionnaireUiState
}

/**
 * Questionnaire d'un jour (EF-CYC-06 à 08). Chaque touche est enregistrée aussitôt : fermer
 * l'écran ou passer ne perd rien.
 *
 * @param date jour à noter, aujourd'hui si nul. Un jour futur est ramené à aujourd'hui.
 */
class QuestionnaireViewModel(private val dependances: DependancesCycle, date: LocalDate?) : ViewModel() {

    private val journal = dependances.journal
    private val brouillon = MutableStateFlow<Journee?>(null)
    private val erreur = MutableStateFlow<String?>(null)
    private val ecriture = Mutex()
    private val envoye = MutableStateFlow<String?>(null)
    private val aide3114 = MutableStateFlow(false)

    val etat: StateFlow<QuestionnaireUiState> = combine(
        dependances.jours,
        dependances.depot.historique(),
        dependances.depot.parametres(),
        journal.reglages(),
        combine(journal.journees(), brouillon, erreur, dependances.partage.partenaire, combine(envoye, aide3114, ::Pair)) { a, b, c, d, e ->
            Suite(a, b, c, d, e.first, e.second)
        },
    ) { aujourdhui, historique, parametres, reglages, (journees, enCours, message, partenaire, annonce, aide) ->
        val jour = date?.takeUnless { it.isAfter(aujourdhui) } ?: aujourdhui
        val enregistree = journees.firstOrNull { it.date == jour }
        val journee = enCours?.takeIf { it.date == jour } ?: enregistree ?: Journee(jour)
        val etatCycle = CalculateurCycle.etat(historique, parametres, jour)
        QuestionnaireUiState.Pret(
            date = jour,
            aujourdhui = aujourdhui,
            questions = Questionnaire.questions(etatCycle, reglages, journee, jour),
            journee = journee,
            reglages = reglages,
            derniereTemperature = journees.lastOrNull { it.date.isBefore(jour) && it.temperature != null }?.temperature,
            erreur = message,
            partenaire = partenaire,
            partageable = jour == aujourdhui && PartageJour.envoi(journee, avecHumeur = true, le = 0) != null,
            envoye = annonce,
            aide3114 = aide,
        ) as QuestionnaireUiState
    }
        .catch { emit(QuestionnaireUiState.Erreur(MESSAGE_CHARGEMENT)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuestionnaireUiState.Chargement)

    /** Change une réponse ; l'écran la montre tout de suite, l'écriture suit. */
    fun modifier(changement: (Journee) -> Journee) {
        val pret = etat.value as? QuestionnaireUiState.Pret ?: return
        val nouvelle = changement(brouillon.value?.takeIf { it.date == pret.date } ?: pret.journee).bornee()
        brouillon.value = nouvelle
        enregistrer(nouvelle)
    }

    /** « Passer » : le jour est marqué, le rappel du jour se tait (EF-CYC-08). */
    fun passer(apres: () -> Unit) {
        val pret = etat.value as? QuestionnaireUiState.Pret ?: return
        val passee = (brouillon.value?.takeIf { it.date == pret.date } ?: pret.journee).copy(passee = true)
        brouillon.value = passee
        enregistrer(passee, apres)
    }

    private fun enregistrer(journee: Journee, apres: (() -> Unit)? = null) {
        viewModelScope.launch {
            ecriture.withLock {
                try {
                    journal.enregistrer(journee)
                    erreur.value = null
                    apres?.invoke()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    erreur.value = MESSAGE_ECHEC
                }
            }
        }
    }

    /**
     * Envoie les besoins du jour, et les émotions si [avecHumeur] (section 5.4, « Partage »).
     * Seulement sur la touche de madame ; rien d'autre du questionnaire ne part.
     */
    fun partager(avecHumeur: Boolean) {
        val pret = etat.value as? QuestionnaireUiState.Pret ?: return
        if (pret.date != pret.aujourdhui) return
        val envoi = PartageJour.envoi(pret.journee, avecHumeur, dependances.horloge.millis()) ?: return
        viewModelScope.launch {
            try {
                dependances.partage.envoyer(envoi)
                envoye.value = annonceEnvoi(pret.partenaire)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                erreur.value = MESSAGE_ECHEC
            }
        }
    }

    /**
     * Attend la fin des écritures en cours avant de fermer. Si les réponses évoquent une détresse
     * importante, la carte du 3114 s'affiche d'abord (une fois par jour au plus) ; fermer la carte
     * ferme ensuite l'écran.
     */
    fun terminer(apres: () -> Unit) {
        if (aide3114.value) {
            apres()
            return
        }
        viewModelScope.launch {
            ecriture.withLock { }
            if (montrerAide3114()) aide3114.value = true else apres()
        }
    }

    /** Calcul sur le téléphone seulement : aucune réponse ne sort pour cette vérification. */
    private suspend fun montrerAide3114(): Boolean = try {
        val pret = etat.value as? QuestionnaireUiState.Pret
        if (pret == null) {
            false
        } else {
            val journees = journal.journees().first().filter { it.date != pret.date } + pret.journee
            val declenchee = Detresse.declenchee(journees, pret.date)
            if (Detresse.aMontrer(declenchee, journal.detresseVueLe(), pret.aujourdhui)) {
                journal.noterDetresseVue(pret.aujourdhui)
                true
            } else {
                false
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    companion object {
        const val MESSAGE_CHARGEMENT = "Le questionnaire n'a pas pu se charger. Réessaie dans un instant."

        fun fabrique(dependances: DependancesCycle, date: LocalDate?): ViewModelProvider.Factory = viewModelFactory {
            initializer { QuestionnaireViewModel(dependances, date) }
        }
    }
}

private data class Suite(
    val journees: List<Journee>,
    val brouillon: Journee?,
    val erreur: String?,
    val partenaire: String?,
    val envoye: String?,
    val aide3114: Boolean,
)

/** Réglages du questionnaire (rappel, pause, signes d'ovulation), enregistrés à chaque changement. */
class ReglagesQuestionnaireViewModel(private val dependances: DependancesCycle) : ViewModel() {

    val reglages: StateFlow<ReglagesQuestionnaire?> = dependances.journal.reglages()
        .catch { emit(ReglagesQuestionnaire()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _erreur = MutableStateFlow<String?>(null)
    val erreur: StateFlow<String?> = _erreur

    fun modifier(changement: (ReglagesQuestionnaire) -> ReglagesQuestionnaire) {
        viewModelScope.launch {
            try {
                val actuels = dependances.journal.reglages().first()
                dependances.journal.enregistrerReglages(changement(actuels))
                _erreur.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _erreur.value = MESSAGE_ECHEC
            }
        }
    }

    companion object {
        fun fabrique(dependances: DependancesCycle): ViewModelProvider.Factory = viewModelFactory {
            initializer { ReglagesQuestionnaireViewModel(dependances) }
        }
    }
}
