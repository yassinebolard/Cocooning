package fr.agdc.cocooning.core.cycle.domaine

import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuestionnaireTest {

    private val debut = LocalDate.of(2026, 11, 1)
    private val historique = listOf(CycleSaisi(1, debut, LocalDate.of(2026, 11, 5)))
    private val parametres = ParametresCycle(dureeCycle = 28, dureeRegles = 5)
    private val base = listOf(Question.Humeur, Question.Emotions, Question.Energie, Question.Sommeil, Question.Douleur)

    private fun attendu(vararg en: Question) = base + en + Question.Besoins

    private fun questions(date: LocalDate, reglages: ReglagesQuestionnaire = ReglagesQuestionnaire(), deja: Journee? = null) =
        Questionnaire.questions(CalculateurCycle.etat(historique, parametres, date), reglages, deja, date)

    @Test
    fun `pendant les regles le flux s'ajoute aux questions de tous les jours`() {
        assertEquals(attendu(Question.Flux), questions(LocalDate.of(2026, 11, 3)))
    }

    @Test
    fun `en phase folliculaire seules les questions de tous les jours restent`() {
        assertEquals(attendu(), questions(LocalDate.of(2026, 11, 8)))
    }

    @Test
    fun `en phase luteale les signes du corps, puis la concentration en fin de phase`() {
        assertEquals(attendu(Question.Corps), questions(LocalDate.of(2026, 11, 20)))
        // Règles prévues le 29 : les 5 derniers jours commencent le 24.
        assertEquals(attendu(Question.Corps, Question.Concentration), questions(LocalDate.of(2026, 11, 25)))
    }

    @Test
    fun `sans cycle saisi, les questions de tous les jours`() {
        val etat = CalculateurCycle.etat(emptyList(), parametres, debut)
        assertEquals(attendu(), Questionnaire.questions(etat, ReglagesQuestionnaire(), null, debut))
    }

    @Test
    fun `les signes d'ovulation n'apparaissent qu'avec le reglage`() {
        val signes = ReglagesQuestionnaire(signesOvulation = true)
        // Ovulation estimée le 16 : fenêtre du 11 au 16, test LH du 9 au 18.
        assertEquals(attendu(Question.Temperature, Question.Glaire, Question.TestLh), questions(LocalDate.of(2026, 11, 12), signes))
        assertEquals(attendu(Question.Temperature, Question.Glaire), questions(LocalDate.of(2026, 11, 7), signes))
        // Pendant les règles : ni glaire ni test.
        assertEquals(attendu(Question.Flux, Question.Temperature), questions(LocalDate.of(2026, 11, 2), signes))
        assertFalse(Question.Temperature in questions(LocalDate.of(2026, 11, 12)))
    }

    @Test
    fun `une question deja repondue reste affichee`() {
        val deja = Journee(LocalDate.of(2026, 11, 8), flux = Flux.Spotting)
        assertTrue(Question.Flux in questions(LocalDate.of(2026, 11, 8), deja = deja))
    }

    @Test
    fun `journee vide effacee, journee passee gardee, valeurs bornees`() = runTest {
        val journal = JournalCycleMemoire()
        val jour = LocalDate.of(2026, 11, 8)
        journal.enregistrer(Journee(jour, energie = 9, temperature = 4000))
        val gardee = journal.journeeDu(jour)!!
        assertEquals(5, gardee.energie)
        assertEquals(3850, gardee.temperature)
        journal.enregistrer(Journee(jour))
        assertNull(journal.journeeDu(jour))
        journal.enregistrer(Journee(jour, passee = true))
        assertTrue(journal.journees().first().single().passee)
    }

    @Test
    fun `partage du jour, besoins seuls ou avec les emotions connues, jamais le reste`() {
        val jour = Journee(
            LocalDate.of(2026, 11, 8),
            humeur = Humeur.Mal,
            emotions = setOf(Emotion.Debordee, Emotion.SautesHumeur),
            energie = 1,
            flux = Flux.Abondant,
            temperature = 3660,
            besoins = setOf("besoin.calme", "besoin.calin"),
        )
        assertEquals(listOf("besoin.calme", "besoin.calin"), PartageJour.envoi(jour, avecHumeur = false, le = 0)!!.puces)
        assertEquals(listOf("humeur.stress", "besoin.calme", "besoin.calin"), PartageJour.envoi(jour, avecHumeur = true, le = 0)!!.puces)
        assertNull(PartageJour.envoi(jour.copy(besoins = emptySet()), avecHumeur = false, le = 0))
        assertNull(PartageJour.envoi(Journee(jour.date, emotions = setOf(Emotion.SautesHumeur)), avecHumeur = true, le = 0))
    }

    @Test
    fun `reglages coupes par defaut`() {
        val r = ReglagesQuestionnaire()
        assertFalse(r.rappel)
        assertFalse(r.signesOvulation)
        assertFalse(r.enPause)
        assertFalse(r.copy(rappel = true, enPause = true).rappelActif)
    }

    @Test
    fun `antidouleur demande pendant les regles des 5 sur 10`() {
        val regles = LocalDate.of(2026, 11, 3)
        val q = questions(regles)
        assertFalse(Questionnaire.demanderAntidouleur(q, Journee(regles, intensiteDouleur = 4)))
        assertTrue(Questionnaire.demanderAntidouleur(q, Journee(regles, intensiteDouleur = 5)))
        // Hors des règles, même une forte douleur ne pose pas la question.
        val milieu = LocalDate.of(2026, 11, 15)
        assertFalse(Questionnaire.demanderAntidouleur(questions(milieu), Journee(milieu, intensiteDouleur = 9)))
        // Une réponse déjà donnée reste affichée.
        val repondue = Journee(milieu, intensiteDouleur = 2, antidouleur = Antidouleur.Non)
        assertTrue(Questionnaire.demanderAntidouleur(questions(milieu), repondue))
        assertTrue(repondue.copy(intensiteDouleur = null).remplie)
        assertTrue(Question.Douleur in Questionnaire.repondues(Journee(milieu, antidouleur = Antidouleur.PasPris)))
    }

    @Test
    fun `signaux masques et detresse vue gardes dans le journal`() = runTest {
        val journal = JournalCycleMemoire()
        assertNull(journal.signauxMasques().first())
        journal.masquerSignaux(setOf(SignalMedical.RetardDeRegles))
        assertEquals(setOf(SignalMedical.RetardDeRegles), journal.signauxMasques().first())
        assertNull(journal.detresseVueLe())
        journal.noterDetresseVue(debut)
        assertEquals(debut, journal.detresseVueLe())
    }
}
