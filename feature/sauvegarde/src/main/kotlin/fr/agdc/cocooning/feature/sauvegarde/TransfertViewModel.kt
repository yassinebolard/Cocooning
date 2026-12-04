package fr.agdc.cocooning.feature.sauvegarde

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.securite.sauvegarde.SauvegardeChiffree
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Base64

/**
 * Contenu du QR code de transfert (EF-CPT-09) : l'identifiant du dépôt sur le serveur et la clé
 * qui l'ouvre. La clé ne passe jamais par le serveur.
 */
object CodeTransfert {
    private const val PREFIXE = "COCOONING-TRANSFERT:"
    private val encodeur = Base64.getUrlEncoder().withoutPadding()

    fun pourQr(id: String, cle: ByteArray): String = PREFIXE + id + "." + encodeur.encodeToString(cle)

    /** Identifiant et clé, ou nul si [texte] n'est pas un QR code de transfert Cocooning. */
    fun lire(texte: String): Pair<String, ByteArray>? {
        if (!texte.startsWith(PREFIXE)) return null
        val (id, cle) = texte.removePrefix(PREFIXE).split('.').takeIf { it.size == 2 } ?: return null
        if (id.isBlank() || !id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        val octets = runCatching { Base64.getUrlDecoder().decode(cle) }.getOrNull() ?: return null
        return if (octets.size == SauvegardeChiffree.TAILLE_CLE) id to octets else null
    }
}

sealed interface EtatEcranTransfert {
    /** Chiffrement puis envoi au serveur. */
    data object Preparation : EtatEcranTransfert

    /** QR code à montrer au nouveau téléphone. */
    data class Pret(val qr: String, val expireLe: Instant) : EtatEcranTransfert

    /** Le nouveau téléphone a tout reçu : celui-ci va être déconnecté. */
    data object Termine : EtatEcranTransfert
    data object Expire : EtatEcranTransfert
    data class Erreur(val message: String) : EtatEcranTransfert
}

/**
 * Ancien téléphone, transfert direct vers le nouveau (EF-CPT-09) : tout le contenu est scellé par
 * une clé aléatoire, déposé sur le serveur, puis l'identifiant et la clé sont montrés en QR code.
 * L'écran guette ensuite le retrait par le nouveau téléphone.
 */
class TransfertViewModel(
    private val coffre: CoffreSauvegarde,
    private val serveur: ServeurSauvegarde,
    private val intervalle: Long = 2_000,
) : ViewModel() {

    private val _etat = MutableStateFlow<EtatEcranTransfert>(EtatEcranTransfert.Preparation)
    val etat: StateFlow<EtatEcranTransfert> = _etat.asStateFlow()
    private var travail: Job? = null

    init {
        preparer()
    }

    /** Nouveau QR code, après une expiration ou une erreur. */
    fun preparer() {
        travail?.cancel()
        _etat.value = EtatEcranTransfert.Preparation
        travail = viewModelScope.launch {
            val cle = SauvegardeChiffree.nouvelleCleTransfert()
            val transfert = try {
                if (!serveur.inscrit()) {
                    _etat.value = EtatEcranTransfert.Erreur(PAS_INSCRIT)
                    return@launch
                }
                serveur.creerTransfert(coffre.exporterPourTransfert(cle))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServeurInjoignable) {
                _etat.value = EtatEcranTransfert.Erreur(HORS_LIGNE)
                return@launch
            } catch (e: Exception) {
                _etat.value = EtatEcranTransfert.Erreur(ECHEC)
                return@launch
            }
            _etat.value = EtatEcranTransfert.Pret(CodeTransfert.pourQr(transfert.id, cle), transfert.expireLe)
            cle.fill(0)
            guetter(transfert.id)
        }
    }

    /** Guette le retrait, pas plus longtemps que la vie d'un transfert (15 min) et une marge. */
    private suspend fun guetter(id: String) {
        repeat((GUET_MAX_MS / intervalle).toInt()) {
            delay(intervalle)
            val etat = try {
                serveur.etatTransfert(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            when (etat) {
                null, EtatTransfertDepose.Attente -> Unit
                EtatTransfertDepose.Recupere -> {
                    _etat.value = EtatEcranTransfert.Termine
                    return
                }
                EtatTransfertDepose.Expire -> {
                    _etat.value = EtatEcranTransfert.Expire
                    return
                }
            }
        }
        _etat.value = EtatEcranTransfert.Expire
    }

    companion object {
        private const val GUET_MAX_MS = 16 * 60 * 1000L
        internal const val HORS_LIGNE = "Pas de connexion. Réessaie."
        internal const val PAS_INSCRIT = "Ce téléphone n'est relié à aucun espace."
        internal const val ECHEC = "Le transfert n'a pas pu être préparé. Réessaie."

        fun fabrique(dependances: DependancesSauvegarde): ViewModelProvider.Factory = viewModelFactory {
            initializer { TransfertViewModel(dependances.coffre, checkNotNull(dependances.serveur)) }
        }
    }
}

/** Réglages > Sauvegarde : état de la sauvegarde automatique et sauvegarde à la demande. */
data class EtatEcranSauvegarde(
    val active: Boolean = false,
    val derniere: Instant? = null,
    val echec: Instant? = null,
    val enCours: Boolean = false,
    val message: String? = null,
    /** Faux si l'appli ne sait pas joindre le serveur (tests, version sans serveur) : fichier seulement. */
    val serveurDisponible: Boolean = true,
)

class SauvegardeViewModel(private val dependances: DependancesSauvegarde) : ViewModel() {

    private val _etat = MutableStateFlow(EtatEcranSauvegarde(serveurDisponible = dependances.automatique != null))
    val etat: StateFlow<EtatEcranSauvegarde> = _etat.asStateFlow()

    init {
        dependances.suiviAuto?.let { suivi ->
            viewModelScope.launch { suivi.reglage.collect { r -> _etat.update { it.copy(active = r != null) } } }
            viewModelScope.launch { suivi.derniereSauvegarde.collect { d -> _etat.update { it.copy(derniere = d) } } }
            viewModelScope.launch { suivi.dernierEchec.collect { e -> _etat.update { it.copy(echec = e) } } }
        }
    }

    fun sauvegarderMaintenant() {
        val automatique = dependances.automatique ?: return
        if (_etat.value.enCours) return
        _etat.update { it.copy(enCours = true, message = null) }
        viewModelScope.launch {
            val message = when (automatique.sauvegarder()) {
                is ResultatSauvegarde.Faite -> "Sauvegarde faite."
                ResultatSauvegarde.HorsLigne -> "Pas de connexion. Elle repartira plus tard."
                ResultatSauvegarde.PasInscrit -> "Relie d'abord ce téléphone à ton espace."
                ResultatSauvegarde.PhrasePrise -> ExportViewModel.PHRASE_PRISE
                ResultatSauvegarde.PasActivee -> null
                ResultatSauvegarde.Echec -> "La sauvegarde a échoué. Réessaie."
            }
            _etat.update { it.copy(enCours = false, message = message) }
        }
    }

    fun desactiver() {
        viewModelScope.launch { dependances.automatique?.desactiver() }
    }

    fun effacerMessage() = _etat.update { it.copy(message = null) }

    companion object {
        fun fabrique(dependances: DependancesSauvegarde): ViewModelProvider.Factory = viewModelFactory {
            initializer { SauvegardeViewModel(dependances) }
        }
    }
}
