package fr.agdc.cocooning.core.messagerie.domaine

import fr.agdc.cocooning.protocole.contenu.ContenuClair
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import fr.agdc.cocooning.protocole.media.LimitesMedias
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** Règles des messages, sans état ni Android : tout ce qui décide se teste ici. */
object ReglesMessages {

    /** Longueur maximale d'un texte, en caractères (ADR 0003). À reprendre de la configuration (ENF-CONF-01). */
    const val LONGUEUR_MAX_PAR_DEFAUT = 10_000

    /** Une réaction est un emoji ; les séquences composées (familles, drapeaux) restent courtes. */
    private const val LONGUEUR_MAX_REACTION = 32

    /**
     * Texte tel qu'il sera enregistré : fins de ligne unifiées, espaces et lignes vides retirés
     * au début et à la fin. L'intérieur du texte n'est pas touché.
     */
    fun normaliser(brut: String): String = brut.replace("\r\n", "\n").replace('\r', '\n').trim()

    /** Vérifie un texte déjà normalisé. La longueur se compte en caractères Unicode, pas en unités UTF-16. */
    fun validerTexte(texte: String, longueurMax: Int = LONGUEUR_MAX_PAR_DEFAUT): ErreurMessagerie? = when {
        texte.isEmpty() -> ErreurMessagerie.TexteVide
        texte.codePointCount(0, texte.length) > longueurMax -> ErreurMessagerie.TexteTropLong(longueurMax)
        else -> null
    }

    /**
     * Une pièce jointe dans les limites de la section 10 du cahier (EF-MSG-06) : blob chiffré pas
     * plus gros que le maximum de son type, durée de vocal bornée, vignette de 8 Ko au plus.
     */
    fun validerPiece(piece: PieceJointe): ErreurMessagerie? {
        val type = when (piece.type) {
            TypeMedia.Image -> ContenuClair.TypeMedia.Image
            TypeMedia.Gif -> ContenuClair.TypeMedia.Gif
            TypeMedia.Video -> ContenuClair.TypeMedia.Video
            TypeMedia.Vocal -> ContenuClair.TypeMedia.Vocal
        }
        return when {
            piece.taille <= 0 || piece.taille > LimitesMedias.chiffreMax(type) -> ErreurMessagerie.MediaTropGros
            piece.type == TypeMedia.Vocal && piece.dureeMs > LimitesMedias.DUREE_VOCAL_MS + 1_000 -> ErreurMessagerie.MediaTropGros
            (piece.vignette?.size ?: 0) > LimitesMedias.VIGNETTE_MAX -> ErreurMessagerie.MediaTropGros
            piece.cle.size != ChiffreurMedia.TAILLE_CLE || piece.empreinte.size != 32 -> ErreurMessagerie.Incoherent
            else -> null
        }
    }

    /**
     * Une réaction non vide, courte, sans espace ni lettre. Pas de liste fermée d'emojis ; les
     * chiffres restent permis pour les touches numérotées (1️⃣).
     */
    fun validerReaction(emoji: String): ErreurMessagerie? = when {
        emoji.isEmpty() || emoji.length > LONGUEUR_MAX_REACTION -> ErreurMessagerie.ReactionInvalide
        emoji.any { it.isWhitespace() || it.isLetter() } -> ErreurMessagerie.ReactionInvalide
        else -> null
    }

    /**
     * Le message [cite] peut être cité dans [conversation] : il existe, il est de la même
     * conversation, et il n'est supprimé ni pour moi ni pour les deux.
     */
    fun peutCiter(cite: Message?, conversation: IdConversation): Boolean =
        cite != null && cite.conversation == conversation && !cite.masque && !cite.supprimePourTous

    /**
     * Temps pendant lequel l'auteur peut modifier un texte, compté depuis son écriture. Au-delà, le
     * message fait partie de l'histoire de la conversation.
     */
    val DELAI_MODIFICATION: Duration = Duration.ofHours(24)

    /** Marge à la réception, pour une modification faite à la dernière minute et arrivée en retard. */
    private val MARGE_RECEPTION: Duration = Duration.ofMinutes(10)

    /**
     * Pourquoi [moi] ne peut pas modifier [message] à [maintenant], ou nul s'il le peut : seulement
     * mes textes, ni supprimés ni masqués, écrits il y a moins de [DELAI_MODIFICATION].
     */
    fun refusModification(message: Message, moi: IdMembre, maintenant: Instant): ErreurMessagerie? = when {
        message.auteur != moi || !message.sortant -> ErreurMessagerie.PasAuteur
        message.supprimePourTous || message.masque -> ErreurMessagerie.DejaSupprime
        message.contenu !is ContenuMessage.Texte -> ErreurMessagerie.ModificationImpossible
        Duration.between(message.creeLe, maintenant) > DELAI_MODIFICATION -> ErreurMessagerie.ModificationImpossible
        else -> null
    }

    /** Vrai si le menu du message propose « Modifier ». */
    fun peutModifier(message: Message, moi: IdMembre?, maintenant: Instant): Boolean =
        moi != null && refusModification(message, moi, maintenant) == null

