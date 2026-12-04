package fr.agdc.cocooning.core.profil

import fr.agdc.cocooning.core.profil.EtapeConfiguration.AlertesCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration.Notifications
import fr.agdc.cocooning.core.profil.EtapeConfiguration.PartageCycle
import fr.agdc.cocooning.core.profil.EtapeConfiguration.Sauvegarde
import fr.agdc.cocooning.core.profil.EtapeConfiguration.Sos
import fr.agdc.cocooning.core.profil.EtapeConfiguration.Verrou
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** EF-ONB-12 : les étapes suivent le profil et la composition de l'espace. */
class ConfigurationGuideeTest {
    private val myla = Profil("Myla", Sexe.Femme)
    private val yassine = Profil("Yassine", Sexe.Homme)
    private val anne = Profil("Anne", Sexe.Femme)
    private val paul = Profil("Paul", Sexe.Homme)

    @Test
    fun `femme et homme ont chacun 4 etapes`() {
        assertEquals(
            listOf(Notifications, PartageCycle, Sos, Verrou, Sauvegarde),
            EtapesConfiguration.pour(myla, mapOf("y" to yassine), sauvegardeFaite = false),
        )
        assertEquals(
            listOf(Notifications, AlertesCycle, Sos, Verrou, Sauvegarde),
            EtapesConfiguration.pour(yassine, mapOf("m" to myla), sauvegardeFaite = false),
        )
    }

    @Test
    fun `homme et homme n'ont aucune etape sur le cycle`() {
        val etapes = EtapesConfiguration.pour(yassine, mapOf("p" to paul), sauvegardeFaite = false)
        assertFalse(PartageCycle in etapes)
        assertFalse(AlertesCycle in etapes)
    }

    @Test
    fun `femme et femme partagent chacune sans alertes, comme l'onglet Cycle`() {
        assertEquals(
            listOf(Notifications, PartageCycle, Sos, Verrou, Sauvegarde),
            EtapesConfiguration.pour(myla, mapOf("a" to anne), sauvegardeFaite = false),
        )
    }

    @Test
    fun `homme seul avant l'arrivee de sa partenaire n'a pas encore d'alertes`() {
        assertEquals(listOf(Notifications, Sos, Verrou, Sauvegarde), EtapesConfiguration.pour(yassine, emptyMap(), sauvegardeFaite = false))
    }

    @Test
    fun `une sauvegarde deja faite retire l'etape`() {
        val etapes = EtapesConfiguration.pour(myla, mapOf("y" to yassine), sauvegardeFaite = true)
        assertEquals(4, etapes.size)
        assertFalse(Sauvegarde in etapes)
    }

    @Test
    fun `restantes garde l'ordre et saute les etapes faites`() {
        val etapes = listOf(Notifications, PartageCycle, Sos, Sauvegarde)
        val etat = EtatConfiguration(faites = setOf(Notifications.name, Sos.name))
        assertEquals(listOf(PartageCycle, Sauvegarde), EtapesConfiguration.restantes(etapes, etat))
        assertEquals(etapes, EtapesConfiguration.restantes(etapes, null))
    }

    @Test
    fun `carte de l'accueil due tant que le recapitulatif n'est pas valide`() {
        assertTrue(EtapesConfiguration.carteDue(null))
        assertTrue(EtapesConfiguration.carteDue(EtatConfiguration(faites = setOf(Notifications.name))))
        assertFalse(EtapesConfiguration.carteDue(EtatConfiguration(ouverte = true)))
        assertFalse(EtapesConfiguration.carteDue(EtatConfiguration(terminee = true)))
    }
}
