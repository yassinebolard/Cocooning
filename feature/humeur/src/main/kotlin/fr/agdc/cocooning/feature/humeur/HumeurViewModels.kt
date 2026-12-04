package fr.agdc.cocooning.feature.humeur

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.profil.ExpressionsDetresse
import fr.agdc.cocooning.core.profil.CatalogueHumeur
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.MagasinProfils
import fr.agdc.cocooning.core.profil.PuceHumeur
import fr.agdc.cocooning.core.profil.Sexe
import fr.agdc.cocooning.core.profil.changerMaHumeur
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Écran d'envoi des besoins du jour et de l'humeur. */
@Serializable
data object HumeurCle : NavKey

/**
 * Ce que l'appli fournit aux écrans d'humeur.
 *
 * @param demanderSynchro fait partir l'envoi au plus tôt (il part aussi à la synchro suivante).
 */
class DependancesHumeur(
    val profils: MagasinProfils,
    val demanderSynchro: () -> Unit,
    val horloge: Clock = Clock.systemUTC(),
    val zone: () -> ZoneId = ZoneId::systemDefault,
)

/** Une carte de l'accueil : ce qu'un autre membre partage aujourd'hui. */
data class CarteRecue(val membre: String, val prenom: String, val texte: String, val heure: LocalTime)

/**
 * @param mienne résumé de ce que je partage encore, nul si rien n'est actif.
 * @param enAttente mon envoi n'est pas encore parti (hors ligne, ou personne n'a rejoint).
 */
data class CartesHumeurUi(
    val recues: List<CarteRecue> = emptyList(),
    val mienne: String? = null,
    val enAttente: Boolean = false,
)

/** Cartes d'humeur de l'accueil, recalculées chaque minute pour faire disparaître celles d'hier (EF-NTF-11). */
class CartesHumeurViewModel(private val dependances: DependancesHumeur) : ViewModel() {
    private val minutes: Flow<Instant> = flow {
        while (true) {
            emit(dependances.horloge.instant())
            delay(60_000)
        }
    }

    val etat: StateFlow<CartesHumeurUi> = combine(dependances.profils.etat, minutes) { etat, maintenant ->
        cartes(etat, maintenant, dependances.zone())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CartesHumeurUi())

    companion object {
        fun fabrique(dependances: DependancesHumeur): ViewModelProvider.Factory = viewModelFactory {
            initializer { CartesHumeurViewModel(dependances) }
        }

        internal fun cartes(etat: EtatProfils, maintenant: Instant, zone: ZoneId): CartesHumeurUi {
            val recues = etat.humeursRecues.filterValues { it.actif(maintenant, zone) }.map { (membre, envoi) ->
                val profil = etat.autres[membre]
                val prenom = profil?.prenom ?: "Ton partenaire"
                CarteRecue(
                    membre = membre,
                    prenom = prenom,
                    texte = envoi.resume(prenom, profil?.sexe).removePrefix("$prenom : ").replaceFirstChar(Char::uppercase),
                    heure = Instant.ofEpochMilli(envoi.le).atZone(zone).toLocalTime(),
                )
            }.sortedByDescending { it.heure }
            val mienne = etat.maHumeur?.takeIf { it.actif(maintenant, zone) }
            return CartesHumeurUi(
                recues = recues,
                mienne = mienne?.let { m ->
                    val moi = etat.moi
                    m.resume(moi?.prenom.orEmpty(), moi?.sexe).substringAfter(" : ").replaceFirstChar(Char::uppercase)
                },
                enAttente = mienne != null && etat.humeurAEnvoyer,
            )
        }
    }
}

/**
 * @param destinataires prénoms des autres membres, pour dire qui verra l'envoi.
 * @param dejaPartage un envoi est encore actif : on peut le retirer.
 */
data class EnvoiHumeurUi(
    val sexe: Sexe? = null,
    val choisies: Set<String> = emptySet(),
    val texte: String = "",
    val destinataires: List<String> = emptyList(),
    val dejaPartage: Boolean = false,
    val termine: String? = null,
    /**
     * Le texte envoyé évoque une détresse forte (section 5.5) : la carte du 3114 s'affiche avant
     * de quitter l'écran. Repéré sur le téléphone seulement.
     */
    val aide3114: Boolean = false,
) {
    val texteTropLong: Boolean get() = texte.trim().length > EnvoiHumeur.TEXTE_MAX
    val envoyable: Boolean get() = (choisies.isNotEmpty() || texte.isNotBlank()) && !texteTropLong
}

class EnvoiHumeurViewModel(private val dependances: DependancesHumeur) : ViewModel() {
    private val _etat = MutableStateFlow(EnvoiHumeurUi())
    val etat: StateFlow<EnvoiHumeurUi> = _etat.asStateFlow()

    val humeurs: List<PuceHumeur> = CatalogueHumeur.puces.filter { it.type == PuceHumeur.Type.Humeur }
    val besoins: List<PuceHumeur> = CatalogueHumeur.puces.filter { it.type == PuceHumeur.Type.Besoin }

    init {
        viewModelScope.launch {
            val etat = dependances.profils.etat.first()
            val actuelle = etat.maHumeur?.takeIf { it.actif(dependances.horloge.instant(), dependances.zone()) }
            _etat.value = EnvoiHumeurUi(
                sexe = etat.moi?.sexe,
                choisies = actuelle?.puces?.toSet().orEmpty(),
                texte = actuelle?.texte.orEmpty(),
                destinataires = etat.autres.values.map { it.prenom },
                dejaPartage = actuelle != null,
            )
        }
    }

    fun basculer(code: String) = _etat.update {
        it.copy(choisies = if (code in it.choisies) it.choisies - code else it.choisies + code)
    }

    fun changerTexte(texte: String) = _etat.update { it.copy(texte = texte) }

    fun envoyer() {
        val etat = _etat.value
        if (!etat.envoyable) return
        viewModelScope.launch {
            val envoi = EnvoiHumeur(
                puces = CatalogueHumeur.connus(etat.choisies).map { it.code },
                texte = etat.texte.trim().ifBlank { null },
                le = dependances.horloge.millis(),
            )
            dependances.profils.changerMaHumeur(envoi)
            dependances.demanderSynchro()
            _etat.update {
                it.copy(termine = annonceEnvoi(it.destinataires), aide3114 = ExpressionsDetresse.contient(envoi.texte))
            }
        }
    }

    /** Ferme la carte du 3114 : l'écran se ferme ensuite. */
    fun fermerAide() = _etat.update { it.copy(aide3114 = false) }

    fun retirer() {
        viewModelScope.launch {
            dependances.profils.changerMaHumeur(null)
            dependances.demanderSynchro()
            _etat.update { it.copy(termine = "C'est retiré.") }
        }
    }

    companion object {
        fun fabrique(dependances: DependancesHumeur): ViewModelProvider.Factory = viewModelFactory {
            initializer { EnvoiHumeurViewModel(dependances) }
        }

        internal fun annonceEnvoi(destinataires: List<String>): String = when (destinataires.size) {
            0 -> "C'est noté. Ça partira dès que ton partenaire aura rejoint l'espace."
            1 -> "C'est envoyé à ${destinataires.first()}."
            else -> "C'est envoyé à ${destinataires.dropLast(1).joinToString(", ")} et ${destinataires.last()}."
        }
    }
}
