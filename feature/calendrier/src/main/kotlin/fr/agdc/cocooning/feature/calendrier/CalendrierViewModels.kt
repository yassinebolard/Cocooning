package fr.agdc.cocooning.feature.calendrier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.agenda.ReglagesAgenda
import fr.agdc.cocooning.core.agenda.domaine.BrouillonEvenement
import fr.agdc.cocooning.core.agenda.domaine.CouleurEvenement
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.Frequence
import fr.agdc.cocooning.core.agenda.domaine.Horaire
import fr.agdc.cocooning.core.agenda.domaine.Occurrence
import fr.agdc.cocooning.core.agenda.domaine.Occurrences
import fr.agdc.cocooning.core.agenda.domaine.Participants
import fr.agdc.cocooning.core.agenda.domaine.ReglesDansAgenda
import fr.agdc.cocooning.core.agenda.telephone.AgendaDuTelephone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Les quatre vues de EF-CAL-01. */
enum class VueCalendrier(val libelle: String) {
    Mois("Mois"),
    Semaine("Semaine"),
    Jour("Jour"),
    Liste("Liste"),
}

sealed interface CalendrierUiState {
    data object Chargement : CalendrierUiState

    /**
     * @param occurrences celles de la période affichée (le mois entier et ses bords pour la vue
     *   Mois), Cocooning et agendas du téléphone mêlés, triées.
     * @param libelles « Moi », un prénom ou « Nous deux » pour chaque occurrence Cocooning.
     */
    data class Pret(
        val vue: VueCalendrier,
        val jour: LocalDate,
        val aujourdhui: LocalDate,
        val occurrences: List<Occurrence>,
        val libelles: Map<String, String>,
    ) : CalendrierUiState {
        fun du(jour: LocalDate): List<Occurrence> = occurrences.filter { it.touche(jour) }
    }

    data object Erreur : CalendrierUiState
}

