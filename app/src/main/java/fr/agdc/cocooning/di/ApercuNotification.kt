package fr.agdc.cocooning.di

import fr.agdc.cocooning.core.messagerie.donnees.MessagerieRepository
import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.profil.CouleurProfil
import fr.agdc.cocooning.core.profil.EtatProfils
import fr.agdc.cocooning.core.profil.PhotosProfils
import fr.agdc.cocooning.core.synchro.ApercuMessages
import fr.agdc.cocooning.core.synchro.LigneApercu
import fr.agdc.cocooning.core.reseau.ReactionRecue
import kotlinx.coroutines.flow.first

/**
 * Aperçu des messages non lus pour la notification : prénom, photo ou couleur de l'auteur, et
 * ses derniers messages en clair (téléphone déverrouillé seulement, voir NotificationsSynchro).
 */
object ApercuNotification {
    /** Pas plus de lignes que ce qu'Android montre dans une conversation repliée. */
    private const val LIGNES_MAX = 6
    private const val LONGUEUR_MAX = 300

    suspend fun construire(
        depot: MessagerieRepository,
        conversation: IdConversation,
        profils: EtatProfils,
        photos: PhotosProfils,
    ): ApercuMessages? {
        val nonLus = depot.conversation(conversation).first()
            .filter { !it.sortant && it.luLe == null && !it.supprimePourTous && !it.masque && it.contenu != null }
            .takeLast(LIGNES_MAX)
        val auteur = nonLus.lastOrNull()?.auteur?.valeur ?: return null
        val profil = profils.autres[auteur] ?: return null
        return ApercuMessages(
            membre = auteur,
            prenom = profil.prenom,
            couleur = (profil.couleurProfil ?: CouleurProfil.Lavande).argb.toInt(),
            photo = if (profil.photo != null) photos.lire(auteur) else null,
            messages = nonLus.map { LigneApercu(texte(it), it.creeLe.toEpochMilli()) },
        )
    }

    /** Qui a réagi, et une ligne : mon message qu'il a touché. Nul pour un membre encore inconnu. */
    suspend fun reaction(reaction: ReactionRecue, profils: EtatProfils, photos: PhotosProfils): ApercuMessages? {
        val membre = reaction.membre.valeur
        val profil = profils.autres[membre] ?: return null
        return ApercuMessages(
            membre = membre,
            prenom = profil.prenom,
            couleur = (profil.couleurProfil ?: CouleurProfil.Lavande).argb.toInt(),
            photo = if (profil.photo != null) photos.lire(membre) else null,
            messages = listOf(LigneApercu(texte(reaction.message).take(LONGUEUR_EXTRAIT), reaction.message.creeLe.toEpochMilli())),
        )
    }

    /** Le début du message touché, assez pour le reconnaître. */
    private const val LONGUEUR_EXTRAIT = 80

    internal fun texte(message: Message): String = when (val contenu = message.contenu) {
        is ContenuMessage.Texte -> contenu.corps.take(LONGUEUR_MAX)
        is ContenuMessage.Media -> when (contenu.piece.type) {
            TypeMedia.Image -> "Photo"
            TypeMedia.Gif -> "GIF"
            TypeMedia.Video -> "Vidéo"
            TypeMedia.Vocal -> "Note vocale"
        }
        null -> ""
    }
}
