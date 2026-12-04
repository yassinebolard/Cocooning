package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReveilTest {
    private val paire = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val pem = "-----BEGIN PRIVATE KEY-----\n" +
        Base64.getMimeEncoder().encodeToString(paire.private.encoded) + "\n-----END PRIVATE KEY-----\n"
    private val compte = CompteServiceFcm("cocooning-test", "fcm@cocooning-test.iam.gserviceaccount.com", pem)
    private val horloge = Clock.fixed(Instant.parse("2026-11-29T08:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `le JWT est signe par la cle du compte de service`() {
        val jwt = ReveilleurFcm(compte, HttpClient(MockEngine { respond("") }), horloge).assertion()
        val (entete, corps, signature) = jwt.split('.')
        val verif = Signature.getInstance("SHA256withRSA").apply {
            initVerify(paire.public as RSAPublicKey)
            update("$entete.$corps".toByteArray())
        }
        assertTrue(verif.verify(Base64.getUrlDecoder().decode(signature)))
        val revendications = Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(corps))).jsonObject
        assertEquals(compte.email, revendications["iss"]?.jsonPrimitive?.content)
        assertEquals(ReveilleurFcm.PORTEE, revendications["scope"]?.jsonPrimitive?.content)
        assertEquals("1795939200", revendications["iat"]?.jsonPrimitive?.content)
    }

    @Test
    fun `un jeton FCM inconnu de Google est signale pour etre oublie`() = runTest {
        val moteur = MockEngine { requete ->
            if (requete.url.host == "oauth2.googleapis.com") {
                respond("""{"access_token":"acces-1","expires_in":3600}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("""{"error":{"status":"NOT_FOUND"}}""", HttpStatusCode.NotFound)
            }
        }
        val oublies = mutableListOf<String>()
        ReveilleurFcm(compte, HttpClient(moteur), horloge, surJetonInconnu = { oublies += it })
            .reveiller(ReveilApi(TypeReveil.Fcm, "jeton-mort"))
        assertEquals(listOf("jeton-mort"), oublies)
    }

    @Test
    fun `un reveil FCM demande un jeton OAuth une fois puis envoie un message sans contenu`() = runTest {
        val envois = mutableListOf<String>()
        var echanges = 0
        val moteur = MockEngine { requete ->
            when {
                requete.url.host == "oauth2.googleapis.com" -> {
                    echanges++
                    respond(
                        """{"access_token":"acces-1","expires_in":3600}""",
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                requete.url.encodedPath == "/v1/projects/cocooning-test/messages:send" -> {
                    assertEquals("Bearer acces-1", requete.headers[HttpHeaders.Authorization])
                    envois += String(requete.body.toByteArray())
                    respond("{}")
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val fcm = ReveilleurFcm(compte, HttpClient(moteur), horloge)
        fcm.reveiller(ReveilApi(TypeReveil.Fcm, "jeton-telephone"))
        fcm.reveiller(ReveilApi(TypeReveil.Fcm, "jeton-telephone"))
        fcm.reveiller(ReveilApi(TypeReveil.Ntfy, "sujet"))

        assertEquals(1, echanges)
        assertEquals(2, envois.size)
        val message = Json.parseToJsonElement(envois.first()).jsonObject["message"]!!.jsonObject
        assertEquals("jeton-telephone", message["token"]?.jsonPrimitive?.content)
        assertEquals("""{"r":"1"}""", message["data"].toString())
        assertEquals("HIGH", message["android"]!!.jsonObject["priority"]?.jsonPrimitive?.content)
        assertTrue("notification" !in message)
    }

    @Test
    fun `chaque reveil part par sa voie`() = runTest {
        val ntfy = mutableListOf<ReveilApi>()
        val fcm = mutableListOf<ReveilApi>()
        val reveilleur = ReveilleurCocooning(Reveilleur { ntfy += it }, Reveilleur { fcm += it })
        reveilleur.reveiller(ReveilApi(TypeReveil.Ntfy, "sujet"))
        reveilleur.reveiller(ReveilApi(TypeReveil.Fcm, "jeton"))
        reveilleur.reveiller(ReveilApi(TypeReveil.Aucun))
        assertEquals(listOf("sujet"), ntfy.map { it.cible })
        assertEquals(listOf("jeton"), fcm.map { it.cible })
    }
}
