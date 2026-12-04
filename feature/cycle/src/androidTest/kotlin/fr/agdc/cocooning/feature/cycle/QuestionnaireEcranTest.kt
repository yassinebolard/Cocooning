package fr.agdc.cocooning.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ParametresCycle
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.donnees.CycleRepositoryLocal
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.donnees.SourceCyclesMemoire
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import fr.agdc.cocooning.designsystem.CocooningTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Écrans du questionnaire, du calendrier et des réglages, à 100 et 200 % de police (sur appareil). */
@RunWith(AndroidJUnit4::class)
class QuestionnaireEcranTest {

    @get:Rule
    val compose = createComposeRule()

    private val aujourdhui = LocalDate.of(2026, 11, 12)
    private val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 10, 4), LocalDate.of(2026, 10, 8)),
        CycleSaisi(2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5)),
    )

    private val envois = mutableListOf<EnvoiHumeur>()

    private fun dependances(journal: JournalCycleMemoire) = DependancesCycle(
        CycleRepositoryLocal(SourceCyclesMemoire(historique, ParametresCycle())),
        Clock.fixed(aujourdhui.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()),
        flowOf(aujourdhui),
        journal,
        PartageBesoins(partenaire = flowOf("Yassine"), envoyer = { envois += it }),
    )

    @Test
    fun besoins_partages_seulement_sur_une_touche() {
        val journal = JournalCycleMemoire()
        val vm = QuestionnaireViewModel(dependances(journal), null)
        compose.setContent { Police(2f) { QuestionnaireRoute(vm, onFermer = {}, onReglages = {}) } }
        compose.onNodeWithText("Sereine").performScrollTo().performClick()
        compose.onNodeWithText("Calme").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(emptyList<EnvoiHumeur>(), envois)
        compose.onNodeWithContentDescription("Envoyer mes besoins à Yassine").performScrollTo().performClick()
        compose.waitUntil(5_000) { envois.isNotEmpty() }
        assertEquals(listOf("besoin.calme"), envois.single().puces)
        compose.onNodeWithText("Envoyé à Yassine").assertExists()
        compose.onNodeWithContentDescription("Envoyer mes besoins et mes émotions à Yassine").performScrollTo().performClick()
        compose.waitUntil(5_000) { envois.size == 2 }
        assertEquals(listOf("humeur.serenite", "besoin.calme"), envois.last().puces)
    }

    @Composable
    private fun Police(echelle: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, echelle)) { CocooningTheme { contenu() } }
    }

    @Test
    fun questionnaire_enregistre_chaque_touche() {
        val journal = JournalCycleMemoire(reglages = ReglagesQuestionnaire(signesOvulation = true))
        val vm = QuestionnaireViewModel(dependances(journal), null)
        compose.setContent { Police(1f) { QuestionnaireRoute(vm, onFermer = {}, onReglages = {}) } }
        compose.onNodeWithContentDescription("Humeur : Bien").performClick().assertIsSelected()
        compose.onNodeWithText("Sereine").performClick()
        compose.onNodeWithContentDescription("Énergie : 4 sur 5").performClick()
        compose.onNodeWithText("Test LH").performScrollTo()
        compose.onNodeWithText("Positif").performScrollTo().performClick()
        compose.waitForIdle()
        val notee = runBlocking { journal.journeeDu(aujourdhui) }!!
        assertEquals(Humeur.Bien, notee.humeur)
        assertEquals(setOf(Emotion.Sereine), notee.emotions)
        assertEquals(4, notee.energie)
        assertEquals(TestLh.Positif, notee.testLh)
    }

    @Test
    fun questionnaire_police_200() {
        val journal = JournalCycleMemoire(listOf(Journee(aujourdhui, humeur = Humeur.Moyen, temperature = 3660)), ReglagesQuestionnaire(signesOvulation = true))
        val vm = QuestionnaireViewModel(dependances(journal), null)
        compose.setContent { Police(2f) { QuestionnaireRoute(vm, onFermer = {}, onReglages = {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Température").performScrollTo()
        compose.onNodeWithContentDescription("36 virgule 60 degrés").assertExists()
        compose.onNodeWithText("Terminé").performScrollTo()
    }

    @Test
    fun calendrier_et_reglages() {
        val journal = JournalCycleMemoire(
            listOf(Journee(LocalDate.of(2026, 11, 3), energie = 2), Journee(LocalDate.of(2026, 11, 10), testLh = TestLh.Positif)),
            ReglagesQuestionnaire(signesOvulation = true),
        )
        val vm = CalendrierCycleViewModel(dependances(journal))
        var ouvert: LocalDate? = null
        compose.setContent { Police(1f) { CalendrierCycleRoute(vm, onJour = { ouvert = it }, onRetour = {}) } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Mercredi 11 novembre, ovulation repérée par tes signes", substring = true).assertExists()
        compose.onNodeWithContentDescription("Mardi 3 novembre, règles, noté").performClick()
        assertEquals(LocalDate.of(2026, 11, 3), ouvert)
        compose.onNodeWithContentDescription("Mois suivant").performClick()
        compose.waitForIdle()
    }

    @Test
    fun calendrier_police_200() {
        val vm = CalendrierCycleViewModel(dependances(JournalCycleMemoire()))
        compose.setContent { Police(2f) { CalendrierCycleRoute(vm, onJour = {}, onRetour = {}) } }
        compose.waitForIdle()
    }

    @Test
    fun reglages_police_200() {
        val journal = JournalCycleMemoire(reglages = ReglagesQuestionnaire(rappel = true))
        val vm = ReglagesQuestionnaireViewModel(dependances(journal))
        compose.setContent { Police(2f) { ReglagesQuestionnaireRoute(vm, onRetour = {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Signes d'ovulation").performClick()
        compose.waitForIdle()
        assertEquals(true, runBlocking { journal.reglagesActuels() }.signesOvulation)
    }
}
