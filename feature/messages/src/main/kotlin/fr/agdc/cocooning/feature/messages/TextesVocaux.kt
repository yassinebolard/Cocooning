package fr.agdc.cocooning.feature.messages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.agdc.cocooning.core.medias.transcription.TranscripteurVocal
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.designsystem.components.TexteVocal

/** Message court si une note n'a pas pu être transcrite. */
internal const val TEXTE_TRANSCRIPTION_IMPOSSIBLE = "Transcription impossible."

/**
 * Texte de chaque note vocale de la conversation pour sa bulle : déjà transcrite, en cours, ou
 * à transcrire d'un toucher. Nul quand il n'y a pas de bouton à montrer (téléphone
 * incompatible, note pas encore reçue).
 */
@Composable
internal fun textesVocaux(
    transcripteur: TranscripteurVocal?,
    conversation: IdConversation?,
    onSignaler: (String?) -> Unit,
): (IdMessage, PieceJointe) -> TexteVocal? {
    if (transcripteur == null || conversation == null) return { _, _ -> null }
    val disponible by transcripteur.disponible.collectAsStateWithLifecycle()
    val flux = remember(transcripteur, conversation) { transcripteur.textes(conversation) }
    val textes by flux.collectAsStateWithLifecycle(emptyMap())
    val enCours by transcripteur.enCours.collectAsStateWithLifecycle()
    val signaler by rememberUpdatedState(onSignaler)
    if (!disponible) return { id, _ -> textes[id]?.let { TexteVocal(it) } }
    return { id, piece ->
        val texte = textes[id]
        when {
            texte != null -> TexteVocal(texte)
            id in enCours -> TexteVocal(null, enCours = true)
            transcripteur.transcriptible(piece) -> TexteVocal(null) {
                transcripteur.lancer(id, piece) { signaler(TEXTE_TRANSCRIPTION_IMPOSSIBLE) }
            }
            else -> null
        }
    }
}

