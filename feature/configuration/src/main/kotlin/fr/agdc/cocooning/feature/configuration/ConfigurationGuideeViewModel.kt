package fr.agdc.cocooning.feature.configuration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.profil.nomPartenaire
import fr.agdc.cocooning.core.profil.AlertesCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration
import fr.agdc.cocooning.core.profil.EtapesConfiguration
import fr.agdc.cocooning.core.profil.EtatConfiguration
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.ReglagesNotifications
import fr.agdc.cocooning.core.profil.ReglagesPartageCycle
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.changerNotifications
import fr.agdc.cocooning.core.profil.modifierConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * La configuration guidée ouverte depuis l'appli : carte de l'accueil ou Réglages (EF-ONB-17).
 *
 * @param depuisDebut refaire toutes les étapes ; sinon reprise à la première non faite.
 */
@Serializable
data class ConfigurationGuideeCle(val depuisDebut: Boolean = false) : NavKey

/**
 * Ce que la configuration guidée demande à l'appli.
 *
 * @param sauvegardeFaite une sauvegarde de la clé existe (EF-CPT-08).
 * @param portee portée de l'application : l'assistant quitté sans « Plus tard » (onglet changé)
 *   s'enregistre comme fermé après la fin de son ViewModel.
 * @param resumeVerrou l'état du verrou de l'appli en 1 à 3 mots, pour le récapitulatif.
 */
class DependancesConfiguration(
    val profils: MagasinProfils,
    val sauvegardeFaite: Flow<Boolean>,
    val sos: VerificateurSos,
    val portee: CoroutineScope,
    val resumeVerrou: Flow<String> = flowOf(""),
)

/** Comment l'assistant s'est fermé. */
sealed interface FinConfiguration {
    /** « Plus tard » : les choix déjà faits restent, la carte de l'accueil reprend la suite. */
    data object PlusTard : FinConfiguration

    /** Récapitulatif validé ; [ouvrirCycle] pour aller droit à la saisie du cycle (EF-ONB-07). */
    data class Terminee(val ouvrirCycle: Boolean) : FinConfiguration
}

/**
 * @param etapes les étapes de ce téléphone, figées à l'ouverture : une sauvegarde faite pendant
 *   l'étape ne la fait pas disparaître sous les yeux.
 * @param ecran étape affichée ; nulle pour le récapitulatif.
 * @param depuisRecap ouverte par « Modifier » : « Continuer » ramène au récapitulatif (EF-ONB-18).
 * @param partenaire prénom de l'autre membre, nul tant qu'il n'a pas rejoint.
 */
data class ConfigurationUi(
    val charge: Boolean = false,
    val etapes: List<EtapeConfiguration> = emptyList(),
    val ecran: EtapeConfiguration? = null,
    val faites: Set<EtapeConfiguration> = emptySet(),
    val depuisRecap: Boolean = false,
    val sexe: Sexe? = null,
    val partenaire: String? = null,
    val notifications: ReglagesNotifications = ReglagesNotifications(),
    val alertes: AlertesCycle = AlertesCycle(),
    val partage: ReglagesPartageCycle = ReglagesPartageCycle(),
    val sosManquantes: Set<VerificationSos> = emptySet(),
    /** Réglages du fabricant pas encore cochés (ADR 0001, point 4). */
    val sosMarqueRestants: Int = 0,
    val verrou: String = "",
    val sauvegardeFaite: Boolean = false,
    val fin: FinConfiguration? = null,
    val apresParcours: Boolean = false,
) {
    /** La saisie du cycle se propose à la fin, seulement juste après le parcours (EF-ONB-07). */
    val proposerCycle: Boolean get() = apresParcours && sexe == Sexe.Femme

    /** Numéro de l'étape affichée, à partir de 1 (« Étape 2 sur 4 »). */
    val numero: Int get() = ecran?.let { etapes.indexOf(it) + 1 } ?: etapes.size

    val total: Int get() = etapes.size

    val recapitulatif: Boolean get() = charge && ecran == null
}

/**
 * Un réglage par écran, chacun avec sa valeur par défaut déjà en place : « Continuer » sans rien
 * toucher la garde (EF-ONB-11). Chaque changement est enregistré tout de suite, au même endroit
 * que les écrans de Réglages : il n'y a qu'un réglage, vu de deux endroits.
 */
