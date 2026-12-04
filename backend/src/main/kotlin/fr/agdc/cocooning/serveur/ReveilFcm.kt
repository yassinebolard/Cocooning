package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.io.File
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Clock
import java.util.Base64

/**
 * Compte de service Firebase : les seuls champs utiles du fichier JSON téléchargé dans la console.
 * Le fichier reste hors du dépôt (chemin dans `reveil.fcm.compteService`).
 */
@Serializable
class CompteServiceFcm(
    @SerialName("project_id") val projet: String,
    @SerialName("client_email") val email: String,
    @SerialName("private_key") val clePrivee: String,
    @SerialName("token_uri") val adresseJeton: String = "https://oauth2.googleapis.com/token",
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun lire(fichier: File): CompteServiceFcm = json.decodeFromString(serializer(), fichier.readText())
    }
}

/**
 * Réveil par Firebase Cloud Messaging, API HTTP v1, sans le SDK Admin de Google : un jeton OAuth
 * est obtenu en signant un JWT avec la clé du compte de service, puis gardé jusqu'à son expiration.
 *
 * Le message ne porte que des données (aucune notification affichée par le système) et aucun
 * contenu : `{"r": "1"}` (ENF-SEC-07). Priorité haute, pour réveiller un téléphone en veille ;
 * l'appli affiche ensuite elle-même sa notification.
 */
class ReveilleurFcm(
    private val compte: CompteServiceFcm,
    private val client: HttpClient,
    private val horloge: Clock = Clock.systemUTC(),
    private val adresseFcm: String = "https://fcm.googleapis.com",
    /** Appelé avec un jeton que Google ne connaît plus : le serveur l'oublie. */
    private val surJetonInconnu: suspend (String) -> Unit = {},
) : Reveilleur {
    private val journal = LoggerFactory.getLogger(ReveilleurFcm::class.java)
    private val cle: PrivateKey = lireCle(compte.clePrivee)
    private val verrou = Mutex()
    private var acces: Pair<String, Long>? = null

    override suspend fun reveiller(reveil: ReveilApi) {
        if (reveil.type != TypeReveil.Fcm || reveil.cible.isBlank()) return
        runCatching {
            var reponse = envoyer(reveil.cible, jetonAcces())
            if (reponse.status == HttpStatusCode.Unauthorized) {
                verrou.withLock { acces = null }
                reponse = envoyer(reveil.cible, jetonAcces())
            }
            when {
                reponse.status.isSuccess() -> journal.info("Réveil FCM envoyé")
                // Jeton FCM périmé (appli désinstallée) : le téléphone en enverra un neuf à son retour.
                reponse.status == HttpStatusCode.NotFound -> {
                    journal.info("Jeton FCM inconnu de Google : oublié, l'appareil en redonnera un à sa prochaine relève")
                    surJetonInconnu(reveil.cible)
                }
                else -> journal.warn("Réveil FCM refusé : {} {}", reponse.status, reponse.bodyAsText().take(300))
            }
        }.onFailure { journal.warn("Réveil FCM impossible : {}", it.message) }
    }

    private suspend fun envoyer(jetonFcm: String, acces: String): HttpResponse =
        client.post("$adresseFcm/v1/projects/${compte.projet}/messages:send") {
            bearerAuth(acces)
            contentType(ContentType.Application.Json)
            setBody(corps(jetonFcm).toString())
        }

    /** Jeton OAuth valable encore au moins une minute ; un seul échange à la fois. */
    private suspend fun jetonAcces(): String = verrou.withLock {
        acces?.let { (valeur, expire) -> if (expire - 60_000 > horloge.millis()) return@withLock valeur }
        val reponse = client.submitForm(
            compte.adresseJeton,
            parameters {
                append("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer")
                append("assertion", assertion())
            },
        )
        check(reponse.status.isSuccess()) { "Jeton OAuth refusé : ${reponse.status}" }
        val corps = json.decodeFromString(ReponseJeton.serializer(), reponse.bodyAsText())
        acces = corps.jeton to horloge.millis() + corps.duree * 1000
        corps.jeton
    }

    /** JWT RS256 du compte de service, valable une heure, pour la seule portée FCM. */
    internal fun assertion(): String {
        val maintenant = horloge.millis() / 1000
        val entete = """{"alg":"RS256","typ":"JWT"}"""
        val revendications = buildJsonObject {
            put("iss", compte.email)
            put("scope", PORTEE)
            put("aud", compte.adresseJeton)
            put("iat", maintenant)
            put("exp", maintenant + 3600)
        }.toString()
        val signe = "${b64(entete.toByteArray())}.${b64(revendications.toByteArray())}"
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(cle)
            update(signe.toByteArray())
            sign()
        }
        return "$signe.${b64(signature)}"
    }

    @Serializable
    private class ReponseJeton(
        @SerialName("access_token") val jeton: String,
        @SerialName("expires_in") val duree: Long = 3600,
    )

    companion object {
        const val PORTEE = "https://www.googleapis.com/auth/firebase.messaging"
        private val json = Json { ignoreUnknownKeys = true }

        /** Le réveilleur FCM de [config], ou un réveilleur muet si aucun compte de service n'est donné. */
        fun depuis(config: ConfigServeur, client: HttpClient, surJetonInconnu: suspend (String) -> Unit = {}): Reveilleur {
            val chemin = config.fcmCompteService
            if (chemin.isBlank()) {
                val journal = LoggerFactory.getLogger(ReveilleurFcm::class.java)
                return Reveilleur { journal.debug("FCM non configuré : l'appareil relèvera à son prochain réveil périodique") }
            }
            return ReveilleurFcm(CompteServiceFcm.lire(File(chemin)), client, surJetonInconnu = surJetonInconnu)
        }

        /** Corps d'un message FCM : données seules, priorité haute, sans contenu. */
        internal fun corps(jetonFcm: String): JsonObject = buildJsonObject {
            putJsonObject("message") {
                put("token", jetonFcm)
                putJsonObject("data") { put("r", "1") }
                putJsonObject("android") {
                    put("priority", "HIGH")
                    // Au-delà, le téléphone aura relevé sa boîte par le réveil périodique.
                    put("ttl", "86400s")
                }
            }
        }

        private fun lireCle(pem: String): PrivateKey {
            val base64 = pem.lineSequence().filterNot { it.startsWith("-----") }.joinToString("").trim()
            return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getMimeDecoder().decode(base64)))
        }

        private fun b64(octets: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(octets)
    }
}
