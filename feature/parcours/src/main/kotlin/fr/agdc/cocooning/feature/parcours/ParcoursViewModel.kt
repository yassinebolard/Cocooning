package fr.agdc.cocooning.feature.parcours

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.agdc.cocooning.core.profil.EtatParcours
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.Prenom
import fr.agdc.cocooning.core.profil.Profil
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.choisirProfil
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.EtatInscription
import fr.agdc.cocooning.core.reseau.ServiceMessagerie
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Ce que l'appli fournit au parcours.
 *
 * @param inviter nouveau code d'invitation et son expiration (millisecondes), pour un code expiré.
 * @param demanderSynchro relève au plus tôt : l'arrivée du partenaire se voit par son profil reçu.
 * @param terminer note que le premier lancement est fini (l'accueil ne reviendra plus).
 */
class DependancesParcours(
    val profils: MagasinProfils,
    val messagerie: ServiceMessagerie,
    val inviter: suspend () -> Pair<String, Long>,
    val demanderSynchro: () -> Unit,
    val terminer: suspend () -> Unit,
    val maintenant: () -> Long = System::currentTimeMillis,
)

/** Étapes du parcours, dans l'ordre (EF-ONB-01). Le nom est enregistré : ne pas renommer. */
enum class EtapeParcours { Profil, Espace, Invitation, Rejoindre, Appairage, Notifications, Sauvegarde, Fin }

/**
 * @param prenomSaisi saisie en cours, normalisée seulement à la validation.
 * @param partenaire profil reçu de l'autre membre : il a rejoint l'espace.
 * @param termine le parcours est fini ; vrai dans [ouvrirCycle] pour aller droit à la saisie du cycle.
 */
data class ParcoursUi(
    val etape: EtapeParcours? = null,
    val prenomSaisi: String = "",
    val sexe: Sexe? = null,
    val erreurPrenom: String? = null,
    val code: String? = null,
    val codeExpireLe: Long? = null,
    val codeExpire: Boolean = false,
    val saisieCode: String = "",
    val erreur: String? = null,
    val enCours: Boolean = false,
    val partenaire: Profil? = null,
    val inscrit: Boolean = false,
    val termine: Boolean = false,
    val ouvrirCycle: Boolean = false,
) {
    val profilValide: Boolean get() = sexe != null && Prenom.erreur(prenomSaisi) == null
}

/**
 * Le parcours du premier lancement. Chaque changement d'étape est enregistré, et une appli
 * fermée en cours de route reprend à la même étape (EF-ONB-01).
 */
class ParcoursViewModel(private val dependances: DependancesParcours) : ViewModel() {
    private val _etat = MutableStateFlow(ParcoursUi())
    val etat: StateFlow<ParcoursUi> = _etat.asStateFlow()

    private val profils = dependances.profils
    private val messagerie = dependances.messagerie
    private var attente: Job? = null

    init {
        viewModelScope.launch {
            val lu = profils.lire()
            val inscrit = messagerie.etat() != EtatInscription.NonInscrit
            val reprise = lu.parcours?.etape?.let { nom -> EtapeParcours.entries.firstOrNull { it.name == nom } }
            val etape = when {
                lu.moi == null -> EtapeParcours.Profil
                reprise != null -> reprise
                inscrit -> EtapeParcours.Notifications
                else -> EtapeParcours.Espace
            }
            _etat.value = ParcoursUi(
                prenomSaisi = lu.moi?.prenom.orEmpty(),
                sexe = lu.moi?.sexe,
                code = lu.parcours?.code,
                codeExpireLe = lu.parcours?.codeExpireLe,
                partenaire = lu.autres.values.firstOrNull(),
                inscrit = inscrit,
            )
            aller(etape)
        }
        // Le partenaire est arrivé dès que son profil est reçu (EF-ONB-03).
        viewModelScope.launch {
            profils.etat.collect { etat -> _etat.update { it.copy(partenaire = etat.autres.values.firstOrNull()) } }
        }
    }

    // Profil (EF-ONB-02)

    fun changerPrenom(saisie: String) = _etat.update { it.copy(prenomSaisi = saisie, erreurPrenom = null) }

    fun choisirSexe(sexe: Sexe) = _etat.update { it.copy(sexe = sexe) }

    fun validerProfil() {
        val etat = _etat.value
        val erreur = Prenom.erreur(etat.prenomSaisi)
        val sexe = etat.sexe
        if (erreur != null || sexe == null) {
            _etat.update { it.copy(erreurPrenom = erreur) }
            return
        }
        viewModelScope.launch {
            profils.choisirProfil(Profil(Prenom.normaliser(etat.prenomSaisi), sexe))
            // Déjà inscrit (mise à jour d'une ancienne version) : l'espace existe, on passe la suite.
            aller(if (_etat.value.inscrit) EtapeParcours.Notifications else EtapeParcours.Espace)
        }
    }

    // Espace (EF-ONB-03 et 04)

    fun creerEspace() = operation {
        val (code, expire) = messagerie.creerEspace()
        _etat.update { it.copy(code = code, codeExpireLe = expire, inscrit = true) }
        aller(EtapeParcours.Invitation)
    }

    fun nouveauCode() = operation {
        val (code, expire) = dependances.inviter()
        _etat.update { it.copy(code = code, codeExpireLe = expire, codeExpire = false) }
        enregistrer(EtapeParcours.Invitation)
    }

    fun ouvrirRejoindre() = aller(EtapeParcours.Rejoindre)

    fun changerSaisieCode(saisie: String) = _etat.update { it.copy(saisieCode = saisie, erreur = null) }

    /** Code lu dans le QR code : il est rejoint aussitôt. */
    fun codeLu(contenu: String) {
        _etat.update { it.copy(saisieCode = CodeInvitation.depuisQr(contenu)) }
        rejoindre()
    }

    fun rejoindre() {
        val code = CodeInvitation.normaliser(_etat.value.saisieCode)
        if (code.isEmpty()) {
            _etat.update { it.copy(erreur = "Saisis le code reçu de ton partenaire.") }
            return
        }
        operation {
            messagerie.rejoindre(code)
            _etat.update { it.copy(inscrit = true) }
            dependances.demanderSynchro()
            aller(EtapeParcours.Appairage)
        }
    }

    /** Passer l'appairage (EF-ONB, choix de Yassine) : l'appli s'utilise seule en attendant. */
    fun plusTard() = aller(EtapeParcours.Notifications)

    fun continuerApresInvitation() = aller(if (_etat.value.partenaire != null) EtapeParcours.Appairage else EtapeParcours.Notifications)

    fun continuerApresAppairage() = aller(EtapeParcours.Notifications)

    // Fin du parcours (EF-ONB-10)

    fun notificationsTraitees() = aller(EtapeParcours.Sauvegarde)

    fun sauvegardeTraitee() = aller(EtapeParcours.Fin)

    fun terminer(ouvrirCycle: Boolean) {
        viewModelScope.launch {
            profils.modifier { it.copy(parcours = null) }
            dependances.terminer()
            _etat.update { it.copy(termine = true, ouvrirCycle = ouvrirCycle) }
        }
    }

    /** Retour système : l'étape d'avant, ou faux s'il n'y en a pas (l'écran de bienvenue reprend la main). */
    fun retour(): Boolean {
        val precedente = when (_etat.value.etape) {
            EtapeParcours.Espace -> if (_etat.value.inscrit) null else EtapeParcours.Profil
            EtapeParcours.Rejoindre -> EtapeParcours.Espace
            else -> null
        } ?: return _etat.value.etape != EtapeParcours.Profil
        aller(precedente)
        return true
    }

    private fun aller(etape: EtapeParcours) {
        _etat.update { it.copy(etape = etape, erreur = null, enCours = false) }
        attente?.cancel()
        if (etape == EtapeParcours.Invitation) attendrePartenaire()
        viewModelScope.launch { enregistrer(etape) }
    }

    private suspend fun enregistrer(etape: EtapeParcours) {
        val etat = _etat.value
        profils.modifier { it.copy(parcours = EtatParcours(etape.name, etat.code, etat.codeExpireLe)) }
    }

    /**
     * Pendant l'attente, relève toutes les 4 s en plus du temps réel : le profil du partenaire
     * arrive en moins de 5 s appli ouverte (EF-ONB-03). Le code expiré est signalé.
     */
    private fun attendrePartenaire() {
        attente = viewModelScope.launch {
            while (isActive && _etat.value.partenaire == null) {
                dependances.demanderSynchro()
                val expire = _etat.value.codeExpireLe?.let { it <= dependances.maintenant() } ?: (_etat.value.code == null)
                _etat.update { it.copy(codeExpire = expire) }
                delay(ATTENTE_MS)
            }
        }
    }

    private fun operation(bloc: suspend () -> Unit) {
        if (_etat.value.enCours) return
        _etat.update { it.copy(enCours = true, erreur = null) }
        viewModelScope.launch {
            try {
                bloc()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _etat.update { it.copy(erreur = texteErreur(e)) }
            } finally {
                _etat.update { it.copy(enCours = false) }
            }
        }
    }

    companion object {
        private const val ATTENTE_MS = 4_000L

        fun fabrique(dependances: DependancesParcours): ViewModelProvider.Factory = viewModelFactory {
            initializer { ParcoursViewModel(dependances) }
        }

        internal fun texteErreur(e: Exception): String = when {
            e is ErreurReseau.HorsLigne -> "Connexion impossible. Réessaie."
            e is ErreurReseau.Http && e.erreur?.code == "invitation_invalide" -> "Ce code est inconnu ou a expiré. Demande un nouveau code."
            e is ErreurReseau.Http && e.erreur?.code == "espace_complet" -> "Cet espace est déjà complet."
            else -> "Quelque chose n'a pas marché. Réessaie dans un instant."
        }
    }
}

/** Le code d'invitation, saisi ou lu dans le QR code (EF-ONB-04). */
object CodeInvitation {
    /** Ce que contient le QR code : le code, précédé d'un préfixe qui évite de lire n'importe quel QR. */
    const val PREFIXE_QR = "COCOONING:"

    fun pourQr(code: String) = PREFIXE_QR + code

    fun depuisQr(contenu: String): String = normaliser(contenu.trim().removePrefix(PREFIXE_QR).removePrefix(PREFIXE_QR.lowercase()))

    /** Majuscules, sans espaces ni tirets, comme le serveur. */
    fun normaliser(saisie: String): String = saisie.uppercase().filter { !it.isWhitespace() && it != '-' }

    /** « ABCD EFGH », plus facile à lire à voix haute. */
    fun afficher(code: String): String = code.chunked(4).joinToString(" ")
}
