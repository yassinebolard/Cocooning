package fr.agdc.cocooning.core.reseau

import fr.agdc.cocooning.protocole.api.AccuseDepot
import fr.agdc.cocooning.protocole.api.Acquittement
import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.DepotNote
import fr.agdc.cocooning.protocole.api.NoteDeposee
import fr.agdc.cocooning.protocole.api.ReleveNotes
import fr.agdc.cocooning.protocole.api.CreationEspace
import fr.agdc.cocooning.protocole.api.CreationMedia
import fr.agdc.cocooning.protocole.api.EtatMedia
import fr.agdc.cocooning.protocole.api.MediaCree
import fr.agdc.cocooning.protocole.api.ResultatsGifs
import fr.agdc.cocooning.protocole.api.Defi
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.DemandeDefi
import fr.agdc.cocooning.protocole.api.DemandeJeton
import fr.agdc.cocooning.protocole.api.EnvoiMessage
import fr.agdc.cocooning.protocole.api.ErreurApi
import fr.agdc.cocooning.protocole.api.EspaceApi
import fr.agdc.cocooning.protocole.api.EtatCles
import fr.agdc.cocooning.protocole.api.Inscription
import fr.agdc.cocooning.protocole.api.Invitation
import fr.agdc.cocooning.protocole.api.Jeton
import fr.agdc.cocooning.protocole.api.PaquetsMembre
import fr.agdc.cocooning.protocole.api.PublicationClesApi
import fr.agdc.cocooning.protocole.api.RejoindreEspace
import fr.agdc.cocooning.protocole.api.Releve
import fr.agdc.cocooning.protocole.api.RemplacerAppareil
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.EtatTransfert
import fr.agdc.cocooning.protocole.api.RecupererSauvegarde
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TransfertCree
import io.ktor.client.request.header
import java.util.Base64
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/** Échec d'un appel au serveur. */
sealed class ErreurReseau(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Le serveur a répondu par une erreur ; [erreur] porte son code stable quand il l'a donné. */
    class Http(val statut: Int, val erreur: ErreurApi?) : ErreurReseau("HTTP $statut ${erreur?.code.orEmpty()}")

    /** Pas de réseau, serveur injoignable ou réponse coupée : à réessayer plus tard. */
    class HorsLigne(cause: Throwable) : ErreurReseau("Serveur injoignable", cause)
}

/** Appels de l'API v1 (ADR 0004). Les appels authentifiés prennent le jeton en paramètre. */
interface ApiCocooning {
    suspend fun creerEspace(demande: CreationEspace): Inscription
    suspend fun rejoindre(demande: RejoindreEspace): Inscription
    suspend fun remplacer(demande: RemplacerAppareil): Inscription
    suspend fun defi(appareil: String): Defi
    suspend fun jeton(demande: DemandeJeton): Jeton
    suspend fun espace(jeton: String): EspaceApi
    suspend fun inviter(jeton: String): Invitation
    suspend fun reveil(jeton: String, reveil: ReveilApi)
    suspend fun publierCles(jeton: String, publication: PublicationClesApi): EtatCles
    suspend fun paquets(jeton: String, membre: String): PaquetsMembre
    suspend fun envoyer(jeton: String, envoi: EnvoiMessage): AccuseDepot
    suspend fun relever(jeton: String, apres: Long, limite: Int): Releve
    suspend fun acquitter(jeton: String, seqs: List<Long>)
    /** @param chemin [CheminsApi.NOTES] ou [CheminsApi.AGENDA] : documents chiffrés par la clé de couple. */
    suspend fun releverNotes(jeton: String, depuis: Long, limite: Int, chemin: String = CheminsApi.NOTES): ReleveNotes

    /** Lève [ErreurReseau.Http] 409 `version_depassee`, avec la version actuelle, si [depot] repose sur une version dépassée. */
    suspend fun deposerNote(jeton: String, id: String, depot: DepotNote, chemin: String = CheminsApi.NOTES): NoteDeposee

    // Médias chiffrés, envoyés et reçus par morceaux (ADR 0003, section 5)

    /** @param persistant média d'une note, gardé jusqu'à [supprimerMedia] ; [id] choisi par le téléphone. */
    suspend fun creerMedia(jeton: String, taille: Long, persistant: Boolean = false, id: String? = null): MediaCree
    suspend fun supprimerMedia(jeton: String, id: String)
    suspend fun etatMedia(jeton: String, id: String): EtatMedia
    suspend fun envoyerMorceau(jeton: String, id: String, numero: Int, octets: ByteArray): EtatMedia
    suspend fun terminerMedia(jeton: String, id: String): EtatMedia
    suspend fun telechargerMorceau(jeton: String, id: String, numero: Int): ByteArray

    /** Tout est téléchargé : la purge du serveur peut commencer (ENF-RGPD-04). */
    suspend fun mediaRecu(jeton: String, id: String)

    /** Recherche de GIF relayée par le serveur (EF-MSG-04) : le fournisseur ne voit pas le téléphone. */
    suspend fun rechercherGifs(jeton: String, mots: String, suite: String?): ResultatsGifs =
        throw ErreurReseau.Http(404, null)

