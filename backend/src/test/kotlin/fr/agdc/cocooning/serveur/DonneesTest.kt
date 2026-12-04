package fr.agdc.cocooning.serveur

import fr.agdc.cocooning.protocole.api.CheminsApi
import fr.agdc.cocooning.protocole.api.CreationMedia
import fr.agdc.cocooning.protocole.api.DepotNote
import fr.agdc.cocooning.protocole.api.DonneesServeur
import fr.agdc.cocooning.protocole.api.MediaCree
import fr.agdc.cocooning.protocole.api.ReveilApi
import fr.agdc.cocooning.protocole.api.TypeReveil
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64

/** Droits d'accès et d'effacement d'un membre (ENF-RGPD-03, EF-CPT-06). */
class DonneesTest {

    @get:Rule
    val dossier = TemporaryFolder()

    private lateinit var medias: File

    private fun serveur(test: suspend ApplicationTestBuilder.(HttpClient, Services) -> Unit) = testApplication {
        medias = dossier.newFolder("donnees", "medias")
        val config = ConfigServeur(inscriptionsParHeure = 1000, restaurationsParHeure = 1000, dossierMedias = medias.path)
        val services = Services(config, Base.enMemoire()) {}
        application { cocooning(services) }
        val http = createClient { install(ContentNegotiation) { json(jsonCocooning) } }
        test(http, services)
    }

    private suspend fun couple(http: HttpClient): Pair<ClientSimule, ClientSimule> {
        val yassine = ClientSimule(http, "yassine")
        val myla = ClientSimule(http, "myla")
        val invitation = yassine.creerEspace().invitation!!
        myla.rejoindre(invitation.code)
        yassine.authentifier()
        myla.authentifier()
        return yassine to myla
    }

    private suspend fun ClientSimule.donnees(): DonneesServeur = http.get(CheminsApi.MOI) { bearerAuth(jeton) }.body()

    private suspend fun ClientSimule.effacer() = http.delete(CheminsApi.MOI) { bearerAuth(jeton) }

    private suspend fun ClientSimule.sauvegarder(graine: Int) = http.put(CheminsApi.SAUVEGARDE) {
        bearerAuth(jeton)
        header(CheminsApi.EN_TETE_LOCALISATEUR, Base64.getEncoder().encodeToString(ByteArray(32) { (it + graine).toByte() }))
        setBody(byteArrayOf(1, 2, 3))
    }

    private suspend fun ClientSimule.envoyerMedia(): String {
        val cree = http.post(CheminsApi.MEDIAS) {
            bearerAuth(jeton)
            json(CreationMedia(10))
        }.body<MediaCree>()
        http.put(CheminsApi.morceau(cree.id, 0)) {
            bearerAuth(jeton)
            setBody(ByteArray(10))
        }
        http.post(CheminsApi.terminerMedia(cree.id)) { bearerAuth(jeton) }
        return cree.id
    }

    private fun recevoir(client: ClientSimule, media: String) = suspend {
        client.http.post(CheminsApi.mediaRecu(media)) { bearerAuth(client.jeton) }
    }

    @Test
    fun `le membre voit ce que le serveur garde sur lui, sans jeton de notification`() = serveur { http, _ ->
        val (yassine, myla) = couple(http)
        http.put(CheminsApi.REVEIL) {
            bearerAuth(yassine.jeton)
            json(ReveilApi(TypeReveil.Fcm, "jeton-fcm-secret"))
        }
        yassine.sauvegarder(1)
        myla.publierCles()
        myla.envoyer("m1", yassine.appareil to byteArrayOf(1))
        yassine.envoyerMedia()

        val donnees = yassine.donnees()
        assertEquals(yassine.membre, donnees.membre)
        assertEquals(2, donnees.membresEspace)
        assertEquals(TypeReveil.Fcm, donnees.appareils.single().reveil)
        assertEquals(3L, donnees.sauvegarde?.taille)
        assertEquals(1, donnees.messagesEnAttente)
        assertEquals(1, donnees.medias)
        assertEquals(10L, donnees.octetsMedias)
        val brut = http.get(CheminsApi.MOI) { bearerAuth(yassine.jeton) }.body<String>()
        assertFalse(brut.contains("jeton-fcm-secret"))
    }

