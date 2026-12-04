package fr.agdc.cocooning.feature.sos

import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.RaccourcisSos
import fr.agdc.cocooning.feature.sos.domaine.RaccourcisSos.Ouverture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tuile Réglages rapides et widget (EF-SOS-01) : un toucher n'ouvre que le bouton à maintenir. */
class RaccourcisSosTest {
    private val t0 = 1_800_000_000_000L
    private val emise = AlerteEmise(id = "a1", test = false, declencheeLe = t0)

    @Test
    fun `sans alerte le toucher ouvre le bouton a maintenir`() {
        assertEquals(Ouverture.BoutonAMaintenir, RaccourcisSos.ouverture(EtatSos()))
        val tuile = RaccourcisSos.tuile(EtatSos())
        assertEquals("Maintenir 3 s", tuile.sousTitre)
        assertFalse(tuile.allumee)
    }

    @Test
    fun `une alerte montree rouvre son suivi sans rien renvoyer`() {
        val etat = EtatSos(emise = emise)
        assertEquals(Ouverture.SuiviAlerte, RaccourcisSos.ouverture(etat))
        val tuile = RaccourcisSos.tuile(etat)
        assertEquals("Alerte en cours", tuile.sousTitre)
        assertTrue(tuile.allumee)
    }

    @Test
    fun `un essai en cours se dit essai`() {
        assertEquals("Essai en cours", RaccourcisSos.tuile(EtatSos(emise = emise.copy(test = true))).sousTitre)
    }

    @Test
    fun `une alerte cachee par arreter ne se trahit pas`() {
        val etat = EtatSos(emise = emise.copy(arretDemandeLe = t0 + 60_000))
        assertEquals(Ouverture.BoutonAMaintenir, RaccourcisSos.ouverture(etat))
        val tuile = RaccourcisSos.tuile(etat)
        assertEquals("Maintenir 3 s", tuile.sousTitre)
        assertFalse(tuile.allumee)
    }

    @Test
    fun `une alerte finie ne rouvre plus son suivi`() {
        val etat = EtatSos(emise = emise.copy(finLe = t0 + 60_000))
        assertEquals(Ouverture.BoutonAMaintenir, RaccourcisSos.ouverture(etat))
    }

    @Test
    fun `la consigne rappelle les deux temps`() {
        val consigne = RaccourcisSos.consigne("Myla")
        assertTrue(consigne.contains("3 secondes"))
        assertTrue(consigne.contains("5 secondes pour annuler"))
        assertTrue(consigne.contains("Myla"))
    }
}
