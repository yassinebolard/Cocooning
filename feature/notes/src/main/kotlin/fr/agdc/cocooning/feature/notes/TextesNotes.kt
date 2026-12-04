package fr.agdc.cocooning.feature.notes

import fr.agdc.cocooning.core.notes.domaine.CategorieNote
import fr.agdc.cocooning.core.notes.domaine.Note
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ordre de la liste. */
enum class TriNotes(val libelle: String) {
    Modification("Modifiées"),
    Creation("Créées"),
    Titre("Titre"),
}

/**
 * Recherche et filtre de la liste (EF-NOT-05). [dossier] : identifiant du dossier montré, null
 * pour toutes les notes. [categorie] reste pour les anciens appels.
 */
data class FiltresNotes(
    val recherche: String = "",
    val categorie: CategorieNote? = null,
    val dossier: String? = null,
    val tri: TriNotes = TriNotes.Modification,
) {
    val actifs: Boolean get() = recherche.isNotBlank() || categorie != null || dossier != null
}

/**
 * Notes qui passent les filtres. La recherche porte sur le titre, le texte et les cases, sans
 * tenir compte des majuscules ni des accents (« idees » trouve « Idées »).
 */
fun filtrer(notes: List<Note>, filtres: FiltresNotes): List<Note> {
    val mots = normaliser(filtres.recherche).split(' ').filter { it.isNotBlank() }
    val trouvees = notes.filter { note ->
        (filtres.categorie == null || note.categorie == filtres.categorie) &&
            (filtres.dossier == null || note.dossier == filtres.dossier) &&
            mots.all { mot ->
                // Une note verrouillée ne se trouve que par son titre.
                val corps = if (note.verrouillee) emptyList() else listOf(note.texte, note.apercu) + note.cases.map { it.texte }
                mot in normaliser((listOf(note.titre) + corps).joinToString(" "))
            }
    }
    return when (filtres.tri) {
        TriNotes.Modification -> trouvees.sortedByDescending { it.modifieeLe }
        TriNotes.Creation -> trouvees.sortedByDescending { it.creeeLe }
        TriNotes.Titre -> trouvees.sortedBy { normaliser(it.titre.ifBlank { "~" }) }
    }
}

private val diacritiques = Regex("\\p{Mn}+")

internal fun normaliser(texte: String): String =
    Normalizer.normalize(texte.lowercase(Locale.FRENCH), Normalizer.Form.NFD).replace(diacritiques, "").trim()

private val heure = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
private val jourMois = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private val jourMoisAnnee = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

/** « aujourd'hui à 10:42 », « hier à 18:05 », « le 3 novembre à 9:00 », « le 3 novembre 2025 à 9:00 ». */
fun quandLisible(millis: Long, aujourdhui: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val moment = Instant.ofEpochMilli(millis).atZone(zone)
    val jour = moment.toLocalDate()
    val a = heure.format(moment)
    return when {
        jour == aujourdhui -> "aujourd'hui à $a"
        jour == aujourdhui.minusDays(1) -> "hier à $a"
        jour.year == aujourdhui.year -> "le ${jourMois.format(moment)} à $a"
        else -> "le ${jourMoisAnnee.format(moment)} à $a"
    }
}

/** « Modifiée par toi aujourd'hui à 10:42 » (EF-NOT-07). */
fun ligneAuteur(note: Note, nomAuteur: (String) -> String, aujourdhui: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String =
    "Modifiée par ${nomAuteur(note.modifieePar)} ${quandLisible(note.modifieeLe, aujourdhui, zone)}"

private val jourMoisCourt = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

/** « ✏️ toi · 10:42 », « ✏️ Myla · hier », « ✏️ Myla · 3 nov. » : la ligne d'auteur à l'écran. */
fun ligneAuteurCourte(note: Note, nomAuteur: (String) -> String, aujourdhui: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val moment = Instant.ofEpochMilli(note.modifieeLe).atZone(zone)
    val jour = moment.toLocalDate()
    val quand = when (jour) {
        aujourdhui -> heure.format(moment)
        aujourdhui.minusDays(1) -> "hier"
        else -> jourMoisCourt.format(moment)
    }
    return "✏️ ${nomAuteur(note.modifieePar)} · $quand"
}

/** « 2 cases sur 5 cochées », ou null sans liste. */
fun resumeCases(note: Note): String? {
    val cases = note.cases.filter { it.texte.isNotBlank() }
    if (cases.isEmpty()) return null
    val cochees = cases.count { it.cochee }
    return if (cases.size == 1) {
        if (cochees == 1) "1 case, cochée" else "1 case, à cocher"
    } else {
        "$cochees ${if (cochees > 1) "cases cochées" else "case cochée"} sur ${cases.size}"
    }
}
