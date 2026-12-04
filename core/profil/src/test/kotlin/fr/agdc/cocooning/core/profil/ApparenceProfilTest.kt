package fr.agdc.cocooning.core.profil

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApparenceProfilTest {

    private val photos = PhotosProfilsMemoire()
    private val magasin = MagasinProfilsMemoire(
        EtatProfils(moi = Profil("Myla", Sexe.Femme), profilEnvoyeA = setOf("appareil-yassine")),
    )

    @Test
    fun `changer de couleur renvoie le profil a tout le monde`() = runTest {
        magasin.changerCouleur(CouleurProfil.Rose)
        val etat = magasin.lire()
        assertEquals("rose", etat.moi?.couleur)
        assertEquals(CouleurProfil.Rose, etat.moi?.couleurProfil)
        assertTrue(etat.profilEnvoyeA.isEmpty())
    }

    @Test
    fun `la meme couleur ne renvoie rien`() = runTest {
        magasin.changerCouleur(CouleurProfil.Rose)
        magasin.modifier { it.copy(profilEnvoyeA = setOf("a")) }
        magasin.changerCouleur(CouleurProfil.Rose)
        assertEquals(setOf("a"), magasin.lire().profilEnvoyeA)
    }

    @Test
    fun `une photo est rangee a part et son empreinte va dans le profil`() = runTest {
        val jpeg = byteArrayOf(-1, -40, -1, 1, 2, 3)
        magasin.changerPhoto(photos, jpeg)
        assertArrayEquals(jpeg, photos.lire(PhotosProfils.MOI))
        assertEquals(empreintePhoto(jpeg), magasin.lire().moi?.photo)
        magasin.changerPhoto(photos, null)
        assertNull(photos.lire(PhotosProfils.MOI))
        assertNull(magasin.lire().moi?.photo)
    }

    @Test
    fun `le parcours garde la couleur et la photo deja choisies`() = runTest {
        magasin.changerCouleur(CouleurProfil.Ciel)
        magasin.changerPhoto(photos, byteArrayOf(-1, -40, -1, 9))
        magasin.choisirProfil(Profil("Mylana", Sexe.Femme))
        val moi = magasin.lire().moi!!
        assertEquals("Mylana", moi.prenom)
        assertEquals("ciel", moi.couleur)
        assertEquals(empreintePhoto(byteArrayOf(-1, -40, -1, 9)), moi.photo)
    }

    @Test
    fun `initiale et couleur inconnue`() {
        assertEquals("M", initiale(" myla"))
        assertEquals("?", initiale(""))
        assertNull(CouleurProfil.depuisCode("fuchsia"))
        assertEquals(CouleurProfil.Menthe, CouleurProfil.depuisCode("menthe"))
    }

    @Test
    fun `un ancien profil sans couleur ni photo se relit`() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val relu = json.decodeFromString(EtatProfils.serializer(), """{"moi":{"prenom":"Yassine","sexe":"Homme"}}""")
        assertNull(relu.moi?.couleur)
        assertNull(relu.moi?.photo)
    }
}
