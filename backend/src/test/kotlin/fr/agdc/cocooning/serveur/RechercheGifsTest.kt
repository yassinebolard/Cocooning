package fr.agdc.cocooning.serveur

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RechercheGifsTest {
    private val reponse = """
        {"results":[
          {"id":"1","media_formats":{"gif":{"url":"https://static.klipy.com/a.gif","dims":[480,270],"size":12345},
                                     "tinygif":{"url":"https://static.klipy.com/a-tiny.gif","dims":[220,124]}}},
          {"id":"2","media_formats":{"gif":{"url":"https://ailleurs.example/b.gif","dims":[1,1]}}},
          {"id":"3"}
        ],"next":"abc"}
    """.trimIndent()

    private var demandes = mutableListOf<String>()
    private val client = HttpClient(MockEngine { requete ->
        demandes += requete.url.toString()
        respond(reponse, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
    })

    private fun recherche(cle: String = "cle-test") = RechercheGifs(ConfigServeur(gifsCle = cle), client)

    @Test
    fun `resultats lus, adresses hors du fournisseur ecartees`() = runBlocking {
        val resultats = recherche().rechercher("  chat  ", null)
        assertEquals(listOf("1"), resultats.gifs.map { it.id })
        val gif = resultats.gifs.single()
        assertEquals("https://static.klipy.com/a-tiny.gif", gif.apercu)
        assertEquals(480, gif.largeur)
        assertEquals(12345L, gif.taille)
        assertEquals("abc", resultats.suite)
        // Seuls les mots cherchés partent chez le fournisseur.
        assertTrue(demandes.single().startsWith("https://api.klipy.com/v2/search?q=chat&key=cle-test"))
    }

    @Test
    fun `sans cle la recherche est desactivee`() = runBlocking {
        val e = assertFailsWith<ErreurServeur> { recherche(cle = "").rechercher("chat", null) }
        assertEquals("gifs_desactives", e.code)
    }

    @Test
    fun `pas de relais ouvert`() = runBlocking {
        val r = recherche()
        assertTrue(r.autorise("https://static.klipy.com/x.gif"))
        assertTrue(r.autorise("https://klipy.com/x.gif"))
        assertFalse(r.autorise("http://static.klipy.com/x.gif"))
        assertFalse(r.autorise("https://klipy.com.evil.example/x.gif"))
        assertFalse(r.autorise("https://192.168.1.1/x.gif"))
        assertEquals("adresse_refusee", assertFailsWith<ErreurServeur> { r.fichier("https://192.168.1.25:8080/sante") }.code)
    }

    @Test
    fun `recherche vide sans appel`() = runBlocking {
        assertNull(recherche().rechercher("   ", null).suite)
        assertTrue(demandes.isEmpty())
    }
}