    @Test
    fun `effacer un membre retire compte, appareils, sauvegarde et messages en attente`() = serveur { http, services ->
        val (yassine, myla) = couple(http)
        yassine.sauvegarder(1)
        myla.publierCles()
        myla.envoyer("m1", yassine.appareil to byteArrayOf(1))
        val note = http.put(CheminsApi.note("n1")) {
            bearerAuth(yassine.jeton)
            json(DepotNote(0, byteArrayOf(4)))
        }
        assertEquals(HttpStatusCode.OK, note.status)

        assertEquals(HttpStatusCode.NoContent, yassine.effacer().status)

        // Plus de compte : jeton refusé, appareil inconnu, sauvegarde introuvable.
        assertEquals(HttpStatusCode.Unauthorized, http.get(CheminsApi.MOI) { bearerAuth(yassine.jeton) }.status)
        assertEquals(HttpStatusCode.Unauthorized, yassine.demanderJeton(yassine.demanderDefi().defi, ByteArray(64)).status)
        assertNull(services.sauvegardes.etat(Appelant(yassine.appareil, yassine.membre, yassine.inscription.espace, 1)))
        services.base.tx {
            assertEquals(0, premier("SELECT COUNT(*) FROM boites") { it.getInt(1) })
            assertEquals(0, premier("SELECT COUNT(*) FROM appareils WHERE membre = ?", yassine.membre) { it.getInt(1) })
            assertEquals(0, premier("SELECT COUNT(*) FROM cles WHERE appareil = ?", yassine.appareil) { it.getInt(1) })
        }
        // Myla reste seule dans l'espace, avec la note commune.
        val espace = myla.espace()
        assertEquals(listOf(myla.membre), espace.membres.map { it.id })
        assertEquals(1, myla.donnees().notesCommunes)
    }

    @Test
    fun `les medias deja recus sont effaces, ceux que l'autre attend restent`() = serveur { http, _ ->
        val (yassine, myla) = couple(http)
        val recu = yassine.envoyerMedia()
        val attendu = yassine.envoyerMedia()
        recevoir(myla, recu)()

        yassine.effacer()

        assertFalse(File(medias, recu).exists())
        assertTrue(File(medias, attendu).exists())
        val etat = http.get(CheminsApi.media(attendu)) { bearerAuth(myla.jeton) }
        assertEquals(HttpStatusCode.OK, etat.status)
    }

    @Test
    fun `le dernier membre qui part efface tout l'espace`() = serveur { http, services ->
        val (yassine, myla) = couple(http)
        http.put(CheminsApi.note("n1")) {
            bearerAuth(myla.jeton)
            json(DepotNote(0, byteArrayOf(4)))
        }
        http.put(CheminsApi.note2("n1")) {
            bearerAuth(myla.jeton)
            json(DepotNote(0, byteArrayOf(5)))
        }
        val media = myla.envoyerMedia()
        yassine.effacer()
        myla.effacer()

        assertFalse(File(medias, media).exists())
        services.base.tx {
            for (table in listOf("espaces", "membres", "appareils", "notes", "notes2", "agenda", "medias", "invitations", "sauvegardes")) {
                assertEquals(table, 0, premier("SELECT COUNT(*) FROM $table") { it.getInt(1) })
            }
        }
    }

    @Test
    fun `effacer exige d'etre inscrit`() = serveur { http, _ ->
        assertEquals(HttpStatusCode.Unauthorized, http.delete(CheminsApi.MOI).status)
        assertNotNull(couple(http))
    }
}