    suspend fun fichierGif(jeton: String, url: String): ByteArray = throw ErreurReseau.Http(404, null)

    // Sauvegarde quotidienne et transfert de téléphone (EF-CPT-08 et 09) : fichiers chiffrés par le téléphone

    /** Lève [ErreurReseau.Http] 409 `phrase_deja_utilisee` si un autre membre a la même phrase. */
    suspend fun deposerSauvegarde(jeton: String, localisateur: ByteArray, fichier: ByteArray): SauvegardeDeposee =
        throw ErreurReseau.Http(404, null)

    /** Sans compte. Lève [ErreurReseau.Http] 404 si aucune sauvegarde n'est rangée sous ce localisateur. */
    suspend fun recupererSauvegarde(localisateur: ByteArray): ByteArray = throw ErreurReseau.Http(404, null)

    suspend fun creerTransfert(jeton: String, fichier: ByteArray): TransfertCree = throw ErreurReseau.Http(404, null)

    /** Sans compte, une seule fois. Lève [ErreurReseau.Http] 404 si le transfert a expiré ou déjà servi. */
    suspend fun retirerTransfert(id: String): ByteArray = throw ErreurReseau.Http(404, null)

    suspend fun etatTransfert(jeton: String, id: String): EtatTransfert = throw ErreurReseau.Http(404, null)

    // Droits sur les données (ENF-RGPD-03)

    /** Ce que le serveur garde sur ce membre. */
    suspend fun mesDonnees(jeton: String): DonneesServeur = throw ErreurReseau.Http(404, null)

    /** Efface le compte de ce membre sur le serveur, tout de suite. */
    suspend fun effacerCompte(jeton: String): Unit = throw ErreurReseau.Http(404, null)
}

/** Même format JSON que le serveur : champs inconnus ignorés, pour qu'il puisse évoluer. */
val jsonApi = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "trame"
}

/**
 * [ApiCocooning] par HTTP avec Ktor. [client] reçoit l'adresse du serveur et le JSON ;
 * l'appli passe un client OkHttp ([creerClient]), les tests un moteur simulé.
 */