    /**
     * Une modification reçue de [auteur], datée [le] par son horloge, s'applique à [message] : son
     * texte, pas supprimé, dans le délai (compté sur l'horloge de l'auteur, celle des deux heures).
     */
    fun modificationRecevable(message: Message, auteur: IdMembre, le: Instant): ErreurMessagerie? = when {
        message.auteur != auteur || message.sortant -> ErreurMessagerie.PasAuteur
        message.contenu !is ContenuMessage.Texte -> ErreurMessagerie.ModificationImpossible
        Duration.between(message.creeLe, le) > DELAI_MODIFICATION + MARGE_RECEPTION -> ErreurMessagerie.ModificationImpossible
        else -> null
    }

    /** Pourquoi [moi] ne peut pas supprimer [message] pour les deux, ou nul s'il le peut. */
    fun refusSuppressionPourTous(message: Message, moi: IdMembre): ErreurMessagerie? = when {
        message.auteur != moi -> ErreurMessagerie.PasAuteur
        message.supprimePourTous -> ErreurMessagerie.DejaSupprime
        else -> null
    }

    /**
     * Statut affiché. Pour plusieurs destinataires, c'est le plus faible : « lu » quand tous ont lu,
     * « reçu » quand tous ont reçu.
     */
    fun statut(message: Message): StatutMessage = when (message.etatEnvoi) {
        EtatEnvoi.EnAttente -> StatutMessage.EnAttente
        EtatEnvoi.Echec -> StatutMessage.Echec
        EtatEnvoi.Envoye -> when {
            message.accuses.isEmpty() -> StatutMessage.Envoye
            message.accuses.all { it.luLe != null } -> StatutMessage.Lu
            message.accuses.all { it.recuLe != null } -> StatutMessage.Recu
            else -> StatutMessage.Envoye
        }
    }

    /**
     * Ajoute un accusé sans jamais faire reculer le statut : la première date reçue est gardée,
     * un « reçu » arrivé après un « lu » ne change rien, et un « lu » vaut aussi « reçu ».
     */
    fun appliquerAccuse(accuse: Accuse, type: TypeAccuse, le: Instant): Accuse = when (type) {
        TypeAccuse.Recu -> accuse.copy(recuLe = accuse.recuLe ?: le)
        TypeAccuse.Lu -> accuse.copy(recuLe = accuse.recuLe ?: le, luLe = accuse.luLe ?: le)
    }

    /** Heure affichée : celle de l'auteur, sauf si son horloge avance (jamais dans le futur). */
    fun heureAffichee(message: Message): Instant = minOf(message.creeLe, message.arriveLe)

    /** Ordre d'affichage : par heure affichée, puis par identifiant pour un ordre stable. */
    val ordreAffichage: Comparator<Message> =
        compareBy<Message> { heureAffichee(it) }.thenBy { it.id.valeur }

    /** Messages visibles d'une conversation, dans l'ordre d'affichage. */
    fun visibles(messages: List<Message>): List<Message> = messages.filterNot { it.masque }.sortedWith(ordreAffichage)

    /** Pose, remplace ([emoji] non nul) ou retire ([emoji] nul) la réaction de [membre]. */
    fun reagir(reactions: List<Reaction>, membre: IdMembre, emoji: String?): List<Reaction> {
        val autres = reactions.filterNot { it.membre == membre }
        return if (emoji == null) autres else autres + Reaction(membre, emoji)
    }

    /**
     * Un message compte dans les non lus : reçu, pas encore affiché, et toujours visible (un
     * message supprimé pour moi ou pour les deux ne laisse rien à lire).
     */
    fun estNonLu(message: Message): Boolean =
        !message.sortant && message.luLe == null && !message.masque && !message.supprimePourTous

    /** Nombre de non lus parmi [messages]. */
    fun compterNonLus(messages: Collection<Message>): Int = messages.count(::estNonLu)

    /** Premier non lu dans l'ordre d'affichage, où poser le repère « nouveaux messages ». */
    fun premierNonLu(messages: List<Message>): Message? = messages.sortedWith(ordreAffichage).firstOrNull(::estNonLu)

    // Recherche dans l'historique (EF-MSG-11) : sur ce téléphone seulement, le serveur ne voit rien.

    /** Nombre de caractères tapés avant de chercher. */
    const val RECHERCHE_MIN = 2

    private val diacritiques = Regex("""\p{Mn}+""")

    /** Texte comparable : minuscules, sans accents. Garde la longueur pour retrouver la position du mot. */
    fun pourRecherche(texte: String): String = buildString(texte.length) {
        texte.forEach { c ->
            val simple = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).replace(diacritiques, "")
            append((simple.firstOrNull() ?: c).lowercase(Locale.FRENCH).firstOrNull() ?: c)
        }
    }

    /**
     * Textes visibles qui contiennent [requete], du plus récent au plus ancien. Sans tenir compte
     * des majuscules ni des accents ; les médias et les messages supprimés sont laissés de côté.
     */
    fun rechercher(messages: List<Message>, requete: String): List<Message> {
        val mots = pourRecherche(requete.trim())
        if (mots.length < RECHERCHE_MIN) return emptyList()
        return messages.filter { m ->
            !m.masque && !m.supprimePourTous && (m.contenu as? ContenuMessage.Texte)?.corps?.let { pourRecherche(it).contains(mots) } == true
        }.sortedWith(ordreAffichage.reversed())
    }

    /** Position de [requete] dans [texte] (début inclus, fin exclue), ou nulle. */
    fun positionTrouvee(texte: String, requete: String): IntRange? {
        val mots = pourRecherche(requete.trim())
        if (mots.isEmpty()) return null
        val debut = pourRecherche(texte).indexOf(mots)
        return if (debut < 0) null else debut until debut + mots.length
    }
}
