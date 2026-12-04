package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.reseau.ApiCocooning
import fr.agdc.cocooning.core.reseau.ErreurReseau
import fr.agdc.cocooning.core.reseau.Synchroniseur
import fr.agdc.cocooning.feature.sauvegarde.EtatTransfertDepose
import fr.agdc.cocooning.feature.sauvegarde.PhraseDejaUtilisee
import fr.agdc.cocooning.feature.sauvegarde.ServeurInjoignable
import fr.agdc.cocooning.feature.sauvegarde.ServeurSauvegarde
import fr.agdc.cocooning.feature.sauvegarde.TransfertDepose
import java.time.Instant

/**
 * Sauvegarde et transfert (EF-CPT-08 et 09) par l'API du serveur. Les dépôts passent par le
 * synchroniseur (jeton de l'appareil) ; la relève sans compte d'un nouveau téléphone, par [api].
 */
class ServeurSauvegardeApp(
    private val api: ApiCocooning,
    private val fournirSynchroniseur: () -> Synchroniseur,
    private val inscrit: suspend () -> Boolean,
) : ServeurSauvegarde {

    override suspend fun inscrit(): Boolean = inscrit.invoke()

    override suspend fun deposer(localisateur: ByteArray, fichier: ByteArray): Instant = traduire {
        Instant.ofEpochMilli(fournirSynchroniseur().deposerSauvegarde(localisateur, fichier).deposeLe)
    }

    override suspend fun recuperer(localisateur: ByteArray): ByteArray? = traduire {
        sauf404 { api.recupererSauvegarde(localisateur) }
    }

    override suspend fun creerTransfert(fichier: ByteArray): TransfertDepose = traduire {
        fournirSynchroniseur().creerTransfert(fichier).let { TransfertDepose(it.id, Instant.ofEpochMilli(it.expireLe)) }
    }

    override suspend fun etatTransfert(id: String): EtatTransfertDepose = traduire {
        val etat = try {
            sauf404 { fournirSynchroniseur().etatTransfert(id) }
        } catch (e: ErreurReseau.Http) {
            // Ce téléphone n'est plus reconnu : le nouveau a déjà pris sa place.
            if (e.statut == 401) return@traduire EtatTransfertDepose.Recupere else throw e
        }
        when {
            etat == null || etat.expire -> EtatTransfertDepose.Expire
            etat.recupere -> EtatTransfertDepose.Recupere
            else -> EtatTransfertDepose.Attente
        }
    }

    override suspend fun retirerTransfert(id: String): ByteArray? = traduire { sauf404 { api.retirerTransfert(id) } }

    private suspend fun <T> sauf404(appel: suspend () -> T): T? = try {
        appel()
    } catch (e: ErreurReseau.Http) {
        if (e.statut == 404) null else throw e
    }

    private suspend fun <T> traduire(appel: suspend () -> T): T = try {
        appel()
    } catch (e: ErreurReseau.HorsLigne) {
        throw ServeurInjoignable(e)
    } catch (e: ErreurReseau.Http) {
        when {
            e.statut == 409 && e.erreur?.code == "phrase_deja_utilisee" -> throw PhraseDejaUtilisee()
            // Trop d'essais, serveur en panne : on réessaiera.
            e.statut == 429 || e.statut >= 500 -> throw ServeurInjoignable(e)
            else -> throw e
        }
    }
}
