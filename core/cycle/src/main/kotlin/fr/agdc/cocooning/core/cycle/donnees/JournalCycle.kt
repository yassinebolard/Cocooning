package fr.agdc.cocooning.core.cycle.donnees

import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.ReglagesQuestionnaire
import fr.agdc.cocooning.core.cycle.domaine.SignalMedical
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/**
 * Réponses au questionnaire quotidien et ses réglages, sur le téléphone de madame (base chiffrée
 * du cycle, comprise dans la sauvegarde). Rien de ce journal ne part chez monsieur.
 */
interface JournalCycle {
    /** Toutes les journées notées, de la plus ancienne à la plus récente. */
    fun journees(): Flow<List<Journee>>

    fun journee(date: LocalDate): Flow<Journee?>

    /** Enregistre [journee] ; une journée sans réponse ni « Passer » est effacée. */
    suspend fun enregistrer(journee: Journee)

    fun reglages(): Flow<ReglagesQuestionnaire>

    suspend fun reglagesActuels(): ReglagesQuestionnaire

    suspend fun journeeDu(date: LocalDate): Journee?

    suspend fun enregistrerReglages(reglages: ReglagesQuestionnaire)

    /**
     * Signaux médicaux que madame a masqués avec « Masquer » (EF-CYC-11), nul si elle n'a rien
     * masqué. La carte revient dès que la liste des signaux change.
     */
    fun signauxMasques(): Flow<Set<SignalMedical>?>

    suspend fun masquerSignaux(signaux: Set<SignalMedical>)

    /** Dernier jour où la carte du 3114 a été montrée après le point du jour, nul sinon. */
    suspend fun detresseVueLe(): LocalDate?

    suspend fun noterDetresseVue(le: LocalDate)
}

/** Journal en mémoire, pour les tests et les aperçus. */
class JournalCycleMemoire(
    initial: List<Journee> = emptyList(),
    reglages: ReglagesQuestionnaire = ReglagesQuestionnaire(),
) : JournalCycle {
    private val etat = MutableStateFlow(initial.associateBy { it.date })
    private val params = MutableStateFlow(reglages)

    override fun journees(): Flow<List<Journee>> = etat.map { it.values.sortedBy { j -> j.date } }
    override fun journee(date: LocalDate): Flow<Journee?> = etat.map { it[date] }
    override suspend fun journeeDu(date: LocalDate): Journee? = etat.value[date]

    override suspend fun enregistrer(journee: Journee) {
        val bornee = journee.bornee()
        etat.update { if (bornee.remplie || bornee.passee) it + (bornee.date to bornee) else it - bornee.date }
    }

    override fun reglages(): Flow<ReglagesQuestionnaire> = params.asStateFlow()
    override suspend fun reglagesActuels(): ReglagesQuestionnaire = params.value
    override suspend fun enregistrerReglages(reglages: ReglagesQuestionnaire) {
        params.value = reglages
    }

    private val masques = MutableStateFlow<Set<SignalMedical>?>(null)
    private var detresseVue: LocalDate? = null

    override fun signauxMasques(): Flow<Set<SignalMedical>?> = masques.asStateFlow()

    override suspend fun masquerSignaux(signaux: Set<SignalMedical>) {
        masques.value = signaux
    }

    override suspend fun detresseVueLe(): LocalDate? = detresseVue

    override suspend fun noterDetresseVue(le: LocalDate) {
        detresseVue = le
    }
}
