package fr.agdc.cocooning.feature.donnees

import android.net.Uri
import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.protocole.api.DonneesServeur
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Réglages > Mes données (ENF-RGPD-03). */
@Serializable
data object MesDonneesCle : NavKey

/** Politique de confidentialité (ENF-RGPD-06). */
@Serializable
data object ConfidentialiteCle : NavKey

/** Écran de confirmation d'un effacement. */
@Serializable
data class EffacementCle(val quoi: Effacement) : NavKey

/** Ce qu'on peut effacer depuis « Mes données ». */
@Serializable
enum class Effacement {
    /** L'historique du cycle de madame, sans toucher au compte (retrait de son accord). */
    Cycle,

    /** Le compte sur le serveur, puis tout ce que garde le téléphone. */
    Compte,
}

/** Une ligne « ce que garde le téléphone » : un libellé court et un nombre. */
data class Quantite(val libelle: String, val nombre: Int)

/** Ce que le serveur garde, vu depuis le téléphone. */
sealed interface EtatServeur {
    data object Chargement : EtatServeur

    /** Téléphone jamais inscrit : le serveur ne sait rien. */
    data object SansCompte : EtatServeur

    /** Pas de réseau ou serveur arrêté. */
    data object Injoignable : EtatServeur

    data class Connu(val donnees: DonneesServeur) : EtatServeur
}

/** Réponse au code de verrouillage demandé avant un effacement. */
sealed interface VerificationCode {
    data object Bon : VerificationCode
    data class Faux(val essaisLibres: Int) : VerificationCode
    data class Attendre(val millisecondes: Long) : VerificationCode
}

/** Issue d'un effacement. Pour le compte, [Fait] n'arrive pas : l'appli se ferme. */
sealed interface ResultatEffacement {
    data object Fait : ResultatEffacement

    /** Le serveur doit être joint d'abord, sinon il garderait le compte. */
    data object HorsLigne : ResultatEffacement

    /** Jamais pendant une alerte S.O.S : l'effacer couperait l'alerte. */
    data object SosEnCours : ResultatEffacement

    data object Echec : ResultatEffacement
}

/**
 * Ce que l'appli fournit à ce module : elle seule tient les bases, les préférences et le serveur.
 */
interface DonneesPersonnelles {
    /** Vrai pour madame quand un suivi du cycle existe sur ce téléphone. */
    val cycleEffacable: Flow<Boolean>

    /** Vrai si le verrouillage de l'appli est actif : son code est alors demandé avant d'effacer. */
    val codeExige: Flow<Boolean>

    /** Prénom de l'autre membre, pour dire ce qui reste chez lui ; nul s'il n'y en a pas. */
    val partenaire: Flow<String?>

    suspend fun telephone(): List<Quantite>

    suspend fun serveur(): EtatServeur

    /** Écrit l'archive .zip des données dans [cible], choisie par le sélecteur d'Android. */
    suspend fun exporter(cible: Uri)

    suspend fun verifierCode(code: String): VerificationCode

    suspend fun effacer(quoi: Effacement): ResultatEffacement
}
