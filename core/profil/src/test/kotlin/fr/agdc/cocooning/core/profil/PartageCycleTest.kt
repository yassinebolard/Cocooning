package fr.agdc.cocooning.core.profil

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PartageCycleTest {
    /** Même réglage que [MagasinProfilsPreferences]. */
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `regles dans son agenda coupees par defaut`() {
        assertFalse(ReglagesPartageCycle().reglesAgenda)
        assertFalse(ReglagesPartageCycle().actif)
        // Seul, cet accord suffit à rendre le partage actif.
        assertTrue(ReglagesPartageCycle(reglesAgenda = true).actif)
    }

    @Test
    fun `un etat enregistre avant les regles prevues reste lisible`() {
        // Préférences écrites par la version précédente : ni reglesAgenda ni reglesPrevues.
        val ancien = """
            {"moi":{"prenom":"Hugo","sexe":"Homme"},
             "partageCycle":{"phase":true,"regles":true},
             "resumesCycle":{"elle":{"phase":"Luteale","reglesDu":20800,"reglesAu":20803}}}
        """.trimIndent()
        val etat = json.decodeFromString(EtatProfils.serializer(), ancien)
        assertFalse(etat.partageCycle.reglesAgenda)
        assertTrue(etat.partageCycle.phase)
        val resume = etat.resumesCycle.getValue("elle")
        assertEquals(PhasePartagee.Luteale, resume.phase)
        assertTrue(resume.reglesPrevues.isEmpty())
    }

    @Test
    fun `aller-retour avec les regles prevues`() {
        val etat = EtatProfils(
            partageCycle = ReglagesPartageCycle(reglesAgenda = true),
            resumesCycle = mapOf("elle" to ResumeCycle(reglesPrevues = listOf(PeriodePartagee(20_800, 20_804)))),
        )
        val relu = json.decodeFromString(EtatProfils.serializer(), json.encodeToString(EtatProfils.serializer(), etat))
        assertEquals(etat, relu)
        assertEquals(LocalDate.ofEpochDay(20_800)..LocalDate.ofEpochDay(20_804), relu.resumesCycle.getValue("elle").reglesPrevues.single().jours)
    }
}
