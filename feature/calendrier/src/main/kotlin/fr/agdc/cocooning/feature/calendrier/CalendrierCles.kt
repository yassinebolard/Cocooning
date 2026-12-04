package fr.agdc.cocooning.feature.calendrier

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.agenda.MagasinReglagesAgenda
import fr.agdc.cocooning.core.agenda.domaine.Participants
import fr.agdc.cocooning.core.agenda.donnees.AgendaRepository
import fr.agdc.cocooning.core.agenda.telephone.AgendasDuTelephone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId

/** Onglet Calendrier, cinquième onglet de la barre. */
@Serializable
data object CalendrierCle : NavKey

/**
 * Création (sans [id]) ou modification d'un évènement, au-dessus de l'onglet.
 *
 * @param jour jour proposé pour un nouvel évènement (« 2026-12-03 »), celui choisi dans le calendrier.
 */
@Serializable
data class EvenementCle(val id: String? = null, val jour: String? = null) : NavKey

/** Réglages de l'agenda du téléphone : copie Cocooning (EF-CAL-03) et agendas importés (EF-CAL-04). */
@Serializable
data object AgendaTelephoneCle : NavKey

/** Export .ics des évènements choisis (EF-CAL-07). */
@Serializable
data object ExportIcsCle : NavKey

/** Aperçu et import d'un fichier .ics, désigné par son adresse Android (content://...). */
@Serializable
data class ImportIcsCle(val adresse: String) : NavKey

/** Un autre membre de l'espace, pour le choix « Pour qui ». */
data class Membre(val id: String, val prenom: String)

/**
 * Ce dont les écrans du calendrier ont besoin, fourni par l'appli.
 *
 * @param moi identifiant du membre de ce téléphone.
 * @param partenaire l'autre membre, nul tant qu'il n'a pas rejoint l'espace.
 * @param jours date du jour, réémise à minuit.
 * @param copieChangee la copie vers l'agenda du téléphone vient d'être activée, coupée ou autorisée.
 * @param cycleDisponible ce téléphone suit un cycle (madame) : le choix « Mes règles » est proposé.
 * @param reglesPrevues prochaines règles prévues sur ce téléphone (EF-CAL-06), vide ailleurs.
 * @param reglesPartagees règles prévues qu'une partenaire a accepté de mettre dans l'agenda de ce
 *   téléphone (chez monsieur), vides dès qu'elle coupe ce partage.
 */
class DependancesCalendrier(
    val depot: AgendaRepository,
    val reglages: MagasinReglagesAgenda,
    val telephone: AgendasDuTelephone,
    val moi: () -> String,
    val partenaire: Flow<Membre?>,
    val jours: Flow<LocalDate>,
    val zone: () -> ZoneId = ZoneId::systemDefault,
    val copieChangee: () -> Unit = {},
    val cycleDisponible: Flow<Boolean> = flowOf(false),
    val reglesPrevues: Flow<List<ClosedRange<LocalDate>>> = flowOf(emptyList()),
    val reglesPartagees: Flow<List<ClosedRange<LocalDate>>> = flowOf(emptyList()),
)

/** « Moi », le prénom de l'autre ou « Nous deux », du point de vue de ce téléphone. */
fun libelleParticipants(participants: List<String>, moi: String, partenaire: Membre?): String? = when {
    participants.isEmpty() -> null
    Participants.TOUS in participants -> "Nous deux"
    participants == listOf(moi) -> "Moi"
    partenaire != null && participants == listOf(partenaire.id) -> partenaire.prenom
    else -> null
}
