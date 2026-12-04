package fr.agdc.cocooning.core.profil

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class ProfilTest {
    private val paris = ZoneId.of("Europe/Paris")

    @Test
    fun `prenom normalise et borne (EF-ONB-02)`() {
        assertEquals("Myla", Prenom.normaliser("  Myla "))
        assertEquals("Anne Marie", Prenom.normaliser("Anne   Marie"))
        assertNull(Prenom.erreur("Myla"))
        assertEquals("Écris ton prénom", Prenom.erreur("   "))
        assertNull(Prenom.erreur("a".repeat(30)))
        assertEquals("Pas plus de 30 caractères", Prenom.erreur("a".repeat(31)))
    }

    @Test
    fun `libelles accordes au sexe de l'expediteur (EF-NTF-09)`() {
        val fatigue = CatalogueHumeur.puce("humeur.fatigue")!!
        assertEquals("Fatiguée", fatigue.libelle(Sexe.Femme))
        assertEquals("Fatigué", fatigue.libelle(Sexe.Homme))
        assertEquals("Fatigué·e", fatigue.libelle(null))
        assertEquals("Irritable", CatalogueHumeur.puce("humeur.irritable")!!.libelle(Sexe.Homme))
    }

    @Test
    fun `codes du catalogue uniques`() {
        assertEquals(CatalogueHumeur.puces.size, CatalogueHumeur.puces.map { it.code }.toSet().size)
    }

    @Test
    fun `resume de la notification`() {
        val envoi = EnvoiHumeur(listOf("besoin.calme", "humeur.fatigue"), le = 0)
        assertEquals("Myla : fatiguée, besoin de calme", envoi.resume("Myla", Sexe.Femme))
        assertEquals("Yassine : fatigué, besoin de calme", envoi.resume("Yassine", Sexe.Homme))
        val avecTexte = EnvoiHumeur(listOf("humeur.joie"), "Bonne nouvelle au travail", le = 0)
        assertEquals("Myla : joyeuse « Bonne nouvelle au travail »", avecTexte.resume("Myla", Sexe.Femme))
    }

    @Test
    fun `un code inconnu est ignore`() {
        val envoi = EnvoiHumeur(listOf("humeur.futur", "besoin.calme"), le = 0)
        assertEquals("Myla : besoin de calme", envoi.resume("Myla", Sexe.Femme))
    }

    @Test
    fun `envoi actif jusqu'au lendemain 4 h (EF-NTF-11)`() {
        val soir = ZonedDateTime.of(2026, 11, 29, 22, 30, 0, 0, paris).toInstant()
        val envoi = EnvoiHumeur(listOf("besoin.calme"), le = soir.toEpochMilli())
        assertEquals(ZonedDateTime.of(2026, 11, 30, 4, 0, 0, 0, paris).toInstant(), envoi.expireLe(paris))
        assertTrue(envoi.actif(ZonedDateTime.of(2026, 11, 30, 3, 59, 0, 0, paris).toInstant(), paris))
        assertFalse(envoi.actif(ZonedDateTime.of(2026, 11, 30, 4, 0, 0, 0, paris).toInstant(), paris))
        // Envoyé à 2 h du matin : il tient jusqu'au lendemain 4 h, pas deux heures seulement.
        val nuit = EnvoiHumeur(listOf("besoin.calme"), le = ZonedDateTime.of(2026, 11, 30, 2, 0, 0, 0, paris).toInstant().toEpochMilli())
        assertTrue(nuit.actif(Instant.from(ZonedDateTime.of(2026, 11, 30, 12, 0, 0, 0, paris)), paris))
    }

    @Test
    fun `onglet Cycle selon les compositions (EF-ONB-07 et 08)`() {
        val myla = Profil("Myla", Sexe.Femme)
        val yassine = Profil("Yassine", Sexe.Homme)
        val lea = Profil("Léa", Sexe.Femme)
        val tom = Profil("Tom", Sexe.Homme)

        assertEquals(ModeCycle.SuiviPersonnel, EcransCycle.mode(myla, mapOf("h" to yassine)))
        assertEquals(ModeCycle.ResumesPartages(mapOf("f" to "Myla")), EcransCycle.mode(yassine, mapOf("f" to myla)))
        assertEquals(ModeCycle.SuiviPersonnel, EcransCycle.mode(myla, mapOf("f2" to lea)))
        assertEquals(ModeCycle.Aucun, EcransCycle.mode(yassine, mapOf("h2" to tom)))
        assertFalse(EcransCycle.ongletVisible(EcransCycle.mode(yassine, mapOf("h2" to tom))))
        // Trois membres : le père voit les résumés des deux femmes, chacune garde son propre suivi.
        assertEquals(
            ModeCycle.ResumesPartages(mapOf("f" to "Myla", "f2" to "Léa")),
            EcransCycle.mode(yassine, mapOf("f" to myla, "f2" to lea)),
        )
        assertEquals(ModeCycle.SuiviPersonnel, EcransCycle.mode(lea, mapOf("f" to myla, "h" to yassine)))
        // Homme seul, partenaire pas encore arrivée, ou profil pas encore choisi : pas d'onglet.
        assertEquals(ModeCycle.Aucun, EcransCycle.mode(yassine, emptyMap()))
        assertEquals(ModeCycle.Aucun, EcransCycle.mode(null, mapOf("f" to myla)))
    }

    @Test
    fun `changer de profil le fait repartir chez tout le monde`() = runTest {
        val magasin = MagasinProfilsMemoire(EtatProfils(moi = Profil("Myla", Sexe.Femme), profilEnvoyeA = setOf("a1")))
        magasin.choisirProfil(Profil("Myla", Sexe.Femme))
        assertEquals(setOf("a1"), magasin.lire().profilEnvoyeA)
        magasin.choisirProfil(Profil("Mylana", Sexe.Femme))
        assertTrue(magasin.lire().profilEnvoyeA.isEmpty())
    }

    @Test
    fun `humeur recue remplacee puis retiree`() = runTest {
        val magasin = MagasinProfilsMemoire()
        magasin.recevoirHumeur("f", EnvoiHumeur(listOf("humeur.joie"), le = 1))
        magasin.recevoirHumeur("f", EnvoiHumeur(listOf("humeur.fatigue"), le = 2))
        assertEquals(listOf("humeur.fatigue"), magasin.lire().humeursRecues["f"]?.puces)
        magasin.recevoirHumeur("f", null)
        assertTrue(magasin.lire().humeursRecues.isEmpty())
    }
}
