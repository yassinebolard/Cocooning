package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.ErreurApi
import fr.agdc.cocooning.protocole.api.EtatTransfert
import fr.agdc.cocooning.protocole.api.RecupererSauvegarde
import fr.agdc.cocooning.protocole.api.SauvegardeDeposee
import fr.agdc.cocooning.protocole.api.TransfertCree
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Base64

/** Sauvegarde quotidienne (EF-CPT-08) et transfert par QR code (EF-CPT-09), côté serveur. */
class SauvegardesTest {

    @get:Rule
    val dossier = TemporaryFolder()

    private class HorlogeReglable(var instant: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = instant
        fun avancer(duree: Duration) {
            instant = instant.plus(duree)
        }
    }

    private val horloge = HorlogeReglable(Instant.parse("2026-12-01T08:00:00Z"))

    private fun serveur(
        config: ConfigServeur = ConfigServeur(inscriptionsParHeure = 1000, restaurationsParHeure = 1000),
        test: suspend ApplicationTestBuilder.(HttpClient, Services) -> Unit,
    ) = testApplication {
        val services = Services(config.copy(dossierMedias = dossier.newFolder("donnees", "medias").path), Base.enMemoire(), horloge) {}
        application { cocooning(services) }
        val http = createClient { install(ContentNegotiation) { json(jsonCocooning) } }
        test(http, services)
    }

    private suspend fun couple(http: HttpClient): Pair<ClientSimule, ClientSimule> {
        val yassine = ClientSimule(http, "yassine")
        val alex = ClientSimule(http, "alex")
        val invitation = yassine.creerEspace().invitation!!
        assertEquals(HttpStatusCode.Created, alex.rejoindre(invitation.code).status)
        yassine.authentifier()
        alex.authentifier()
        return yassine to alex
    }

    private fun localisateur(graine: Int) = ByteArray(32) { (it + graine).toByte() }

    private suspend fun ClientSimule.deposer(localisateur: ByteArray, octets: ByteArray): HttpResponse =
        http.put(CheminsApi.SAUVEGARDE) {
            bearerAuth(jeton)
            header(CheminsApi.EN_TETE_LOCALISATEUR, Base64.getEncoder().encodeToString(localisateur))
            setBody(octets)
        }

    private suspend fun HttpClient.recuperer(localisateur: ByteArray): HttpResponse = post(CheminsApi.RECUPERER_SAUVEGARDE) {
        contentType(ContentType.Application.Json)
        setBody(RecupererSauvegarde(localisateur))
    }

    @Test
    fun `une sauvegarde deposee se retrouve avec la phrase seule`() = serveur { http, _ ->
        val (yassine, _) = couple(http)
        val fichier = ByteArray(200_000) { (it % 251).toByte() }
        val reponse = yassine.deposer(localisateur(1), fichier)
        assertEquals(HttpStatusCode.OK, reponse.status)
        assertEquals(200_000L, reponse.body<SauvegardeDeposee>().taille)

        val relue = http.recuperer(localisateur(1))
        assertEquals(HttpStatusCode.OK, relue.status)
        assertArrayEquals(fichier, relue.readRawBytes())
        assertEquals(HttpStatusCode.NotFound, http.recuperer(localisateur(2)).status)
    }

    @Test
    fun `la sauvegarde du jour remplace celle de la veille, meme avec une nouvelle phrase`() = serveur { http, _ ->
        val (yassine, _) = couple(http)
        yassine.deposer(localisateur(1), byteArrayOf(1, 2, 3))
        horloge.avancer(Duration.ofDays(1))
        yassine.authentifier()
        yassine.deposer(localisateur(5), byteArrayOf(4, 5))
        assertEquals(HttpStatusCode.NotFound, http.recuperer(localisateur(1)).status)
        assertArrayEquals(byteArrayOf(4, 5), http.recuperer(localisateur(5)).readRawBytes())
        val etat = http.get(CheminsApi.SAUVEGARDE) { bearerAuth(yassine.jeton) }.body<SauvegardeDeposee>()
        assertEquals(horloge.millis(), etat.deposeLe)
    }

