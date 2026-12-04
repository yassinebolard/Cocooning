package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Texte des notes vocales, tiré sur ce téléphone et gardé dans la base chiffrée de la
 * messagerie. Il n'est jamais envoyé : chaque téléphone transcrit pour lui seul.
 */
interface SourceTranscriptions {
    /** Texte de chaque note vocale déjà transcrite de la conversation. */
    fun observer(conversation: IdConversation): Flow<Map<IdMessage, String>>

    /** Garde le texte ; sans effet si le message a disparu entre-temps. */
    suspend fun enregistrer(id: IdMessage, texte: String, le: Instant = Instant.now())

    suspend fun effacer(id: IdMessage)
}
