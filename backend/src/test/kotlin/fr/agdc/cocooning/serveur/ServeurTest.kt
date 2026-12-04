package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.NoteDeposee
import fr.agdc.cocooning.protocole.api.ReleveNotes
import fr.agdc.cocooning.protocole.api.DepotNote
import fr.agdc.cocooning.protocole.api.AccuseDepot
import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.CreationMedia
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.ErreurApi
import fr.agdc.cocooning.protocole.api.EtatMedia
import fr.agdc.cocooning.protocole.api.Invitation
import fr.agdc.cocooning.protocole.api.MediaCree
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TrameTempsReel
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.parameter
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Collections

/**
 * Tests d'intégration : le vrai serveur Ktor, sa base SQLite en mémoire, et deux téléphones
 * simulés (Yassine et Alex) qui passent par l'API HTTP comme le fera l'appli.
 */
class ServeurTest {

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

    private val horloge = HorlogeReglable(Instant.parse("2026-11-27T20:00:00Z"))
    private val reveils: MutableList<ReveilApi> = Collections.synchronizedList(mutableListOf())

    private fun serveur(
        config: ConfigServeur = ConfigServeur(inscriptionsParHeure = 1000, tailleMorceau = 64 * 1024),
        test: suspend ApplicationTestBuilder.(HttpClient, Services) -> Unit,
    ) = testApplication {
        val services = Services(
            config.copy(dossierMedias = dossier.newFolder().path),
            Base.enMemoire(),
            horloge,
            Reveilleur { reveils.add(it) },
        )
        application { cocooning(services) }
        val http = createClient {
            install(ContentNegotiation) { json(jsonCocooning) }
            install(WebSockets)
        }
        test(http, services)
    }

    /** Yassine crée l'espace, Alex le rejoint, chacun s'authentifie et publie ses clés. */
    private suspend fun couple(http: HttpClient): Pair<ClientSimule, ClientSimule> {
        val yassine = ClientSimule(http, "yassine")
        val alex = ClientSimule(http, "alex")
        val invitation = yassine.creerEspace().invitation!!
        assertEquals(HttpStatusCode.Created, alex.rejoindre(invitation.code).status)
        listOf(yassine, alex).forEach {
            it.authentifier()
            it.publierCles()
        }
        return yassine to alex
    }

    @Test
    fun `sonde de sante sans authentification`() = serveur { http, _ ->
        val reponse = http.get(CHEMIN_SANTE)
        assertEquals(HttpStatusCode.OK, reponse.status)
        assertEquals("ok", reponse.bodyAsText())
    }

    @Test
    fun `parcours complet - inscription, cles, message chiffre, releve et acquittement`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        assertEquals(yassine.inscription.espace, alex.inscription.espace)
        assertEquals(1, alex.inscription.numero)

        val espace = yassine.espace()
        assertEquals(2, espace.membres.size)
        assertEquals(listOf(alex.appareil), espace.membres.single { it.id == alex.membre }.appareils.map { it.id })

        // Yassine récupère le paquet de Alex : une pré-clé unique part, elle ne sera jamais redonnée.
        val paquet = yassine.paquetsMembre(alex.membre).paquets.single()
        assertArrayEquals(alex.identite, paquet.identite)
        assertEquals(1, paquet.preCleUnique!!.id)
        assertEquals(99, alex.etatCles().preClesUniquesRestantes)
        assertEquals(2, yassine.paquetsMembre(alex.membre).paquets.single().preCleUnique!!.id)

        val chiffre = octetsAleatoires(180)
        val depot = yassine.envoyer("m-1", alex.appareil to chiffre)
        assertEquals(HttpStatusCode.Created, depot.status)
        val accuse = depot.body<AccuseDepot>()
        assertEquals(horloge.millis(), accuse.deposeLe)

        // Renvoi après une coupure : même accusé, aucun doublon.
        assertEquals(accuse, yassine.envoyer("m-1", alex.appareil to chiffre).body<AccuseDepot>())

        val releve = alex.relever()
        val recu = releve.messages.single()
        assertArrayEquals(chiffre, recu.contenu)
        assertEquals("m-1", recu.id)
        assertEquals(yassine.membre, recu.expediteurMembre)
        assertEquals(yassine.appareil, recu.expediteurAppareil)
        assertEquals(1, recu.expediteurNumero)
        assertFalse(releve.suite)
        assertTrue("Rien pour l'expéditeur", yassine.relever().messages.isEmpty())