/** Navigation dans le calendrier : vue, jour choisi, fenêtre lue. */
data class Position(val vue: VueCalendrier, val jour: LocalDate) {
    /** Fenêtre [début, fin[ à lire pour cette vue. */
    fun fenetre(aujourdhui: LocalDate): Pair<LocalDate, LocalDate> = when (vue) {
        VueCalendrier.Mois -> {
            val premier = jour.withDayOfMonth(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            premier to premier.plusWeeks(6)
        }
        VueCalendrier.Semaine -> jour.lundi().let { it to it.plusWeeks(1) }
        VueCalendrier.Jour -> jour to jour.plusDays(1)
        VueCalendrier.Liste -> aujourdhui to aujourdhui.plusDays(JOURS_LISTE)
    }

    fun suivante(sens: Int): Position = when (vue) {
        VueCalendrier.Mois -> copy(jour = jour.plusMonths(sens.toLong()).withDayOfMonth(1))
        VueCalendrier.Semaine -> copy(jour = jour.plusWeeks(sens.toLong()))
        VueCalendrier.Jour -> copy(jour = jour.plusDays(sens.toLong()))
        VueCalendrier.Liste -> this
    }

    companion object {
        /** La vue Liste montre les 60 jours à venir. */
        const val JOURS_LISTE = 60L
    }
}

fun LocalDate.lundi(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Onglet Calendrier (EF-CAL-01, 04). */
class CalendrierViewModel(private val dependances: DependancesCalendrier, aujourdhui: LocalDate = LocalDate.now()) : ViewModel() {
    private val position = MutableStateFlow(Position(VueCalendrier.Mois, aujourdhui))

    /** Occurrences lues dans les agendas du téléphone pour la fenêtre affichée (EF-CAL-04). */
    private val externes = MutableStateFlow<List<Occurrence>>(emptyList())

    /**
     * Règles prévues (EF-CAL-06) : les siennes si madame les a mises dans son calendrier, et chez
     * monsieur celles qu'une partenaire a accepté de partager.
     */
    private val cycle = combine(
        dependances.reglesPrevues,
        dependances.reglages.reglages,
        dependances.cycleDisponible,
        dependances.reglesPartagees,
    ) { periodes, r, dispo, partagees ->
        ((if (r.reglesCycle && dispo) periodes else emptyList()) + partagees).distinct()
    }

    private val horsCocooning = combine(externes, cycle) { tel, periodes -> tel to periodes }

    val etat: StateFlow<CalendrierUiState> =
        combine(dependances.depot.evenements(), position, dependances.jours, dependances.partenaire, horsCocooning) { evenements, pos, jour, partenaire, (tel, periodes) ->
            val (de, a) = pos.fenetre(jour)
            val zone = dependances.zone()
            val cocooning = Occurrences.entre(evenements, de.atStartOfDay(), a.atStartOfDay(), zone)
            val moi = dependances.moi()
            val libelles = cocooning.mapNotNull { occ -> libelleParticipants(occ.participants, moi, partenaire)?.let { occ.cle to it } }.toMap()
            val regles = ReglesDansAgenda.occurrences(periodes, de.atStartOfDay(), a.atStartOfDay())
            val autres = tel.filter { it.debut < a.atStartOfDay() && it.fin > de.atStartOfDay() }
            CalendrierUiState.Pret(pos.vue, pos.jour, jour, (cocooning + autres + regles).sortedWith(Occurrences.ordre), libelles)
                as CalendrierUiState
        }
            .catch { emit(CalendrierUiState.Erreur) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendrierUiState.Chargement)

    init {
        viewModelScope.launch {
            combine(position, dependances.reglages.reglages, dependances.jours) { p, r, j -> Triple(p, r, j) }.collect { (p, r, j) -> lireTelephone(p, r, j) }
        }
    }

    fun choisirVue(vue: VueCalendrier) = position.update { it.copy(vue = vue) }

    fun choisirJour(jour: LocalDate) = position.update { it.copy(jour = jour) }

    /** Période précédente (-1) ou suivante (+1). */
    fun deplacer(sens: Int) = position.update { it.suivante(sens) }

    fun revenirAujourdhui() = viewModelScope.launch { position.update { it.copy(jour = dependances.jours.first()) } }

    /** Retour sur l'écran : un agenda du téléphone a pu changer, ou l'autorisation être donnée. */
    fun rafraichir() = viewModelScope.launch {
        lireTelephone(position.value, dependances.reglages.lire(), dependances.jours.first())
    }

    private suspend fun lireTelephone(p: Position, reglages: ReglagesAgenda, aujourdhui: LocalDate) {
        val (de, a) = p.fenetre(aujourdhui)
        externes.value = withContext(Dispatchers.IO) {
            dependances.telephone.occurrences(reglages.agendasImportes, de.atStartOfDay(), a.atStartOfDay(), dependances.zone())
        }
    }

    companion object {
        fun fabrique(dependances: DependancesCalendrier): ViewModelProvider.Factory = viewModelFactory {
            initializer { CalendrierViewModel(dependances) }
        }
    }
}

/** Ce que l'écran d'édition modifie, avant « Enregistrer ». */
data class SaisieEvenement(
    val titre: String = "",
    val lieu: String = "",
    val journee: Boolean = false,
    val premierJour: LocalDate,
    val dernierJour: LocalDate = premierJour,
    val heureDebut: LocalTime = LocalTime.of(10, 0),
    val heureFin: LocalTime = LocalTime.of(11, 0),
    val frequence: Frequence = Frequence.Aucune,
    val rappelMinutes: Int? = null,
    val couleur: CouleurEvenement = CouleurEvenement.parDefaut,
    val participants: List<String> = listOf(Participants.TOUS),
    val prive: Boolean = false,
) {
    val debut: LocalDateTime get() = premierJour.atTime(heureDebut)
    val fin: LocalDateTime get() = dernierJour.atTime(heureFin)

    /** Ce qui empêche d'enregistrer, en quelques mots ; nul si tout va bien. */
    val probleme: String?
        get() = when {
            titre.isBlank() -> "Titre manquant"
            journee && dernierJour < premierJour -> "Fin avant le début"
            !journee && fin < debut -> "Fin avant le début"
            else -> null
        }

    fun versBrouillon(zone: java.time.ZoneId): BrouillonEvenement = BrouillonEvenement(
        titre = titre,
        lieu = lieu,
        horaire = if (journee) Horaire.journees(premierJour, dernierJour, zone) else Horaire.heures(debut, fin, zone),
        frequence = frequence,
        rappelMinutes = rappelMinutes,
        couleur = couleur,
        participants = participants,
        prive = prive,
    )

    /** Changer le début décale la fin d'autant : la durée reste la même. */
    fun avecDebut(jour: LocalDate, heure: LocalTime): SaisieEvenement {
        val duree = java.time.Duration.between(debut, fin).coerceAtLeast(java.time.Duration.ZERO)
        val jours = java.time.temporal.ChronoUnit.DAYS.between(premierJour, dernierJour).coerceAtLeast(0)
        val nouveauDebut = jour.atTime(heure)
        val nouvelleFin = nouveauDebut.plus(duree)
        return if (journee) {
            copy(premierJour = jour, dernierJour = jour.plusDays(jours), heureDebut = heure)
        } else {
            copy(premierJour = jour, heureDebut = heure, dernierJour = nouvelleFin.toLocalDate(), heureFin = nouvelleFin.toLocalTime())
        }
    }

    companion object {
        fun depuis(evenement: Evenement, zone: java.time.ZoneId): SaisieEvenement {
            val h = evenement.horaire
            val base = SaisieEvenement(
                titre = evenement.titre,
                lieu = evenement.lieu,
                journee = h.journee,
                premierJour = h.premierJour,
                dernierJour = h.dernierJour,
                frequence = evenement.frequence,
                rappelMinutes = evenement.rappelMinutes,
                couleur = evenement.couleur,
                participants = evenement.participants,
                prive = evenement.prive,
            )
            if (h.journee) return base
            // Les heures s'affichent dans le fuseau de ce téléphone.
            val debut = h.debutDansSonFuseau().withZoneSameInstant(zone).toLocalDateTime()
            val fin = LocalDateTime.parse(h.fin).atZone(java.time.ZoneId.of(h.fuseau)).withZoneSameInstant(zone).toLocalDateTime()
            return base.copy(premierJour = debut.toLocalDate(), heureDebut = debut.toLocalTime(), dernierJour = fin.toLocalDate(), heureFin = fin.toLocalTime())
        }
    }
}

sealed interface EvenementUiState {
    data object Chargement : EvenementUiState

    /** @param nouveau vrai pour une création. */
    data class Pret(val saisie: SaisieEvenement, val nouveau: Boolean, val partenaire: Membre?, val moi: String) : EvenementUiState

    /** Supprimé sur l'autre téléphone pendant qu'il était ouvert. */
    data object Supprime : EvenementUiState
}

/** Création et modification d'un évènement (EF-CAL-02). */
class EvenementViewModel(
    private val dependances: DependancesCalendrier,
    private val id: String?,
    jourPropose: LocalDate?,
) : ViewModel() {
    private val saisie = MutableStateFlow<SaisieEvenement?>(if (id == null) nouvelle(jourPropose ?: LocalDate.now()) else null)
    private val _enCours = MutableStateFlow(false)
    val enCours: StateFlow<Boolean> = _enCours.asStateFlow()

    val etat: StateFlow<EvenementUiState> = combine(saisie, dependances.partenaire) { s, partenaire ->
        when {
            s != null -> EvenementUiState.Pret(s, id == null, partenaire, dependances.moi())
            else -> EvenementUiState.Chargement
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EvenementUiState.Chargement)

    private val _supprime = MutableStateFlow(false)
    val supprime: StateFlow<Boolean> = _supprime.asStateFlow()

    init {
        if (id != null) {
            viewModelScope.launch {
                val evenement = dependances.depot.evenement(id).first()
                if (evenement == null) _supprime.value = true else saisie.value = SaisieEvenement.depuis(evenement, dependances.zone())
            }
        }
    }

    fun modifier(changement: (SaisieEvenement) -> SaisieEvenement) = saisie.update { it?.let(changement) }

    /** Enregistre, puis [ensuite] avec le message à annoncer. */
    fun enregistrer(ensuite: (String) -> Unit) {
        val s = saisie.value ?: return
        if (s.probleme != null || _enCours.value) return
        _enCours.value = true
        viewModelScope.launch {
            val brouillon = s.versBrouillon(dependances.zone())
            if (id == null) dependances.depot.creer(brouillon) else dependances.depot.modifier(id, brouillon)
            _enCours.value = false
            ensuite(if (id == null) "Évènement ajouté." else "Évènement modifié.")
        }
    }

    fun supprimer(ensuite: () -> Unit) {
        val cible = id ?: return
        viewModelScope.launch {
            dependances.depot.supprimer(cible)
            ensuite()
        }
    }

    private fun nouvelle(jour: LocalDate): SaisieEvenement {
        // Aujourd'hui : l'heure pleine suivante ; un autre jour : 10 h.
        val maintenant = LocalTime.now()
        val debut = if (jour == LocalDate.now() && maintenant.hour < 23) LocalTime.of(maintenant.hour + 1, 0) else LocalTime.of(10, 0)
        return SaisieEvenement(premierJour = jour, heureDebut = debut, heureFin = debut.plusHours(1).takeIf { it > debut } ?: LocalTime.of(23, 59))
    }

    companion object {
        fun fabrique(dependances: DependancesCalendrier, id: String?, jour: LocalDate?): ViewModelProvider.Factory = viewModelFactory {
            initializer { EvenementViewModel(dependances, id, jour) }
        }
    }
}

/** État de l'écran « Agenda du téléphone » (EF-CAL-03 et 04). */
data class AgendaTelephoneUiState(
    val cycleDisponible: Boolean = false,
    val autorise: Boolean = false,
    val ecriture: Boolean = false,
    val reglages: ReglagesAgenda = ReglagesAgenda(),
    val agendas: List<AgendaDuTelephone> = emptyList(),
)

class AgendaTelephoneViewModel(private val dependances: DependancesCalendrier) : ViewModel() {
    private val autorisations = MutableStateFlow(lireAutorisations())

    val etat: StateFlow<AgendaTelephoneUiState> = combine(dependances.reglages.reglages, autorisations, dependances.cycleDisponible) { r, a, cycle ->
        AgendaTelephoneUiState(cycleDisponible = cycle, autorise = a.first, ecriture = a.second, reglages = r, agendas = a.third)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgendaTelephoneUiState())

    /** Après une demande d'autorisation, ou au retour sur l'écran. */
    fun relire() {
        viewModelScope.launch {
            autorisations.value = withContext(Dispatchers.IO) { lireAutorisations() }
            dependances.copieChangee()
        }
    }

    fun copie(active: Boolean) = viewModelScope.launch {
        dependances.reglages.copieTelephone(active)
        dependances.copieChangee()
    }

    /** Mes règles prévues dans le calendrier de ce téléphone seulement (EF-CAL-06). */
    fun reglesCycle(active: Boolean) = viewModelScope.launch {
        dependances.reglages.reglesCycle(active)
        dependances.copieChangee()
    }

    fun importer(agenda: Long, importe: Boolean) = viewModelScope.launch { dependances.reglages.importer(agenda, importe) }

    private fun lireAutorisations() = Triple(
        dependances.telephone.peutLire(),
        dependances.telephone.peutEcrire(),
        dependances.telephone.agendas(),
    )

    companion object {
        fun fabrique(dependances: DependancesCalendrier): ViewModelProvider.Factory = viewModelFactory {
            initializer { AgendaTelephoneViewModel(dependances) }
        }
    }
}
