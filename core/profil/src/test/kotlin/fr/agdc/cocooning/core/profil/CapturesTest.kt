package fr.agdc.cocooning.core.profil

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapturesTest {
    private val partage = ModeCycle.ResumesPartages(mapOf("m1" to "Alex"))

    @Test
    fun `cycle bloque par defaut chez elle (ENF-SEC-08)`() {
        assertTrue(ProtectionCaptures.cycleProtege(ModeCycle.SuiviPersonnel, ReglagesCaptures()))
        assertFalse(ProtectionCaptures.cycleProtege(ModeCycle.SuiviPersonnel, ReglagesCaptures(bloquerCycle = false)))
    }

    @Test
    fun `chez lui le resume de sa partenaire reste bloque, sans reglage`() {
        assertTrue(ProtectionCaptures.cycleProtege(partage, ReglagesCaptures(bloquerCycle = false)))
        assertFalse(ProtectionCaptures.reglageVisible(partage))
        assertTrue(ProtectionCaptures.reglageVisible(ModeCycle.SuiviPersonnel))
    }

    @Test
    fun `sans cycle rien n'est bloque`() {
        assertFalse(ProtectionCaptures.cycleProtege(ModeCycle.Aucun, ReglagesCaptures()))
        assertFalse(ProtectionCaptures.reglageVisible(ModeCycle.Aucun))
    }

    @Test
    fun `un etat enregistre avant le reglage se relit bloque`() {
        val ancien = Json { ignoreUnknownKeys = true }.decodeFromString(EtatProfils.serializer(), "{}")
        assertEquals(ReglagesCaptures(bloquerCycle = true), ancien.captures)
    }
}
