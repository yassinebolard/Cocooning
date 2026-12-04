package fr.agdc.cocooning.feature.sauvegarde

import fr.agdc.cocooning.core.securite.sauvegarde.CleDerivee
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Ce que le serveur Cocooning fait des sauvegardes et des transferts (EF-CPT-08 et 09). Fourni par l'appli. */
interface ServeurSauvegarde {
    /** Vrai quand ce téléphone a un espace : il peut déposer. */
    suspend fun inscrit(): Boolean

    /** Dépose le fichier ; renvoie l'instant du dépôt. Lève [PhraseDejaUtilisee] ou [ServeurInjoignable]. */
    suspend fun deposer(localisateur: ByteArray, fichier: ByteArray): Instant

    /** Sans compte : la sauvegarde rangée sous ce localisateur, nulle s'il n'y en a pas. Lève [ServeurInjoignable]. */
    suspend fun recuperer(localisateur: ByteArray): ByteArray?

    /** Dépose un transfert ; lève [ServeurInjoignable]. */
    suspend fun creerTransfert(fichier: ByteArray): TransfertDepose

    /** Où en est le transfert déposé par ce téléphone. */
    suspend fun etatTransfert(id: String): EtatTransfertDepose

    /** Sans compte, une seule fois : nul si le transfert a expiré ou a déjà servi. Lève [ServeurInjoignable]. */
    suspend fun retirerTransfert(id: String): ByteArray?
}

data class TransfertDepose(val id: String, val expireLe: Instant)

enum class EtatTransfertDepose { Attente, Recupere, Expire }

/** Un autre membre protège déjà sa sauvegarde par la même phrase : il faut en choisir une autre. */
class PhraseDejaUtilisee : Exception("Phrase déjà utilisée par un autre membre")

/** Pas de réseau, ou serveur en panne : à réessayer plus tard. */
class ServeurInjoignable(cause: Throwable? = null) : Exception("Serveur injoignable", cause)

/**
 * Réglage de la sauvegarde automatique, rangé dans les préférences chiffrées (donc emporté par la
 * sauvegarde elle-même : le nouveau téléphone continue sans redemander la phrase).
 *
 * @param cle clé dérivée de la phrase ; la phrase elle-même n'est jamais enregistrée.
 * @param localisateur sous quel nom le serveur range le fichier, dérivé de la même phrase.
 */
class ReglageSauvegardeAuto(val cle: CleDerivee, val localisateur: ByteArray)

/** Ce que l'appli retient de la sauvegarde automatique. */
interface SuiviSauvegardeAuto {
    val reglage: Flow<ReglageSauvegardeAuto?>

    /** Dernier dépôt réussi sur le serveur. */
    val derniereSauvegarde: Flow<Instant?>

    /** Dernier échec depuis le dernier dépôt réussi, nul s'il n'y en a pas. */
    val dernierEchec: Flow<Instant?>

    suspend fun activer(reglage: ReglageSauvegardeAuto)
    suspend fun desactiver()
    suspend fun noterSauvegarde(le: Instant)
    suspend fun noterEchec(le: Instant)
}

sealed interface ResultatSauvegarde {
    data class Faite(val le: Instant) : ResultatSauvegarde
    data object PasActivee : ResultatSauvegarde

    /** Le téléphone n'a pas encore d'espace. */
    data object PasInscrit : ResultatSauvegarde
    data object HorsLigne : ResultatSauvegarde

    /** La phrase est déjà prise par l'autre membre : la sauvegarde reste à refaire avec une autre. */
    data object PhrasePrise : ResultatSauvegarde
    data object Echec : ResultatSauvegarde
}

/**
 * Sauvegarde quotidienne sur le serveur (EF-CPT-08).
 *
 * Activer demande la phrase une fois : la clé du fichier et le localisateur en sont dérivés
 * (Argon2id, quelques secondes chacun), puis seuls eux sont gardés. Chaque jour ensuite, le
 * contenu est scellé avec cette clé et déposé, sans phrase. Un nouveau téléphone retrouve et
 * ouvre le fichier avec la phrase seule.
 */
class SauvegardeAutomatique(
    private val coffre: CoffreSauvegarde,
    private val serveur: ServeurSauvegarde,
    private val suivi: SuiviSauvegardeAuto,
    private val horloge: Clock = Clock.systemUTC(),
) {
    /**
     * Dérive la clé et le localisateur de [phrase], fait la première sauvegarde, puis retient le
     * réglage. Rien n'est retenu si la phrase est déjà prise ; hors ligne, le réglage est retenu
     * et la sauvegarde partira dès que le réseau revient.
     */
    suspend fun activer(phrase: String): ResultatSauvegarde {
        val reglage = ReglageSauvegardeAuto(coffre.deriverCle(phrase), coffre.localisateur(phrase))
        val resultat = deposer(reglage)
        if (resultat != ResultatSauvegarde.PhrasePrise) suivi.activer(reglage)
        return resultat
    }

    suspend fun desactiver() = suivi.desactiver()

    /** Sauvegarde maintenant, à la demande ou par le travail quotidien. */
    suspend fun sauvegarder(): ResultatSauvegarde {
        val reglage = suivi.reglage.firstOrNullValue() ?: return ResultatSauvegarde.PasActivee
        return deposer(reglage)
    }

    /** Vrai si la dernière sauvegarde a plus de 20 h : le travail quotidien peut partir un peu tôt. */
    suspend fun aFaire(): Boolean {
        if (suivi.reglage.firstOrNullValue() == null) return false
        val derniere = suivi.derniereSauvegarde.firstOrNullValue() ?: return true
        return Duration.between(derniere, horloge.instant()) >= Duration.ofHours(20)
    }

    private suspend fun deposer(reglage: ReglageSauvegardeAuto): ResultatSauvegarde {
        if (!serveur.inscrit()) return ResultatSauvegarde.PasInscrit
        return try {
            val fichier = coffre.exporterAvecCle(reglage.cle)
            val le = serveur.deposer(reglage.localisateur, fichier)
            suivi.noterSauvegarde(le)
            ResultatSauvegarde.Faite(le)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PhraseDejaUtilisee) {
            suivi.noterEchec(horloge.instant())
            ResultatSauvegarde.PhrasePrise
        } catch (e: ServeurInjoignable) {
            suivi.noterEchec(horloge.instant())
            ResultatSauvegarde.HorsLigne
        } catch (e: Exception) {
            suivi.noterEchec(horloge.instant())
            ResultatSauvegarde.Echec
        }
    }
}

private suspend fun <T> Flow<T?>.firstOrNullValue(): T? = first()