class ConfigurationGuideeViewModel(
    private val dependances: DependancesConfiguration,
    depuisDebut: Boolean,
    /** Ouverte à la fin du parcours : le récapitulatif d'une femme propose la saisie du cycle. */
    private val apresParcours: Boolean,
) : ViewModel() {
    private val profils = dependances.profils
    private val _etat = MutableStateFlow(ConfigurationUi())
    val etat: StateFlow<ConfigurationUi> = _etat.asStateFlow()

    init {
        viewModelScope.launch {
            val lu = profils.lire()
            val sauvegardeFaite = dependances.sauvegardeFaite.first()
            val etapes = EtapesConfiguration.pour(lu.moi, lu.autres, sauvegardeFaite)
            val enregistre = if (depuisDebut) null else lu.configuration
            val faites = etapes.filter { it.name in enregistre?.faites.orEmpty() }.toSet()
            val reprise = enregistre?.etape?.let { nom -> etapes.firstOrNull { it.name == nom } }
            val ecran = when {
                depuisDebut -> etapes.first()
                // Appli fermée en pleine configuration : la même étape (EF-ONB-17).
                enregistre?.ouverte == true && enregistre.etape == RECAP -> null
                reprise != null && enregistre?.ouverte == true -> reprise
                else -> EtapesConfiguration.restantes(etapes, enregistre).firstOrNull()
            }
            _etat.update {
                it.copy(charge = true, etapes = etapes, faites = faites, sauvegardeFaite = sauvegardeFaite, apresParcours = apresParcours).avec(lu)
            }
            aller(ecran)
        }
        viewModelScope.launch {
            combine(profils.etat, dependances.sauvegardeFaite) { profils, sauvegarde -> profils to sauvegarde }
                .collect { (lu, sauvegarde) -> _etat.update { it.copy(sauvegardeFaite = sauvegarde).avec(lu) } }
        }
        viewModelScope.launch { dependances.resumeVerrou.collect { v -> _etat.update { it.copy(verrou = v) } } }
        relireSos()
    }

    private fun ConfigurationUi.avec(lu: EtatProfils) = copy(
        sexe = lu.moi?.sexe,
        partenaire = lu.nomPartenaire(),
        notifications = lu.notifications,
        alertes = lu.alertesCycle,
        partage = lu.partageCycle,
    )

    // Réglages

    fun notifierMessages(oui: Boolean) = notifications { it.copy(messages = oui) }

    fun notifierHumeur(oui: Boolean) = notifications { it.copy(humeur = oui) }

    fun notifierCalendrier(oui: Boolean) = notifications { it.copy(calendrier = oui) }

    fun notifierNotes(oui: Boolean) = notifications { it.copy(notes = oui) }

    private fun notifications(transformation: (ReglagesNotifications) -> ReglagesNotifications) {
        viewModelScope.launch { profils.changerNotifications(transformation) }
    }

    /** Au retour d'un réglage d'Android : la ligne passe à « Fait » sans geste de plus (EF-ONB-16). */
    fun relireSos() = _etat.update {
        it.copy(sosManquantes = dependances.sos.manquantes(), sosMarqueRestants = dependances.sos.restantsMarque())
    }

    // Déplacements

    /** L'étape affichée est validée ; on passe à la suivante non faite, ou au récapitulatif. */
    fun continuer() {
        val etat = _etat.value
        val courante = etat.ecran ?: return
        val faites = etat.faites + courante
        _etat.update { it.copy(faites = faites) }
        val suivante = if (etat.depuisRecap) {
            null
        } else {
            etat.etapes.drop(etat.etapes.indexOf(courante) + 1).firstOrNull { it !in faites }
        }
        aller(suivante)
    }

    /** « Retour » : l'étape d'avant ; faux sur la première, l'appelant décide alors. */
    fun retour(): Boolean {
        val etat = _etat.value
        if (!etat.charge) return false
        val precedente = when (val ecran = etat.ecran) {
            null -> etat.etapes.lastOrNull() ?: return false
            else -> {
                if (etat.depuisRecap) {
                    aller(null)
                    return true
                }
                etat.etapes.getOrNull(etat.etapes.indexOf(ecran) - 1) ?: return false
            }
        }
        aller(precedente)
        return true
    }

    /** « Modifier » sur une ligne du récapitulatif. */
    fun modifier(etape: EtapeConfiguration) {
        _etat.update { it.copy(depuisRecap = true) }
        aller(etape, depuisRecap = true)
    }

    fun plusTard() {
        if (_etat.value.fin != null) return
        _etat.update { it.copy(fin = FinConfiguration.PlusTard) }
        viewModelScope.launch { profils.modifierConfiguration { it.copy(ouverte = false) } }
    }

    fun terminer(ouvrirCycle: Boolean) {
        if (_etat.value.fin != null) return
        val etat = _etat.value
        viewModelScope.launch {
            profils.modifierConfiguration {
                EtatConfiguration(faites = it.faites + etat.etapes.map { e -> e.name }, ouverte = false, etape = null, terminee = true)
            }
            _etat.update { it.copy(fin = FinConfiguration.Terminee(ouvrirCycle && etat.proposerCycle)) }
        }
    }

    private fun aller(ecran: EtapeConfiguration?, depuisRecap: Boolean = ecran != null && _etat.value.depuisRecap) {
        _etat.update { it.copy(ecran = ecran, depuisRecap = depuisRecap) }
        if (ecran == EtapeConfiguration.Sos) relireSos()
        val faites = _etat.value.faites.map { it.name }.toSet()
        viewModelScope.launch {
            profils.modifierConfiguration {
                it.copy(faites = it.faites + faites, ouverte = true, etape = ecran?.name ?: RECAP)
            }
        }
    }

    /**
     * Quittée sans « Plus tard » ni « Terminer » (onglet changé, retour depuis la première étape) :
     * elle est fermée, et la carte de l'accueil la reprendra. Une appli tuée, elle, ne passe pas
     * par ici et rouvre l'assistant à la même étape.
     */
    override fun onCleared() {
        if (_etat.value.fin == null) {
            dependances.portee.launch { profils.modifierConfiguration { it.copy(ouverte = false) } }
        }
    }

    companion object {
        /** Nom enregistré pour le récapitulatif. */
        internal const val RECAP = "Recapitulatif"

        fun fabrique(
            dependances: DependancesConfiguration,
            depuisDebut: Boolean = false,
            apresParcours: Boolean = false,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ConfigurationGuideeViewModel(dependances, depuisDebut, apresParcours) }
        }
    }
}
