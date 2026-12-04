package fr.agdc.cocooning.feature.notes

import androidx.navigation3.runtime.NavKey
import fr.agdc.cocooning.core.notes.donnees.NotesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/** Onglet Notes, quatrième onglet de la barre. */
@Serializable
data object NotesCle : NavKey

/** Une note ouverte, au-dessus de l'onglet Notes. */
@Serializable
data class NoteCle(val id: String) : NavKey


/**
 * Ce dont les écrans des notes ont besoin, fourni par l'appli.
 *
 * @param nomAuteur « toi » pour le membre de ce téléphone, le prénom de l'autre sinon (EF-NOT-07).
 */
class DependancesNotes(
    val depot: NotesRepository,
    val nomAuteur: (String) -> String,
    val reglages: ReglagesNotes = ReglagesNotesMemoire(),
    val images: ImagesNotes? = null,
    val vocaux: VocauxNotes? = null,
    val garde: GardeNotes? = null,
)

/** Choix d'affichage gardés par téléphone : grille ou liste, ordre. */
interface ReglagesNotes {
    val grille: Flow<Boolean>
    val tri: Flow<TriNotes>
    suspend fun changerGrille(grille: Boolean)
    suspend fun changerTri(tri: TriNotes)
}

/** Réglages en mémoire (tests, aperçus). */
class ReglagesNotesMemoire : ReglagesNotes {
    private val etatGrille = MutableStateFlow(true)
    private val etatTri = MutableStateFlow(TriNotes.Modification)
    override val grille: Flow<Boolean> = etatGrille
    override val tri: Flow<TriNotes> = etatTri
    override suspend fun changerGrille(grille: Boolean) {
        etatGrille.value = grille
    }
    override suspend fun changerTri(tri: TriNotes) {
        etatTri.value = tri
    }
}

/** Création rapide (appui long sur +, raccourcis de l'icône). */
enum class CreationRapide { Note, Liste }
