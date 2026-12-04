package fr.agdc.cocooning.core.profil

import kotlinx.serialization.Serializable

/**
 * Réglages de la messagerie sur ce téléphone (Réglages > Messages).
 *
 * @param reactionRapide réaction posée par un double tap sur un message (EF-MSG-08).
 */
@Serializable
data class ReglagesMessagerie(val reactionRapide: String = REACTION_PAR_DEFAUT) {
    /** La réaction retenue : une des proposées ou un emoji de la palette, sinon celle par défaut. */
    val reaction: String get() = reactionRapide.takeIf { estReaction(it) } ?: REACTION_PAR_DEFAUT

    companion object {
        const val REACTION_PAR_DEFAUT = "❤️"

        /** Réactions proposées d'un toucher dans le menu d'un message, et pour le double tap. */
        val REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")

        /**
         * Vrai pour un emoji seul, d'une liste ou de la palette complète : la même règle que la
         * messagerie applique aux réactions reçues (pas de texte, pas d'espace, 32 caractères au plus).
         */
        fun estReaction(emoji: String): Boolean =
            emoji in REACTIONS || (emoji.isNotEmpty() && emoji.length <= 32 && emoji.none { it.isWhitespace() || it.isLetter() })
    }
}

suspend fun MagasinProfils.changerReactionRapide(emoji: String) = modifier {
    it.copy(messagerie = it.messagerie.copy(reactionRapide = emoji.takeIf { e -> ReglagesMessagerie.estReaction(e) } ?: ReglagesMessagerie.REACTION_PAR_DEFAUT))
}
