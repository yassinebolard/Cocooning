package fr.agdc.cocooning.feature.configuration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.profil.nomPartenaire
import fr.agdc.cocooning.core.profil.EcransCycle
import fr.agdc.cocooning.core.profil.EtapesConfiguration
import fr.agdc.cocooning.core.profil.ModeCycle
import fr.agdc.cocooning.core.profil.PlageSilence
import fr.agdc.cocooning.core.profil.ReglagesCaptures
import fr.agdc.cocooning.core.profil.EcranVerrouille
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesMessagerie
import fr.agdc.cocooning.core.profil.changerCaptures
import fr.agdc.cocooning.core.profil.changerReactionRapide
import fr.agdc.cocooning.core.profil.changerNotifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** L'écran Réglages, ouvert depuis l'accueil (EF-ONB-19). */
@Serializable
data object ReglagesCle : NavKey

/** Réglages > Notifications (EF-NTF-04). */
@Serializable
data object NotificationsCle : NavKey

/** Réglages > S.O.S : les vérifications du téléphone (EF-ONB-16). */
@Serializable
data object SosReglagesCle : NavKey

/** Réglages > Verrouillage (EF-CPT-07). */
@Serializable
data object VerrouReglagesCle : NavKey

/** Réglages > Captures d'écran (ENF-SEC-08). */
@Serializable
data object CapturesReglagesCle : NavKey

/** Réglages > Messages : réaction du double tap. */
@Serializable
data object MessagesReglagesCle : NavKey

/**
 * @param restantes étapes de la configuration guidée pas encore validées.
 * @param carteConfiguration la carte « Terminer la configuration » est due sur l'accueil.
 * @param modeCycle ce que ce téléphone a à régler du cycle.
 * @param partenaire prénom de l'autre membre, nul tant qu'il n'a pas rejoint.
 */
data class ReglagesUi(
    val charge: Boolean = false,
    val restantes: Int = 0,
    val carteConfiguration: Boolean = false,
    val configurationTerminee: Boolean = false,
    val notifications: ReglagesNotifications = ReglagesNotifications(),
    val modeCycle: ModeCycle = ModeCycle.Aucun,
    val partenaire: String? = null,
    val applicablesSos: List<VerificationSos> = emptyList(),
    val sosManquantes: Set<VerificationSos> = emptySet(),
    /** Réglages du fabricant pas encore cochés : comptés dans le résumé, sans alerte rouge (illisibles). */
    val sosMarqueRestants: Int = 0,
    val captures: ReglagesCaptures = ReglagesCaptures(),
    val messagerie: ReglagesMessagerie = ReglagesMessagerie(),
)

/**
 * L'état des réglages vu de l'accueil (cartes de rappel) et des écrans Réglages, Notifications et
 * S.O.S. Les écritures vont au même endroit que celles de la configuration guidée.
 */
class ReglagesViewModel(private val dependances: DependancesConfiguration) : ViewModel() {
    private val sos = MutableStateFlow(dependances.sos.manquantes())
    private val sosMarque = MutableStateFlow(dependances.sos.restantsMarque())

    val etat: StateFlow<ReglagesUi> = combine(
        dependances.profils.etat,
        dependances.sauvegardeFaite,
        sos,
        sosMarque,
    ) { lu, sauvegarde, manquantes, marqueRestants ->
        val etapes = EtapesConfiguration.pour(lu.moi, lu.autres, sauvegarde)
        ReglagesUi(
            charge = true,
            restantes = EtapesConfiguration.restantes(etapes, lu.configuration).size,
            carteConfiguration = EtapesConfiguration.carteDue(lu.configuration),
            configurationTerminee = lu.configuration?.terminee == true,
            notifications = lu.notifications,
            modeCycle = EcransCycle.mode(lu.moi, lu.autres),
            partenaire = lu.nomPartenaire(),
            applicablesSos = dependances.sos.applicables,
            sosManquantes = manquantes,
            sosMarqueRestants = marqueRestants,
            captures = lu.captures,
            messagerie = lu.messagerie,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReglagesUi())

    /** Au retour dans l'appli : un réglage d'Android a pu changer. */
    fun relireSos() {
        sos.value = dependances.sos.manquantes()
        sosMarque.value = dependances.sos.restantsMarque()
    }

    fun notifierMessages(oui: Boolean) = notifications { it.copy(messages = oui) }

    fun notifierReactions(oui: Boolean) = notifications { it.copy(reactions = oui) }

    fun notifierHumeur(oui: Boolean) = notifications { it.copy(humeur = oui) }

    fun notifierCalendrier(oui: Boolean) = notifications { it.copy(calendrier = oui) }

    fun notifierNotes(oui: Boolean) = notifications { it.copy(notes = oui) }

    fun changerEcranVerrouille(choix: EcranVerrouille) = notifications { it.copy(ecranVerrouille = choix) }

    fun changerHeureCycle(minutes: Int) = notifications { it.copy(heureCycle = minutes) }

    fun changerSilence(transformation: (PlageSilence) -> PlageSilence) =
        notifications { it.copy(silence = transformation(it.silence)) }

    fun bloquerCapturesCycle(oui: Boolean) {
        viewModelScope.launch {
            dependances.profils.changerCaptures(dependances.profils.lire().captures.copy(bloquerCycle = oui))
        }
    }

    fun changerReactionRapide(emoji: String) {
        viewModelScope.launch { dependances.profils.changerReactionRapide(emoji) }
    }

    private fun notifications(transformation: (ReglagesNotifications) -> ReglagesNotifications) {
        viewModelScope.launch { dependances.profils.changerNotifications(transformation) }
    }

    companion object {
        fun fabrique(dependances: DependancesConfiguration): ViewModelProvider.Factory = viewModelFactory {
            initializer { ReglagesViewModel(dependances) }
        }
    }
}
