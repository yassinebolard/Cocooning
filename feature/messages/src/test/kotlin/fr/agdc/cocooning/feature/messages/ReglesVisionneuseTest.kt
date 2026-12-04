package fr.agdc.cocooning.feature.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglesVisionneuseTest {

    @Test
    fun `un toucher bascule les commandes`() {
        assertFalse(ReglesVisionneuse.commandesApresToucher(visibles = true, lecteurEcran = false))
        assertTrue(ReglesVisionneuse.commandesApresToucher(visibles = false, lecteurEcran = false))
    }

    @Test
    fun `avec TalkBack les commandes restent affichees`() {
        assertTrue(ReglesVisionneuse.commandesApresToucher(visibles = true, lecteurEcran = true))
        assertTrue(ReglesVisionneuse.commandesAffichees(voulues = false, lecteurEcran = true))
        assertFalse(ReglesVisionneuse.commandesAffichees(voulues = false, lecteurEcran = false))
    }

    @Test
    fun `un glissement long vers le bas ferme`() {
        assertTrue(ReglesVisionneuse.fermerApresGlissement(ReglesVisionneuse.SEUIL_FERMETURE_DP, vitesseDp = 0f))
    }

    @Test
    fun `un glissement court et lent ne ferme pas`() {
        assertFalse(ReglesVisionneuse.fermerApresGlissement(40f, vitesseDp = 200f))
        assertFalse(ReglesVisionneuse.fermerApresGlissement(0f, vitesseDp = 5000f))
    }

    @Test
    fun `un glissement court mais rapide ferme`() {
        assertTrue(ReglesVisionneuse.fermerApresGlissement(30f, vitesseDp = ReglesVisionneuse.VITESSE_FERMETURE_DP))
    }

    @Test
    fun `le fond reste sombre pendant le glissement`() {
        assertEquals(1f, ReglesVisionneuse.opaciteFond(0f), 0f)
        assertEquals(0.4f, ReglesVisionneuse.opaciteFond(10_000f), 0f)
    }
}
