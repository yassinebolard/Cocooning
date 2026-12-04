package fr.agdc.cocooning.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.reseau.CodeSecuritePartenaire
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import fr.agdc.cocooning.core.reseau.VerificationCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Écran de comparaison du code de sécurité, ouvert depuis la conversation. */
@Serializable
data object CodeSecuriteCle : NavKey

/** Ce que montre l'écran du code de sécurité (EF-CPT-04, EF-CPT-09). */
sealed interface CodeSecuriteUiState {
    data object Chargement : CodeSecuriteUiState

    /** Le partenaire n'a pas encore rejoint l'espace : il n'y a rien à comparer. */
    data object SansPartenaire : CodeSecuriteUiState

    /** Ce téléphone n'a encore jamais vu la clé du partenaire et le serveur ne répond pas. */
    data object Indisponible : CodeSecuriteUiState

    data object Erreur : CodeSecuriteUiState

    /**
     * @param groupes les 12 groupes de 5 chiffres.
     * @param differents l'utilisateur a dit que les codes ne correspondent pas : conseils affichés.
     * @param enCours la confirmation s'enregistre.
     */
    data class Code(
        val groupes: List<String>,
        val verification: VerificationCode,
        val horsLigne: Boolean = false,
        val differents: Boolean = false,
        val enCours: Boolean = false,
    ) : CodeSecuriteUiState
}

class CodeSecuriteViewModel(private val service: ServiceMessagerie) : ViewModel() {

    private val _etat = MutableStateFlow<CodeSecuriteUiState>(CodeSecuriteUiState.Chargement)
    val etat: StateFlow<CodeSecuriteUiState> = _etat.asStateFlow()

    private var code: CodeSecuritePartenaire? = null

    init {
        charger()
    }

    fun charger() {
        _etat.value = CodeSecuriteUiState.Chargement
        viewModelScope.launch {
            _etat.value = try {
                val lu = service.codeSecurite()
                code = lu
                when {
                    lu == null -> CodeSecuriteUiState.SansPartenaire
                    lu.chiffres == null -> CodeSecuriteUiState.Indisponible
                    else -> CodeSecuriteUiState.Code(lu.groupes, lu.verification, lu.horsLigne)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CodeSecuriteUiState.Erreur
            }
        }
    }

    /** Les deux téléphones affichent les mêmes chiffres. */
    fun confirmer() {
        val membre = code?.membre ?: return
        majCode { it.copy(enCours = true, differents = false) }
        viewModelScope.launch {
            try {
                service.confirmerCode(membre)
                majCode { it.copy(verification = VerificationCode.Verifie, enCours = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                majCode { it.copy(enCours = false) }
            }
        }
    }

    /** Les chiffres ne correspondent pas : on montre quoi faire, sans rien enregistrer. */
    fun signalerDifference() = majCode { it.copy(differents = true) }

    private fun majCode(transformation: (CodeSecuriteUiState.Code) -> CodeSecuriteUiState.Code) =
        _etat.update { if (it is CodeSecuriteUiState.Code) transformation(it) else it }

    companion object {
        fun fabrique(service: ServiceMessagerie): ViewModelProvider.Factory = viewModelFactory {
            initializer { CodeSecuriteViewModel(service) }
        }
    }
}