class ApiKtor(
    private val client: HttpClient,
    /** Reçoit la cause d'un échec réseau, pour le journal de l'appli (jamais de contenu). */
    private val journal: (Throwable) -> Unit = {},
) : ApiCocooning {

    override suspend fun creerEspace(demande: CreationEspace): Inscription =
        appel { client.post(CheminsApi.ESPACES) { json(demande) } }

    override suspend fun rejoindre(demande: RejoindreEspace): Inscription =
        appel { client.post(CheminsApi.REJOINDRE) { json(demande) } }

    override suspend fun remplacer(demande: RemplacerAppareil): Inscription =
        appel { client.post(CheminsApi.REMPLACER_APPAREIL) { json(demande) } }

    override suspend fun defi(appareil: String): Defi = appel { client.post(CheminsApi.DEFI) { json(DemandeDefi(appareil)) } }

    override suspend fun jeton(demande: DemandeJeton): Jeton = appel { client.post(CheminsApi.JETON) { json(demande) } }

    override suspend fun espace(jeton: String): EspaceApi = appel { client.get(CheminsApi.ESPACE) { bearerAuth(jeton) } }

    override suspend fun inviter(jeton: String): Invitation = appel { client.post(CheminsApi.INVITATIONS) { bearerAuth(jeton) } }

    override suspend fun reveil(jeton: String, reveil: ReveilApi) =
        appelSansCorps { client.put(CheminsApi.REVEIL) { bearerAuth(jeton); json(reveil) } }

    override suspend fun publierCles(jeton: String, publication: PublicationClesApi): EtatCles =
        appel { client.put(CheminsApi.CLES) { bearerAuth(jeton); json(publication) } }

    override suspend fun paquets(jeton: String, membre: String): PaquetsMembre =
        appel { client.get(CheminsApi.clesMembre(membre)) { bearerAuth(jeton) } }

    override suspend fun envoyer(jeton: String, envoi: EnvoiMessage): AccuseDepot =
        appel { client.post(CheminsApi.MESSAGES) { bearerAuth(jeton); json(envoi) } }

    override suspend fun relever(jeton: String, apres: Long, limite: Int): Releve = appel {
        client.get(CheminsApi.MESSAGES) {
            bearerAuth(jeton)
            parameter("apres", apres)
            parameter("limite", limite)
        }
    }

    override suspend fun acquitter(jeton: String, seqs: List<Long>) =
        appelSansCorps { client.post(CheminsApi.ACQUITTER) { bearerAuth(jeton); json(Acquittement(seqs)) } }

    override suspend fun releverNotes(jeton: String, depuis: Long, limite: Int, chemin: String): ReleveNotes = appel {
        client.get(chemin) {
            bearerAuth(jeton)
            parameter("depuis", depuis)
            parameter("limite", limite)
        }
    }

    override suspend fun deposerNote(jeton: String, id: String, depot: DepotNote, chemin: String): NoteDeposee =
        appel { client.put("$chemin/$id") { bearerAuth(jeton); json(depot) } }

    override suspend fun creerMedia(jeton: String, taille: Long, persistant: Boolean, id: String?): MediaCree =
        appel { client.post(CheminsApi.MEDIAS) { bearerAuth(jeton); json(CreationMedia(taille, persistant, id)) } }

    override suspend fun supprimerMedia(jeton: String, id: String) =
        appelSansCorps { client.delete(CheminsApi.media(id)) { bearerAuth(jeton) } }

    override suspend fun etatMedia(jeton: String, id: String): EtatMedia =
        appel { client.get(CheminsApi.media(id)) { bearerAuth(jeton) } }

    override suspend fun envoyerMorceau(jeton: String, id: String, numero: Int, octets: ByteArray): EtatMedia = appel {
        client.put(CheminsApi.morceau(id, numero)) {
            bearerAuth(jeton)
            contentType(ContentType.Application.OctetStream)
            setBody(octets)
        }
    }

    override suspend fun terminerMedia(jeton: String, id: String): EtatMedia =
        appel { client.post(CheminsApi.terminerMedia(id)) { bearerAuth(jeton) } }

    override suspend fun telechargerMorceau(jeton: String, id: String, numero: Int): ByteArray =
        verifier { client.get(CheminsApi.morceau(id, numero)) { bearerAuth(jeton) } }.bodyAsBytes()

    override suspend fun mediaRecu(jeton: String, id: String) =
        appelSansCorps { client.post(CheminsApi.mediaRecu(id)) { bearerAuth(jeton) } }

    override suspend fun rechercherGifs(jeton: String, mots: String, suite: String?): ResultatsGifs = appel {
        client.get(CheminsApi.GIFS) {
            bearerAuth(jeton)
            parameter("q", mots)
            if (suite != null) parameter("suite", suite)
        }
    }

    override suspend fun fichierGif(jeton: String, url: String): ByteArray =
        verifier { client.get(CheminsApi.FICHIER_GIF) { bearerAuth(jeton); parameter("url", url) } }.bodyAsBytes()

    override suspend fun deposerSauvegarde(jeton: String, localisateur: ByteArray, fichier: ByteArray): SauvegardeDeposee = appel {
        client.put(CheminsApi.SAUVEGARDE) {
            bearerAuth(jeton)
            header(CheminsApi.EN_TETE_LOCALISATEUR, Base64.getEncoder().encodeToString(localisateur))
            contentType(ContentType.Application.OctetStream)
            setBody(fichier)
        }
    }

    override suspend fun recupererSauvegarde(localisateur: ByteArray): ByteArray =
        verifier { client.post(CheminsApi.RECUPERER_SAUVEGARDE) { json(RecupererSauvegarde(localisateur)) } }.bodyAsBytes()

    override suspend fun creerTransfert(jeton: String, fichier: ByteArray): TransfertCree = appel {
        client.post(CheminsApi.TRANSFERTS) {
            bearerAuth(jeton)
            contentType(ContentType.Application.OctetStream)
            setBody(fichier)
        }
    }

    override suspend fun retirerTransfert(id: String): ByteArray =
        verifier { client.get(CheminsApi.transfert(id)) }.bodyAsBytes()

    override suspend fun etatTransfert(jeton: String, id: String): EtatTransfert =
        appel { client.get(CheminsApi.etatTransfert(id)) { bearerAuth(jeton) } }

    override suspend fun mesDonnees(jeton: String): DonneesServeur =
        appel { client.get(CheminsApi.MOI) { bearerAuth(jeton) } }

    override suspend fun effacerCompte(jeton: String) =
        appelSansCorps { client.delete(CheminsApi.MOI) { bearerAuth(jeton) } }

    private suspend inline fun <reified T> appel(requete: () -> HttpResponse): T = verifier(requete).body()

    private suspend inline fun appelSansCorps(requete: () -> HttpResponse) {
        verifier(requete)
    }

    private suspend inline fun verifier(requete: () -> HttpResponse): HttpResponse {
        val reponse = try {
            requete()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErreurReseau) {
            throw e
        } catch (e: Exception) {
            journal(e)
            throw ErreurReseau.HorsLigne(e)
        }
        if (!reponse.status.isSuccess()) {
            val erreur = runCatching { reponse.body<ErreurApi>() }.getOrNull()
            throw ErreurReseau.Http(reponse.status.value, erreur)
        }
        return reponse
    }

    private inline fun <reified T> HttpRequestBuilder.json(corps: T) {
        contentType(ContentType.Application.Json)
        setBody(corps)
    }

    companion object {
        /** L'API du serveur à [adresse], avec le client de l'appli. */
        fun pour(adresse: String, journal: (Throwable) -> Unit = {}): ApiCocooning = ApiKtor(creerClient(adresse), journal)

        /** Client de l'appli : OkHttp, TLS du système (ENF-SEC-05, pas d'épinglage), JSON de l'API. */
        fun creerClient(adresse: String): HttpClient = HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
            expectSuccess = false
            install(ContentNegotiation) { json(jsonApi) }
            defaultRequest { url(adresse.trimEnd('/') + "/") }
        }
    }
}
