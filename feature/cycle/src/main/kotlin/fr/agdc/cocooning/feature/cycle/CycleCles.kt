package fr.agdc.cocooning.feature.cycle

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.cycle.donnees.CycleRepository
import fr.agdc.cocooning.core.cycle.donnees.JournalCycle
import fr.agdc.cocooning.core.cycle.donnees.JournalCycleMemoire
import fr.agdc.cocooning.core.cycle.donnees.joursCalendrier
import fr.agdc.cocooning.core.profil.EnvoiHumeur
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.Clock
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Onglet Cycle, troisième onglet de la barre. */
@Serializable
data object CycleCle : NavKey

/** Correction des dates des règles du cycle [cycleId], au-dessus de l'onglet Cycle. */
@Serializable
data class CorrectionCycleCle(val cycleId: Long) : NavKey

/** « 🗂️ Historique » : les règles passées, à corriger, et l'ajout de règles oubliées. */
@Serializable
data object HistoriqueCycleCle : NavKey

/** Ajout de règles passées oubliées. */
@Serializable
data object AjoutReglesCle : NavKey

/** Modification des durées habituelles et de la contraception déclarées (EF-CYC-02). */
@Serializable
data object ReglagesCycleCle : NavKey

/**
 * Questionnaire du jour [date] (au format ISO, `2026-11-30`), aujourd'hui si nulle (EF-CYC-06).
 * Un jour passé se complète depuis le calendrier.
 */
@Serializable
data class QuestionnaireCle(val date: String? = null) : NavKey

/** Réglages du questionnaire : rappel, pause, signes d'ovulation. */
@Serializable
data object ReglagesQuestionnaireCle : NavKey

/** Calendrier du cycle (EF-CYC-09). */
@Serializable
data object CalendrierCycleCle : NavKey

/** Graphiques du cycle (EF-CYC-10). */
@Serializable
data object GraphiquesCycleCle : NavKey

/**
 * « Pour le médecin » : export PDF ou CSV pour un rendez-vous médical (EF-CYC-13). Point d'entrée
 * public : l'icône de partage de l'onglet Cycle et « Préparer le rendez-vous » de la carte des
 * signaux y mènent.
 */
@Serializable
data object ExportCycleCle : NavKey

/**
 * Ce dont les écrans du cycle ont besoin, fourni par l'application.
 *
 * @param jours date du jour, réémise à minuit.
 */
class DependancesCycle(
    val depot: CycleRepository,
    val horloge: Clock = Clock.systemDefaultZone(),
    val jours: Flow<LocalDate> = joursCalendrier(horloge),
    /** Réponses au questionnaire et ses réglages, sur ce téléphone seulement. */
    val journal: JournalCycle = JournalCycleMemoire(),
    val partage: PartageBesoins = PartageBesoins(),
)

/**
 * Envoi volontaire des besoins du jour (section 5.4) par la messagerie chiffrée, comme l'écran
 * « Comment je me sens ». Un envoi remplace le précédent et s'éteint le lendemain à 4 h.
 *
 * @param partenaire prénom de celui qui le recevra, nul tant que personne n'a rejoint l'espace.
 */
class PartageBesoins(
    val partenaire: Flow<String?> = flowOf(null),
    val envoyer: suspend (EnvoiHumeur) -> Unit = {},
)
