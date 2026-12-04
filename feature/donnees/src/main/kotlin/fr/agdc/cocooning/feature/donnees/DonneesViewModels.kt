package fr.agdc.cocooning.feature.donnees

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** État de l'écran « Mes données ». */
data class MesDonneesUi(
    /** Nul pendant la lecture. */
    val telephone: List<Quantite>? = null,
    val serveur: EtatServeur = EtatServeur.Chargement,
    val cycleEffacable: Boolean = false,
    val exportEnCours: Boolean = false,
)

class MesDonneesViewModel(private val donnees: DonneesPersonnelles) : ViewModel() {

    private val lu = MutableStateFlow(MesDonneesUi())

    val etat: StateFlow<MesDonneesUi> = combine(lu, donnees.cycleEffacable) { ui, cycle -> ui.copy(cycleEffacable = cycle) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MesDonneesUi())

    /** Message à annoncer une fois (export fini ou raté). */
    private val _annonce = MutableStateFlow<String?>(null)
    val annonce: StateFlow<String?> = _annonce.asStateFlow()

    init {
        relire()
    }

    fun relire() {
        viewModelScope.launch {
            lu.update { it.copy(serveur = EtatServeur.Chargement) }
            val telephone = sansPlanter { donnees.telephone() } ?: emptyList()
            lu.update { it.copy(telephone = telephone) }
            val serveur = sansPlanter { donnees.serveur() } ?: EtatServeur.Injoignable
            lu.update { it.copy(serveur = serveur) }
        }
    }

    fun exporter(cible: Uri) {
        if (lu.value.exportEnCours) return
        viewModelScope.launch {
            lu.update { it.copy(exportEnCours = true) }
            val fait = sansPlanter { donnees.exporter(cible) } != null
            lu.update { it.copy(exportEnCours = false) }
            _annonce.value = if (fait) TextesDonnees.EXPORT_FAIT else TextesDonnees.EXPORT_RATE
        }
    }

    fun annonceVue() {
        _annonce.value = null
    }

    companion object {
        fun fabrique(donnees: DonneesPersonnelles): ViewModelProvider.Factory = viewModelFactory {
            initializer { MesDonneesViewModel(donnees) }
        }
    }
}

/** État de la confirmation d'un effacement. */
data class EffacementUi(
    val quoi: Effacement,
    val mot: String = "",
    val code: String = "",
    val codeExige: Boolean = false,
    val partenaire: String? = null,
    val enCours: Boolean = false,
    val erreur: String? = null,
    /** Vrai une fois le cycle effacé ; l'écran se ferme. */
    val fait: Boolean = false,
) {
    /** Le bouton ne s'allume qu'une fois le mot tapé, et le code s'il est demandé. */
    val possible: Boolean
        get() = !enCours && TextesEffacement.motCorrect(mot) && (!codeExige || code.length >= LONGUEUR_CODE_MIN)

    companion object {
        const val LONGUEUR_CODE_MIN = 4
    }
}

class EffacementViewModel(private val donnees: DonneesPersonnelles, quoi: Effacement) : ViewModel() {

    private val saisie = MutableStateFlow(EffacementUi(quoi))

    val etat: StateFlow<EffacementUi> = combine(saisie, donnees.codeExige, donnees.partenaire) { ui, code, partenaire ->
        ui.copy(codeExige = code, partenaire = partenaire)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EffacementUi(quoi))

    fun changerMot(mot: String) = saisie.update { it.copy(mot = mot.take(20), erreur = null) }

    fun changerCode(code: String) = saisie.update { it.copy(code = code.filter(Char::isDigit).take(12), erreur = null) }

    fun effacer() {
        val ui = etat.value
        if (!ui.possible) return
        saisie.update { it.copy(enCours = true, erreur = null) }
        viewModelScope.launch {
            if (ui.codeExige) {
                val verification = sansPlanter { donnees.verifierCode(ui.code) } ?: VerificationCode.Faux(1)
                if (verification != VerificationCode.Bon) {
                    saisie.update { it.copy(enCours = false, code = "", erreur = TextesEffacement.erreur(verification)) }
                    return@launch
                }
            }
            val resultat = sansPlanter { donnees.effacer(ui.quoi) } ?: ResultatEffacement.Echec
            saisie.update {
                it.copy(
                    enCours = false,
                    fait = resultat == ResultatEffacement.Fait,
                    erreur = TextesEffacement.erreur(resultat),
                )
            }
        }
    }

    companion object {
        fun fabrique(donnees: DonneesPersonnelles, quoi: Effacement): ViewModelProvider.Factory = viewModelFactory {
            initializer { EffacementViewModel(donnees, quoi) }
        }
    }
}

/** Le résultat, ou nul si [bloc] a échoué ; l'annulation de la coroutine passe. */
private suspend fun <T> sansPlanter(bloc: suspend () -> T): T? = try {
    bloc()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
