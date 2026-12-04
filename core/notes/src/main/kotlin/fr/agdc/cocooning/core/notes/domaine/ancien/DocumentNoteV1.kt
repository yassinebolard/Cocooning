package fr.agdc.cocooning.core.notes.domaine.ancien

import fr.agdc.cocooning.core.notes.domaine.Estampille
import fr.agdc.cocooning.core.notes.domaine.Registre
import kotlinx.serialization.Serializable

/*
 * Format 1 des notes (du 29/11/2026 au lot 1 de la refonte) : titre, texte brut, catégorie fixe
 * et cases. Il ne sert plus qu'à relire l'ancienne table du téléphone et du serveur pour la
 * convertir au format 2 (ConversionV1.kt). Le JSON est inchangé : seuls les noms des classes
 * Kotlin ont pris le suffixe V1.
 */

/** Une case du format 1. */
@Serializable
data class ElementListeV1(
    val id: String,
    val texte: Registre<String>,
    val cochee: Registre<Boolean>,
    val position: Registre<Double>,
    val supprime: Registre<Boolean>,
)

/** Une note du format 1, telle qu'elle est rangée dans la table `notes` et sur `/v1/notes`. */
@Serializable
data class DocumentNoteV1(
    val id: String,
    val creeLe: Estampille,
    val titre: Registre<String>,
    val texte: Registre<String>,
    val couleur: Registre<String>,
    val categorie: Registre<String>,
    val epinglee: Registre<Boolean>,
    val supprimee: Registre<Boolean>,
    val elements: Map<String, ElementListeV1> = emptyMap(),
)
