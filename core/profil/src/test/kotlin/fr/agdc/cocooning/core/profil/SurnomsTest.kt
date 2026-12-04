package fr.agdc.cocooning.core.profil

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurnomsTest {

    private val yassine = Profil("Yassine", Sexe.Homme, couleur = "ciel")
    private val magasin = MagasinProfilsMemoire(
        EtatProfils(moi = Profil("Alex", Sexe.Femme), autres = mapOf("m-yassine" to yassine), profilEnvoyeA = setOf("appareil")),
    )

    @Test
    fun `sans surnom le prenom reste`() = runTest {
        val etat = magasin.lire()
        assertEquals("Yassine", etat.nomDe("m-yassine"))
        assertEquals("Yassine", etat.nomPartenaire())
        assertEquals(etat, etat.avecSurnoms())
    }

    @Test
    fun `le surnom remplace le prenom a l'affichage seulement`() = runTest {
        magasin.changerSurnom("m-yassine", "  Mon   cœur ")
        val etat = magasin.lire()
        assertEquals("Mon cœur", etat.surnoms["m-yassine"])
        assertEquals("Mon cœur", etat.nomPartenaire())
        // Le prénom reçu ne change pas : seul l'affichage prend le surnom.
        assertEquals("Yassine", etat.autres["m-yassine"]?.prenom)
        val affiche = etat.avecSurnoms().autres.getValue("m-yassine")
        assertEquals("Mon cœur", affiche.prenom)
        assertEquals(Sexe.Homme, affiche.sexe)
        assertEquals("ciel", affiche.couleur)
    }

    @Test
    fun `un surnom ne renvoie pas mon profil`() = runTest {
        magasin.changerSurnom("m-yassine", "Chéri")
        val etat = magasin.lire()
        assertEquals(setOf("appareil"), etat.profilEnvoyeA)
        assertEquals(Profil("Alex", Sexe.Femme), etat.moi)
    }

    @Test
    fun `un surnom vide le retire`() = runTest {
        magasin.changerSurnom("m-yassine", "Chéri")
        magasin.changerSurnom("m-yassine", "   ")
        assertTrue(magasin.lire().surnoms.isEmpty())
        assertEquals("Yassine", magasin.lire().nomPartenaire())
    }

    @Test
    fun `un surnom trop long est coupe`() = runTest {
        magasin.changerSurnom("m-yassine", "a".repeat(Surnom.MAX + 5))
        assertEquals(Surnom.MAX, magasin.lire().surnoms.getValue("m-yassine").length)
    }

    @Test
    fun `un membre inconnu n'a pas de nom`() = runTest {
        assertNull(magasin.lire().nomDe("inconnu"))
        assertNull(EtatProfils().nomPartenaire())
    }

    @Test
    fun `le magasin surnomme montre le surnom et ecrit sur l'etat reel`() = runTest {
        val affiches = MagasinProfilsSurnommes(magasin)
        magasin.changerSurnom("m-yassine", "Chéri")
        assertEquals("Chéri", affiches.lire().autres.getValue("m-yassine").prenom)
        // Une écriture par le magasin surnommé ne recopie jamais le surnom dans le prénom.
        affiches.modifier { it.copy(humeurAEnvoyer = true) }
        assertEquals("Yassine", magasin.lire().autres.getValue("m-yassine").prenom)
        assertTrue(magasin.lire().humeurAEnvoyer)
    }

    @Test
    fun `un ancien etat sans surnoms se relit`() {
        val json = Json { ignoreUnknownKeys = true }
        val ancien = """{"moi":{"prenom":"Alex","sexe":"Femme"}}"""
        val etat = json.decodeFromString(EtatProfils.serializer(), ancien)
        assertTrue(etat.surnoms.isEmpty())
        val relu = json.decodeFromString(EtatProfils.serializer(), json.encodeToString(EtatProfils.serializer(), etat.copy(surnoms = mapOf("m" to "Chéri"))))
        assertEquals("Chéri", relu.surnoms["m"])
    }
}
