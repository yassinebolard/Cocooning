package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.GifApi
import fr.agdc.cocooning.protocole.api.ResultatsGifs
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.slf4j.LoggerFactory
import java.net.URI

/**
 * Recherche de GIF (EF-MSG-04) par Klipy, au format de l'ancienne API Tenor v2, en passant par
 * ce serveur : Klipy reçoit les mots tapés dans la recherche de GIF et l'adresse du serveur,
 * jamais l'adresse des téléphones ni le contenu d'un message. Le GIF choisi est téléchargé par
 * le même chemin, puis chiffré et envoyé par le téléphone comme une photo.
 *
 * Sans clé (`gifs.cle` vide), la recherche est désactivée et répond 404 `gifs_desactives`.
 */
class RechercheGifs(private val config: ConfigServeur, private val client: HttpClient) {
    private val journal = LoggerFactory.getLogger(RechercheGifs::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    /** Domaine du fournisseur : seuls ses fichiers peuvent être relayés (pas de relais ouvert). */
    private val domaine: String = URI(config.gifsAdresse).host.orEmpty().split('.').takeLast(2).joinToString(".")

    suspend fun rechercher(mots: String, suite: String?): ResultatsGifs {
        verifierActive()
        val q = mots.trim().take(MOTS_MAX)
        if (q.isEmpty()) return ResultatsGifs(emptyList(), null)
        val reponse = try {
            client.get(config.gifsAdresse.trimEnd('/') + "/search") {
                parameter("q", q)
                parameter("key", config.gifsCle)
                parameter("limit", config.gifsResultats)
                parameter("media_filter", "gif,tinygif")
                parameter("contentfilter", "medium")
                parameter("locale", "fr_FR")
                if (!suite.isNullOrBlank()) parameter("pos", suite.take(64))
            }
        } catch (e: Exception) {
            journal.warn("Recherche de GIF injoignable : {}", e.message)
            throw indisponible()
        }
        if (!reponse.status.isSuccess()) {
            journal.warn("Recherche de GIF refusée : {}", reponse.status)
            throw indisponible()
        }
        return lire(reponse.bodyAsText())
    }

    internal fun lire(texte: String): ResultatsGifs {
        val racine = json.parseToJsonElement(texte).jsonObject
        val gifs = racine["results"]?.jsonArray.orEmpty().mapNotNull { element ->
            runCatching {
                val r = element.jsonObject
                val formats = r["media_formats"]!!.jsonObject
                val gif = formats["gif"]!!.jsonObject
                val apercu = (formats["tinygif"] as? JsonObject) ?: gif
                val dims = gif["dims"]?.jsonArray
                GifApi(
                    id = r["id"]!!.jsonPrimitive.content,
                    apercu = apercu["url"]!!.jsonPrimitive.content,
                    url = gif["url"]!!.jsonPrimitive.content,
                    largeur = dims?.getOrNull(0)?.jsonPrimitive?.int ?: 0,
                    hauteur = dims?.getOrNull(1)?.jsonPrimitive?.int ?: 0,
                    taille = gif["size"]?.jsonPrimitive?.longOrNull ?: 0,
                )
            }.getOrNull()?.takeIf { autorise(it.url) && autorise(it.apercu) }
        }
        val suite = racine["next"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "0" }
        return ResultatsGifs(gifs, suite)
    }

    /** Fichier d'un GIF du fournisseur, 15 Mo au plus (cahier, section 10). */
    suspend fun fichier(url: String): ByteArray {
        verifierActive()
        if (!autorise(url)) throw ErreurServeur(HttpStatusCode.BadRequest, "adresse_refusee", "Adresse hors du fournisseur de GIF")
        val reponse = try {
            client.get(url)
        } catch (e: Exception) {
            throw indisponible()
        }
        if (!reponse.status.isSuccess()) throw indisponible()
        reponse.headers["Content-Length"]?.toLongOrNull()?.let {
            if (it > TAILLE_MAX) throw ErreurServeur(HttpStatusCode.PayloadTooLarge, "gif_trop_gros", "GIF trop lourd")
        }
        val octets = reponse.bodyAsChannel().readRemaining(TAILLE_MAX + 1).readByteArray()
        if (octets.size > TAILLE_MAX) throw ErreurServeur(HttpStatusCode.PayloadTooLarge, "gif_trop_gros", "GIF trop lourd")
        return octets
    }

    /** Seulement en HTTPS, et seulement chez le fournisseur ou ses sous-domaines. */
    internal fun autorise(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val hote = uri.host?.lowercase() ?: return false
        return uri.scheme == "https" && domaine.isNotEmpty() && (hote == domaine || hote.endsWith(".$domaine"))
    }

    private fun verifierActive() {
        if (config.gifsCle.isBlank()) throw ErreurServeur(HttpStatusCode.NotFound, "gifs_desactives", "Recherche de GIF désactivée")
    }

    private fun indisponible() = ErreurServeur(HttpStatusCode.FailedDependency, "gifs_indisponibles", "Recherche de GIF indisponible")

    private companion object {
        const val MOTS_MAX = 100
        const val TAILLE_MAX = 15_000_000L
    }
}