    @Test
    fun `deux membres ne peuvent pas proteger leurs sauvegardes par la meme phrase`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        assertEquals(HttpStatusCode.OK, yassine.deposer(localisateur(1), byteArrayOf(1)).status)
        val refus = alex.deposer(localisateur(1), byteArrayOf(2))
        assertEquals(HttpStatusCode.Conflict, refus.status)
        assertEquals("phrase_deja_utilisee", refus.body<ErreurApi>().code)
        assertArrayEquals(byteArrayOf(1), http.recuperer(localisateur(1)).readRawBytes())
    }

    @Test
    fun `une sauvegarde trop grosse est refusee sans rien remplacer`() =
        serveur(ConfigServeur(inscriptionsParHeure = 1000, tailleMaxSauvegarde = 1000)) { http, _ ->
            val (yassine, _) = couple(http)
            yassine.deposer(localisateur(1), byteArrayOf(9))
            assertEquals(HttpStatusCode.PayloadTooLarge, yassine.deposer(localisateur(1), ByteArray(1001)).status)
            assertArrayEquals(byteArrayOf(9), http.recuperer(localisateur(1)).readRawBytes())
        }

    @Test
    fun `deposer exige un appareil inscrit et un localisateur`() = serveur { http, _ ->
        val (yassine, _) = couple(http)
        assertEquals(HttpStatusCode.Unauthorized, http.put(CheminsApi.SAUVEGARDE) { setBody(byteArrayOf(1)) }.status)
        val sansLocalisateur = http.put(CheminsApi.SAUVEGARDE) {
            bearerAuth(yassine.jeton)
            setBody(byteArrayOf(1))
        }
        assertEquals(HttpStatusCode.BadRequest, sansLocalisateur.status)
        assertEquals(HttpStatusCode.BadRequest, yassine.deposer(ByteArray(8), byteArrayOf(1)).status)
    }

    @Test
    fun `les essais de restauration sont limites par adresse`() =
        serveur(ConfigServeur(inscriptionsParHeure = 1000, restaurationsParHeure = 2)) { http, _ ->
            http.recuperer(localisateur(1))
            http.recuperer(localisateur(2))
            assertEquals(HttpStatusCode.TooManyRequests, http.recuperer(localisateur(3)).status)
        }

    @Test
    fun `un transfert se retire une seule fois et l'ancien telephone le voit`() = serveur { http, _ ->
        val (yassine, _) = couple(http)
        val contenu = ByteArray(5000) { it.toByte() }
        val depot = http.post(CheminsApi.TRANSFERTS) {
            bearerAuth(yassine.jeton)
            setBody(contenu)
        }
        assertEquals(HttpStatusCode.Created, depot.status)
        val transfert = depot.body<TransfertCree>()
        assertEquals(horloge.millis() + Duration.ofMinutes(15).toMillis(), transfert.expireLe)

        val etatAvant = http.get(CheminsApi.etatTransfert(transfert.id)) { bearerAuth(yassine.jeton) }.body<EtatTransfert>()
        assertFalse(etatAvant.recupere)

        val retrait = http.get(CheminsApi.transfert(transfert.id))
        assertEquals(HttpStatusCode.OK, retrait.status)
        assertArrayEquals(contenu, retrait.readRawBytes())
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.transfert(transfert.id)).status)

        val etatApres = http.get(CheminsApi.etatTransfert(transfert.id)) { bearerAuth(yassine.jeton) }.body<EtatTransfert>()
        assertTrue(etatApres.recupere)
    }

    @Test
    fun `un transfert expire au bout de quinze minutes et seul son auteur en voit l'etat`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        val transfert = http.post(CheminsApi.TRANSFERTS) {
            bearerAuth(yassine.jeton)
            setBody(byteArrayOf(1, 2))
        }.body<TransfertCree>()
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.etatTransfert(transfert.id)) { bearerAuth(alex.jeton) }.status)
        horloge.avancer(Duration.ofMinutes(16))
        yassine.authentifier()
        assertTrue(http.get(CheminsApi.etatTransfert(transfert.id)) { bearerAuth(yassine.jeton) }.body<EtatTransfert>().expire)
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.transfert(transfert.id)).status)
        services.sauvegardes.purger()
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.etatTransfert(transfert.id)) { bearerAuth(yassine.jeton) }.status)
    }

    @Test
    fun `un identifiant de transfert invente ne donne rien`() = serveur { http, _ ->
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.transfert("abc")).status)
    }

    @Test
    fun `le dossier des sauvegardes est a cote de celui des medias par defaut`() {
        assertEquals(java.io.File("/var/lib/cocooning/sauvegardes").path, ConfigServeur(dossierMedias = "/var/lib/cocooning/medias").dossierSauvegardesEffectif)
        assertEquals("/ailleurs", ConfigServeur(dossierSauvegardes = "/ailleurs").dossierSauvegardesEffectif)
    }
}