        assertEquals(HttpStatusCode.NoContent, alex.acquitter(listOf(recu.seq)).status)
        assertTrue(alex.relever().messages.isEmpty())
    }

    @Test
    fun `releve par pages, dans l'ordre d'arrivee`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        repeat(5) { yassine.envoyer("m-$it", alex.appareil to byteArrayOf(it.toByte())) }
        val page1 = alex.relever(limite = 3)
        assertEquals(listOf("m-0", "m-1", "m-2"), page1.messages.map { it.id })
        assertTrue(page1.suite)
        val page2 = alex.relever(apres = page1.messages.last().seq, limite = 3)
        assertEquals(listOf("m-3", "m-4"), page2.messages.map { it.id })
        assertFalse(page2.suite)
    }

    @Test
    fun `on n'acquitte pas les messages d'un autre appareil`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        yassine.envoyer("m-1", alex.appareil to byteArrayOf(1))
        val seq = alex.relever().messages.single().seq
        yassine.acquitter(listOf(seq))
        assertEquals(1, alex.relever().messages.size)
    }

    @Test
    fun `sans jeton, ou avec un jeton expire, tout est refuse`() = serveur { http, _ ->
        val (_, alex) = couple(http)
        assertEquals(HttpStatusCode.Unauthorized, http.get(CheminsApi.ESPACE).status)
        assertEquals(HttpStatusCode.Unauthorized, http.get(CheminsApi.ESPACE) { bearerAuth("faux") }.status)
        horloge.avancer(Duration.ofMinutes(16))
        assertEquals(HttpStatusCode.Unauthorized, http.get(CheminsApi.ESPACE) { bearerAuth(alex.jeton) }.status)
        alex.authentifier()
        assertEquals(HttpStatusCode.OK, http.get(CheminsApi.ESPACE) { bearerAuth(alex.jeton) }.status)
    }

    @Test
    fun `defi a usage unique, signature d'une autre cle refusee`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val defi = alex.demanderDefi().defi
        // Signé par la clé de Yassine : refusé, et le défi est consommé quand même.
        assertEquals(HttpStatusCode.Unauthorized, alex.demanderJeton(defi, alex.signer(defi, yassine.cles)).status)
        assertEquals(HttpStatusCode.Unauthorized, alex.demanderJeton(defi, alex.signer(defi)).status)

        val autre = alex.demanderDefi().defi
        assertEquals(HttpStatusCode.OK, alex.demanderJeton(autre, alex.signer(autre)).status)
        assertEquals(HttpStatusCode.Unauthorized, alex.demanderJeton(autre, alex.signer(autre)).status)

        val expire = alex.demanderDefi().defi
        horloge.avancer(Duration.ofSeconds(61))
        assertEquals(HttpStatusCode.Unauthorized, alex.demanderJeton(expire, alex.signer(expire)).status)
    }

    @Test
    fun `invitation a usage unique, espace limite a deux, code expire`() = serveur { http, _ ->
        val yassine = ClientSimule(http, "yassine")
        val code = yassine.creerEspace().invitation!!.code
        assertEquals(8, code.length)
        assertEquals(HttpStatusCode.Created, ClientSimule(http, "alex").rejoindre(code.lowercase()).status)
        assertEquals(HttpStatusCode.NotFound, ClientSimule(http, "intrus").rejoindre(code).status)

        yassine.authentifier()
        val nouveau = http.post(CheminsApi.INVITATIONS) { bearerAuth(yassine.jeton) }.body<Invitation>()
        val refus = ClientSimule(http, "troisieme").rejoindre(nouveau.code)
        assertEquals(HttpStatusCode.Conflict, refus.status)
        assertEquals("espace_complet", refus.body<ErreurApi>().code)

        val autre = ClientSimule(http, "autre").creerEspace().invitation!!
        horloge.avancer(Duration.ofHours(25))
        assertEquals(HttpStatusCode.NotFound, ClientSimule(http, "tard").rejoindre(autre.code).status)
    }

    @Test
    fun `cle d'authentification qui n'est pas EC P-256 refusee`() = serveur { http, _ ->
        val rsa = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val reponse = http.post(CheminsApi.ESPACES) {
            json(fr.agdc.cocooning.protocole.api.CreationEspace(rsa.public.encoded, ByteArray(32)))
        }
        assertEquals(HttpStatusCode.BadRequest, reponse.status)
        assertEquals("cle_invalide", reponse.body<ErreurApi>().code)
    }

    @Test
    fun `chaque appareil actif du membre vise doit etre servi`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val aMoi = yassine.envoyer("m-1", yassine.appareil to byteArrayOf(1))
        assertEquals(HttpStatusCode.Conflict, aMoi.status)
        assertEquals(listOf(yassine.appareil), aMoi.body<ErreurApi>().appareils!!.enTrop)

        val inconnu = yassine.envoyer("m-2", "appareil-inconnu" to byteArrayOf(1))
        assertEquals(listOf("appareil-inconnu"), inconnu.body<ErreurApi>().appareils!!.enTrop)

        val enDouble = yassine.envoyer("m-3", alex.appareil to byteArrayOf(1), alex.appareil to byteArrayOf(2))
        assertEquals(HttpStatusCode.BadRequest, enDouble.status)
        assertTrue(alex.relever().messages.isEmpty())
    }

    @Test
    fun `un message trop gros est refuse`() = serveur(ConfigServeur(inscriptionsParHeure = 1000, tailleMaxEnveloppe = 1024)) { http, _ ->
        val (yassine, alex) = couple(http)
        assertEquals(HttpStatusCode.PayloadTooLarge, yassine.envoyer("m-1", alex.appareil to ByteArray(1025)).status)
        assertEquals(HttpStatusCode.Created, yassine.envoyer("m-2", alex.appareil to ByteArray(1024)).status)
    }

    @Test
    fun `deux espaces ne se voient pas`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val (autre, _) = couple(http)
        assertEquals(HttpStatusCode.NotFound, autre.paquets(alex.membre).status)
        val intrusion = autre.envoyer("m-1", alex.appareil to byteArrayOf(1))
        assertEquals(HttpStatusCode.Conflict, intrusion.status)
        assertTrue(alex.relever().messages.isEmpty())
        assertEquals(2, yassine.espace().membres.size)
    }

    @Test
    fun `l'identite publiee d'un appareil est figee`() = serveur { http, _ ->
        val (yassine, _) = couple(http)
        val reponse = http.put(CheminsApi.CLES) {
            bearerAuth(yassine.jeton)
            json(
                fr.agdc.cocooning.protocole.api.PublicationClesApi(
                    1, octetsAleatoires(33),
                    fr.agdc.cocooning.protocole.api.PreCleApi(2, octetsAleatoires(33), octetsAleatoires(64)),
                    fr.agdc.cocooning.protocole.api.PreCleApi(2, octetsAleatoires(1569), octetsAleatoires(64)),
                    emptyList(),
                ),
            )
        }
        assertEquals(HttpStatusCode.Conflict, reponse.status)
        assertEquals("identite_figee", reponse.body<ErreurApi>().code)
        // Republier la même identité avec de nouvelles pré-clés est permis (recharge).
        assertEquals(150, yassine.publierCles(101..150).preClesUniquesRestantes)
    }

    @Test
    fun `nouveau telephone de Alex avec son secret de recuperation`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        yassine.envoyer("avant", alex.appareil to byteArrayOf(1))
        val ancienAppareil = alex.appareil
        val ancienJeton = alex.jeton

        assertEquals(HttpStatusCode.Forbidden, alex.remplacerTelephone(octetsAleatoires(32)).status)
        assertEquals(HttpStatusCode.Created, alex.remplacerTelephone().status)
        assertTrue(alex.appareil != ancienAppareil)
        assertEquals("Même numéro : l'autre côté voit l'identité changer", 1, alex.inscription.numero)

        // L'ancien téléphone est coupé, sa boîte vidée.
        assertEquals(HttpStatusCode.Unauthorized, http.get(CheminsApi.ESPACE) { bearerAuth(ancienJeton) }.status)
        alex.authentifier()
        assertTrue(alex.relever().messages.isEmpty())

        // Yassine voit le nouvel appareil, et ne peut plus écrire à l'ancien.
        val appareils = yassine.espace().membres.single { it.id == alex.membre }.appareils.map { it.id }
        assertEquals(listOf(alex.appareil), appareils)
        val versAncien = yassine.envoyer("apres-1", ancienAppareil to byteArrayOf(2))
        assertEquals(listOf(ancienAppareil), versAncien.body<ErreurApi>().appareils!!.enTrop)
        assertTrue("Pas de clés publiées pour le nouveau téléphone", yassine.paquetsMembre(alex.membre).paquets.isEmpty())

        alex.publierCles()
        assertEquals(HttpStatusCode.Created, yassine.envoyer("apres-2", alex.appareil to byteArrayOf(3)).status)
        assertEquals(listOf("apres-2"), alex.relever().messages.map { it.id })
    }

    @Test
    fun `media chiffre envoye par morceaux, repris, telecharge puis purge`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        val media = octetsAleatoires(150_000) // 3 morceaux de 64 Kio, le dernier plus court
        val cree = http.post(CheminsApi.MEDIAS) {
            bearerAuth(yassine.jeton)
            json(CreationMedia(media.size.toLong()))
        }.body<MediaCree>()
        assertEquals(3, cree.nombreMorceaux)
        val morceaux = media.toList().chunked(cree.tailleMorceau).map { it.toByteArray() }

        suspend fun envoyer(n: Int, octets: ByteArray) =
            http.put(CheminsApi.morceau(cree.id, n)) { bearerAuth(yassine.jeton); setBody(octets) }

        assertEquals(HttpStatusCode.BadRequest, envoyer(0, morceaux[0].copyOf(100)).status)
        assertEquals(HttpStatusCode.OK, envoyer(0, morceaux[0]).status)
        assertEquals(HttpStatusCode.OK, envoyer(2, morceaux[2]).status)
        // Coupure : terminer est refusé tant qu'il manque un morceau, l'état dit lequel.
        assertEquals(HttpStatusCode.Conflict, http.post(CheminsApi.terminerMedia(cree.id)) { bearerAuth(yassine.jeton) }.status)
        val etat = http.get(CheminsApi.media(cree.id)) { bearerAuth(yassine.jeton) }.body<EtatMedia>()
        assertEquals(listOf(0, 2), etat.morceauxRecus)
        // Seul l'auteur envoie.
        assertEquals(HttpStatusCode.Forbidden, http.put(CheminsApi.morceau(cree.id, 1)) { bearerAuth(alex.jeton); setBody(morceaux[1]) }.status)
        assertEquals(HttpStatusCode.OK, envoyer(1, morceaux[1]).status)
        assertTrue(http.post(CheminsApi.terminerMedia(cree.id)) { bearerAuth(yassine.jeton) }.body<EtatMedia>().termine)

        val recu = (0 until 3).map { http.get(CheminsApi.morceau(cree.id, it)) { bearerAuth(alex.jeton) }.readRawBytes() }
        assertArrayEquals(media, recu.reduce { a, b -> a + b })

        // Pas de purge avant 30 jours après la réception par tous.
        assertEquals(HttpStatusCode.NoContent, http.post(CheminsApi.mediaRecu(cree.id)) { bearerAuth(alex.jeton) }.status)
        horloge.avancer(Duration.ofDays(29))
        services.purger()
        alex.authentifier()
        assertEquals(HttpStatusCode.OK, http.get(CheminsApi.media(cree.id)) { bearerAuth(alex.jeton) }.status)
        horloge.avancer(Duration.ofDays(2))
        services.purger()
        alex.authentifier()
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.media(cree.id)) { bearerAuth(alex.jeton) }.status)
        assertEquals(0, services.medias.occupe())
    }

    @Test
    fun `media de note - identifiant choisi, garde au-dela de 30 jours, supprime par l'autre membre`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        val id = "3f2b6c1e-8d4a-4f7e-9b1a-2c5d6e7f8a9b"
        val octets = octetsAleatoires(1000)
        val cree = http.post(CheminsApi.MEDIAS) { bearerAuth(yassine.jeton); json(CreationMedia(1000, persistant = true, id = id)) }.body<MediaCree>()
        assertEquals(id, cree.id)
        // Le même identifiant deux fois, ou un identifiant qui n'est pas un UUID : refusé.
        assertEquals(HttpStatusCode.Conflict, http.post(CheminsApi.MEDIAS) { bearerAuth(alex.jeton); json(CreationMedia(10, persistant = true, id = id)) }.status)
        assertEquals(HttpStatusCode.BadRequest, http.post(CheminsApi.MEDIAS) { bearerAuth(alex.jeton); json(CreationMedia(10, id = "../x")) }.status)
        http.put(CheminsApi.morceau(id, 0)) { bearerAuth(yassine.jeton); setBody(octets) }
        http.post(CheminsApi.terminerMedia(id)) { bearerAuth(yassine.jeton) }
        http.post(CheminsApi.mediaRecu(id)) { bearerAuth(alex.jeton) }
        horloge.avancer(Duration.ofDays(400))
        services.purger()
        alex.authentifier()
        yassine.authentifier()
        assertArrayEquals(octets, http.get(CheminsApi.morceau(id, 0)) { bearerAuth(alex.jeton) }.readRawBytes())
        // Un média de message ne se supprime pas à la main.
        val message = http.post(CheminsApi.MEDIAS) { bearerAuth(yassine.jeton); json(CreationMedia(10)) }.body<MediaCree>()
        assertEquals(HttpStatusCode.Forbidden, http.delete(CheminsApi.media(message.id)) { bearerAuth(alex.jeton) }.status)
        assertEquals(HttpStatusCode.NoContent, http.delete(CheminsApi.media(id)) { bearerAuth(alex.jeton) }.status)
        assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.media(id)) { bearerAuth(yassine.jeton) }.status)
    }

    @Test
    fun `media d'un autre espace introuvable, stockage plein refuse`() =
        serveur(ConfigServeur(inscriptionsParHeure = 1000, tailleMorceau = 64 * 1024, quotaMedias = 1_000_000)) { http, _ ->
            val (yassine, _) = couple(http)
            val (autre, _) = couple(http)
            val cree = http.post(CheminsApi.MEDIAS) { bearerAuth(yassine.jeton); json(CreationMedia(900_000)) }.body<MediaCree>()
            assertEquals(HttpStatusCode.NotFound, http.get(CheminsApi.media(cree.id)) { bearerAuth(autre.jeton) }.status)
            // 900 000 + 100 000 > 95 % de 1 000 000.
            val plein = http.post(CheminsApi.MEDIAS) { bearerAuth(yassine.jeton); json(CreationMedia(100_000)) }
            assertEquals(HttpStatusCode.InsufficientStorage, plein.status)
        }

    @Test
    fun `un message jamais releve est efface au bout de 30 jours`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        yassine.envoyer("m-1", alex.appareil to byteArrayOf(1))
        horloge.avancer(Duration.ofDays(31))
        services.purger()
        alex.authentifier()
        assertTrue(alex.relever().messages.isEmpty())
    }

    @Test
    fun `temps reel - annonce des nouveaux messages et ephemere relaye`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        val nouveaux = CompletableDeferred<String>()
        val ephemere = CompletableDeferred<TrameTempsReel.Ephemere>()
        val pret = CompletableDeferred<Unit>()

        kotlinx.coroutines.coroutineScope {
        val ecoute = launchEcoute(http, alex, pret, nouveaux, ephemere)
        withTimeout(5_000) {
            pret.await()
            while (!services.tempsReel.connecte(alex.appareil)) kotlinx.coroutines.delay(10)
        }
        yassine.envoyer("m-1", alex.appareil to byteArrayOf(1))
        assertTrue(withTimeout(5_000) { nouveaux.await() }.contains("nouveaux"))
        assertTrue("Connectée : pas de réveil", reveils.isEmpty())

        http.webSocket(CheminsApi.TEMPS_REEL, request = { bearerAuth(yassine.jeton) }) {
            val trame = TrameTempsReel.Ephemere(alex.appareil, byteArrayOf(9, 9))
            send(Frame.Text(jsonCocooning.encodeToString(TrameTempsReel.serializer(), trame)))
            val recue = withTimeout(5_000) { ephemere.await() }
            assertEquals(yassine.appareil, recue.appareil)
            assertArrayEquals(byteArrayOf(9, 9), recue.contenu)
        }
        ecoute.cancel()
        }
    }

    @Test
    fun `alerte S O S - reveil meme quand la WebSocket est ouverte`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        val reveil = ReveilApi(TypeReveil.Fcm, "jeton-de-alex")
        http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(reveil) }
        val nouveaux = CompletableDeferred<String>()
        val pret = CompletableDeferred<Unit>()
        kotlinx.coroutines.coroutineScope {
            val ecoute = launchEcoute(http, alex, pret, nouveaux, CompletableDeferred())
            withTimeout(5_000) {
                pret.await()
                while (!services.tempsReel.connecte(alex.appareil)) kotlinx.coroutines.delay(10)
            }
            yassine.envoyer("texte", alex.appareil to byteArrayOf(1))
            assertTrue("Message ordinaire, connectée : pas de réveil", reveils.isEmpty())
            yassine.envoyer("sos", alex.appareil to byteArrayOf(2), urgent = true)
            assertEquals(listOf(reveil), reveils.toList())
            ecoute.cancel()
        }
    }

    @Test
    fun `hors ligne, l'appareil est reveille sans aucun contenu`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val reveil = ReveilApi(TypeReveil.Ntfy, "sujet-aleatoire-de-alex")
        assertEquals(HttpStatusCode.NoContent, http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(reveil) }.status)
        yassine.envoyer("m-1", alex.appareil to byteArrayOf(1))
        assertEquals(listOf(reveil), reveils.toList())
    }

    @Test
    fun `jeton FCM refuse par Google - oublie, puis signale a la releve jusqu'au jeton neuf`() = serveur { http, services ->
        val (yassine, alex) = couple(http)
        http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(ReveilApi(TypeReveil.Fcm, "jeton-mort")) }
        assertFalse(alex.relever().reveilPerime)

        services.espaces.oublierJetonFcm("jeton-mort")
        yassine.envoyer("m-1", alex.appareil to byteArrayOf(1))
        assertEquals("Cible vide : plus de réveil vers un jeton mort", listOf(ReveilApi(TypeReveil.Fcm, "")), reveils.toList())
        assertTrue(alex.relever().reveilPerime)
        assertFalse("Seul l'appareil concerné", yassine.relever().reveilPerime)

        http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(ReveilApi(TypeReveil.Fcm, "jeton-neuf")) }
        assertFalse(alex.relever().reveilPerime)
    }

    private suspend fun ClientSimule.deposerNote(id: String, base: Long, contenu: ByteArray) =
        http.put(CheminsApi.note(id)) { bearerAuth(jeton); json(DepotNote(base, contenu)) }

    private suspend fun ClientSimule.releverNotes(depuis: Long = 0, limite: Int = 100): ReleveNotes =
        http.get(CheminsApi.NOTES) {
            bearerAuth(jeton)
            parameter("depuis", depuis)
            parameter("limite", limite)
        }.body()

    @Test
    fun `notes - depot, releve depuis un numero, version depassee`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val v1 = octetsAleatoires(200)
        val depot = yassine.deposerNote("note-1", 0, v1)
        assertEquals(HttpStatusCode.OK, depot.status)
        val seq1 = depot.body<NoteDeposee>().seq

        val releve = alex.releverNotes()
        val recue = releve.notes.single()
        assertEquals("note-1", recue.id)
        assertArrayEquals(v1, recue.contenu)
        assertEquals(seq1, recue.seq)
        assertTrue("Rien de neuf après le dernier numéro vu", alex.releverNotes(seq1).notes.isEmpty())

        // Alex écrit sur la version qu'elle a vue : accepté.
        val v2 = octetsAleatoires(210)
        val seq2 = alex.deposerNote("note-1", seq1, v2).body<NoteDeposee>().seq
        assertTrue(seq2 > seq1)

        // Yassine, resté sur la première version, est refusé et reçoit la version actuelle à fusionner.
        val refus = yassine.deposerNote("note-1", seq1, octetsAleatoires(10))
        assertEquals(HttpStatusCode.Conflict, refus.status)
        val erreur = refus.body<ErreurApi>()
        assertEquals("version_depassee", erreur.code)
        assertArrayEquals(v2, erreur.note!!.contenu)
        assertEquals(seq2, erreur.note!!.seq)

        // Une note « nouvelle » qui existe déjà est aussi une version dépassée.
        assertEquals(HttpStatusCode.Conflict, alex.deposerNote("note-1", 0, v1).status)
        assertEquals(listOf("note-1"), yassine.releverNotes(seq1).notes.map { it.id })
    }

    @Test
    fun `notes - par pages, cloisonnees par espace, taille et identifiant controles`() =
        serveur(ConfigServeur(inscriptionsParHeure = 1000, tailleMaxEnveloppe = 1024)) { http, _ ->
            val (yassine, alex) = couple(http)
            repeat(5) { yassine.deposerNote("n$it", 0, octetsAleatoires(16)) }
            val page = alex.releverNotes(limite = 3)
            assertEquals(listOf("n0", "n1", "n2"), page.notes.map { it.id })
            assertTrue(page.suite)
            assertEquals(listOf("n3", "n4"), alex.releverNotes(page.notes.last().seq).notes.map { it.id })

            val voisin = ClientSimule(http, "voisin")
            voisin.creerEspace()
            voisin.authentifier()
            assertTrue("Un autre espace ne voit rien", voisin.releverNotes().notes.isEmpty())
            // Même identifiant dans un autre espace : une note à part, sans conflit.
            assertEquals(HttpStatusCode.OK, voisin.deposerNote("n0", 0, octetsAleatoires(16)).status)

            assertEquals(HttpStatusCode.PayloadTooLarge, yassine.deposerNote("gros", 0, octetsAleatoires(2048)).status)
            assertEquals(HttpStatusCode.BadRequest, yassine.deposerNote("a.b", 0, octetsAleatoires(8)).status)
        }

    @Test
    fun `notes - l'autre telephone est prevenu ou reveille`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val reveil = ReveilApi(TypeReveil.Ntfy, "sujet-de-alex")
        http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(reveil) }
        yassine.deposerNote("courses", 0, octetsAleatoires(64))
        assertEquals(listOf(reveil), reveils.toList())
    }

    @Test
    fun `agenda - documents a part des notes, meme regles, autre telephone prevenu`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        val reveil = ReveilApi(TypeReveil.Ntfy, "sujet-de-alex")
        http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(reveil) }
        yassine.deposerNote("note-1", 0, octetsAleatoires(16))
        val evenement = octetsAleatoires(80)
        val depot = http.put(CheminsApi.evenement("evt-1")) { bearerAuth(yassine.jeton); json(DepotNote(0, evenement)) }
        assertEquals(HttpStatusCode.OK, depot.status)
        assertEquals("Chaque table a ses numéros", 1L, depot.body<NoteDeposee>().seq)

        val releve: ReleveNotes = http.get(CheminsApi.AGENDA) { bearerAuth(alex.jeton) }.body()
        assertEquals(listOf("evt-1"), releve.notes.map { it.id })
        assertArrayEquals(evenement, releve.notes.single().contenu)
        assertEquals("Les notes ne voient pas l'agenda", listOf("note-1"), alex.releverNotes().notes.map { it.id })
        assertEquals(
            HttpStatusCode.Conflict,
            http.put(CheminsApi.evenement("evt-1")) { bearerAuth(alex.jeton); json(DepotNote(0, evenement)) }.status,
        )
        assertEquals(listOf(reveil, reveil), reveils.toList())
    }

    @Test
    fun `notes2 - format 2 a part de l'ancienne table, note convertie comptee une fois`() = serveur { http, _ ->
        val (yassine, alex) = couple(http)
        yassine.deposerNote("note-1", 0, octetsAleatoires(16))
        val v2 = octetsAleatoires(40)
        val depot = http.put(CheminsApi.note2("note-1")) { bearerAuth(yassine.jeton); json(DepotNote(0, v2)) }
        assertEquals(HttpStatusCode.OK, depot.status)
        assertEquals("Chaque table a ses numéros", 1L, depot.body<NoteDeposee>().seq)
        http.put(CheminsApi.note2("cat-Courses")) { bearerAuth(yassine.jeton); json(DepotNote(0, octetsAleatoires(16))) }

        val releve: ReleveNotes = http.get(CheminsApi.NOTES2) { bearerAuth(alex.jeton) }.body()
        assertEquals(listOf("note-1", "cat-Courses"), releve.notes.map { it.id })
        assertArrayEquals(v2, releve.notes.first().contenu)
        assertEquals("L'ancienne table ne voit pas le format 2", listOf("note-1"), alex.releverNotes().notes.map { it.id })
        assertEquals(
            HttpStatusCode.Conflict,
            http.put(CheminsApi.note2("note-1")) { bearerAuth(alex.jeton); json(DepotNote(0, v2)) }.status,
        )
        val donnees: DonneesServeur = http.get(CheminsApi.MOI) { bearerAuth(alex.jeton) }.body()
        assertEquals("note-1 en double ne compte qu'une fois", 2, donnees.notesCommunes)
    }

    @Test
    fun `trop d'inscriptions depuis la meme adresse`() = serveur(ConfigServeur(inscriptionsParHeure = 2)) { http, _ ->
        ClientSimule(http, "a").creerEspace()
        ClientSimule(http, "b").creerEspace()
        val reponse = http.post(CheminsApi.ESPACES) {
            json(fr.agdc.cocooning.protocole.api.CreationEspace(ByteArray(0), ByteArray(32)))
        }
        assertEquals(HttpStatusCode.TooManyRequests, reponse.status)
    }

    @Test
    fun `derriere le proxy, un X-Forwarded-For invente ne contourne pas la limite`() =
        serveur(ConfigServeur(inscriptionsParHeure = 2, derriereProxy = true)) { http, _ ->
            val statuts = (1..3).map { n ->
                http.post(CheminsApi.ESPACES) {
                    // Le client écrit ce qu'il veut en tête de X-Forwarded-For ; Cloudflare pose CF-Connecting-IP.
                    header("X-Forwarded-For", "10.0.0.$n, 203.0.113.7")
                    header("CF-Connecting-IP", "203.0.113.7")
                    json(fr.agdc.cocooning.protocole.api.CreationEspace(ByteArray(0), ByteArray(32)))
                }.status
            }
            assertEquals(HttpStatusCode.TooManyRequests, statuts.last())
            // Une autre adresse réelle garde ses propres essais.
            val autre = http.post(CheminsApi.ESPACES) {
                header("CF-Connecting-IP", "198.51.100.9")
                json(fr.agdc.cocooning.protocole.api.CreationEspace(ByteArray(0), ByteArray(32)))
            }
            assertEquals(HttpStatusCode.BadRequest, autre.status)
        }

    @Test
    fun `derriere le proxy sans en-tete Cloudflare, seule la derniere adresse compte`() =
        serveur(ConfigServeur(inscriptionsParHeure = 2, derriereProxy = true)) { http, _ ->
            val statuts = (1..3).map { n ->
                http.post(CheminsApi.ESPACES) {
                    header("X-Forwarded-For", "10.0.0.$n, 192.168.1.43")
                    json(fr.agdc.cocooning.protocole.api.CreationEspace(ByteArray(0), ByteArray(32)))
                }.status
            }
            assertEquals(HttpStatusCode.TooManyRequests, statuts.last())
        }

    @Test
    fun `creation fermee - plus de nouvel espace, mais le partenaire rejoint encore`() {
        lateinit var code: String
        serveur { http, services ->
            code = ClientSimule(http, "yassine").creerEspace().invitation!!.code
            // Même base, serveur relancé avec la création fermée.
            val ferme = Services(services.config.copy(creationOuverte = false), services.base, horloge, Reveilleur { })
            val refus = runCatching { ferme.espaces.creerEspace(ClientSimule(http, "inconnu").cles.public.encoded, ByteArray(32)) }
            assertEquals("creation_fermee", (refus.exceptionOrNull() as ErreurServeur).code)
            val alex = ClientSimule(http, "alex")
            ferme.espaces.rejoindre(code, alex.cles.public.encoded, ByteArray(32))
        }
    }

    @Test
    fun `un sujet ntfy qui n'est pas un simple nom est refuse`() = serveur { http, _ ->
        val (_, alex) = couple(http)
        listOf("../v1/account", "sujet?x=1", "sujet/autre", "").forEach { cible ->
            val reponse = http.put(CheminsApi.REVEIL) { bearerAuth(alex.jeton); json(ReveilApi(TypeReveil.Ntfy, cible)) }
            assertEquals(cible, HttpStatusCode.BadRequest, reponse.status)
        }
    }

    @Test
    fun `l'identifiant d'un transfert n'apparait pas au journal`() {
        assertEquals("/v1/transferts/***", cheminJournal("/v1/transferts/AbCdEf123"))
        assertEquals("/v1/transferts/***/etat", cheminJournal("/v1/transferts/AbCdEf123/etat"))
        assertEquals("/v1/messages", cheminJournal("/v1/messages"))
    }

    @Test
    fun `le modele de configuration correspond aux valeurs par defaut`() {
        val modele = File(System.getProperty("user.dir")).resolve("../config/server.conf.example")
        assertTrue(modele.absolutePath, modele.isFile)
        assertEquals(ConfigServeur(), ConfigServeur.charger(modele))
    }

    @Test
    fun `une valeur du fichier remplace la valeur par defaut`() {
        val fichier = dossier.newFile("server.conf")
        fichier.writeText("cocooning { ecoute.port = 9090, medias.quota = 1GB, messages.conservation = 7d }")
        val config = ConfigServeur.charger(fichier)
        assertEquals(9090, config.port)
        assertEquals(1_000_000_000, config.quotaMedias)
        assertEquals(Duration.ofDays(7), config.conservationMessages)
        assertEquals(ConfigServeur().validiteJeton, config.validiteJeton)
        assertNull(null)
    }
}

/** Alex écoute la WebSocket : elle signale quand elle est prête, puis chaque trame reçue. */
private fun kotlinx.coroutines.CoroutineScope.launchEcoute(
    http: HttpClient,
    alex: ClientSimule,
    pret: CompletableDeferred<Unit>,
    nouveaux: CompletableDeferred<String>,
    ephemere: CompletableDeferred<TrameTempsReel.Ephemere>,
) = launch {
    http.webSocket(CheminsApi.TEMPS_REEL, request = { bearerAuth(alex.jeton) }) {
        pret.complete(Unit)
        for (trame in incoming) {
            val texte = (trame as? Frame.Text)?.readText() ?: continue
            when (val t = jsonCocooning.decodeFromString(TrameTempsReel.serializer(), texte)) {
                is TrameTempsReel.Nouveaux -> nouveaux.complete(texte)
                is TrameTempsReel.Ephemere -> ephemere.complete(t)
            }
        }
    }
}
