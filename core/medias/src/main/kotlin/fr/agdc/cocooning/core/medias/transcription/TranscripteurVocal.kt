package fr.agdc.cocooning.core.medias.transcription

import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.donnees.SourceTranscriptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Moteur qui tire le texte d'un son mono à 16 kHz, entièrement sur le téléphone. Renvoie une
 * chaîne vide quand il n'entend aucune parole.
 */
fun interface MoteurTranscription {
    suspend fun transcrire(son: FloatArray): String
}

/**
 * Transcription des notes vocales à la demande (exigence SHOULD du cahier) : le son est décodé
 * en mémoire, transcrit par [moteur] sans rien envoyer, et le texte gardé dans la base chiffrée
 * ([SourceTranscriptions]). L'autre téléphone n'en sait rien.
 *
 * Une note à la fois : le moteur occupe le processeur et quelques centaines de Mo. Les demandes
 * suivantes attendent leur tour, et la transcription continue si l'on quitte l'écran.
 *
 * @param estDisponible vrai si le moteur peut tourner sur ce téléphone (évalué une fois, hors
 * du fil principal).
 * @param decoder son d'un fichier chiffré ; remplaçable dans les tests.
 */
class TranscripteurVocal(
    private val dossier: File,
    private val moteur: MoteurTranscription,
    private val source: SourceTranscriptions,
    estDisponible: () -> Boolean = { true },
    private val portee: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val decoder: (File, ByteArray) -> FloatArray = DecodeurVocal::pcm16k,
) {
    private val verrou = Mutex()
    private val _enCours = MutableStateFlow<Set<IdMessage>>(emptySet())
    private val _disponible = MutableStateFlow(false)

    /** Faux tant que le moteur n'est pas vérifié, et pour de bon sur un téléphone incompatible. */
    val disponible: StateFlow<Boolean> = _disponible.asStateFlow()

    init {
        portee.launch { _disponible.value = runCatching(estDisponible).getOrDefault(false) }
    }

    /** Notes en cours de transcription ou qui attendent leur tour. */
    val enCours: StateFlow<Set<IdMessage>> = _enCours.asStateFlow()

    fun textes(conversation: IdConversation): Flow<Map<IdMessage, String>> = source.observer(conversation)

    /** Vrai si [piece] est une note vocale présente sur ce téléphone. */
    fun transcriptible(piece: PieceJointe) = piece.type == TypeMedia.Vocal &&
        (piece.etat == EtatPieceJointe.Prete || piece.etat == EtatPieceJointe.ATeleverser)

    /**
     * Lance la transcription de la note [id] ; [surEchec] est appelé si elle échoue. Une note
     * déjà en cours n'est pas relancée.
     */
    fun lancer(id: IdMessage, piece: PieceJointe, surEchec: () -> Unit = {}) {
        if (!transcriptible(piece)) return surEchec()
        var nouvelle = false
        _enCours.update { if (id in it) it else it + id.also { nouvelle = true } }
        if (!nouvelle) return
        portee.launch {
            try {
                val texte = verrou.withLock {
                    val son = decoder(File(dossier, piece.fichier), piece.cle)
                    moteur.transcrire(Normalisation.appliquer(son)).trim()
                }
                source.enregistrer(id, texte)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Fichier illisible, mémoire insuffisante ou moteur absent : rien n'est gardé.
                surEchec()
            } finally {
                _enCours.update { it - id }
            }
        }
    }
}
