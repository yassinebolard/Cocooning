package fr.agdc.cocooning.core.messagerie.donnees

import fr.agdc.cocooning.core.messagerie.domaine.ContenuMessage
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.core.messagerie.domaine.IdConversation
import fr.agdc.cocooning.core.messagerie.domaine.IdMembre
import fr.agdc.cocooning.core.messagerie.domaine.IdMessage
import fr.agdc.cocooning.core.messagerie.domaine.Message
import fr.agdc.cocooning.core.messagerie.domaine.MessageEntrant
import fr.agdc.cocooning.core.messagerie.domaine.TypeAccuse
import fr.agdc.cocooning.protocole.contenu.Contenu
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import fr.agdc.cocooning.protocole.contenu.ContenuInvalide
import fr.agdc.cocooning.protocole.contenu.FormatContenu
import fr.agdc.cocooning.protocole.media.LimitesMedias
import java.time.Instant
import java.util.UUID

/**
 * Passage entre les messages du téléphone et les octets en clair que `:core:chiffrement`
 * chiffre (format `ContenuClair` de `:core:protocole`, ADR 0003 section 4).
 *
 * Chaque opération sortante (texte, réaction, suppression, accusé, écriture) devient un contenu ;
 * chaque contenu reçu devient un [EvenementRecu] que [appliquer] range dans le dépôt.
 */
object FormatMessages {

    /** Contenu d'un texte écrit sur ce téléphone. */
    fun texte(message: Message): ByteArray {
        val texte = requireNotNull(message.contenu as? ContenuMessage.Texte) { "Pas un texte : ${message.id}" }
        require(message.sortant && !message.supprimePourTous) { "Seul un texte sortant non supprimé s'envoie" }
        return FormatContenu.encoder(
            base(message.id, message.conversation, message.creeLe).copy(
                texte = ContenuClair.Texte(texte.corps),
                reponseA = message.reponseA?.valeur,
            ),
        )
    }

    /** Contenu d'un message sortant, texte ou média. */
    fun sortant(message: Message): ByteArray = when (message.contenu) {
        is ContenuMessage.Media -> media(message)
        else -> texte(message)
    }

    /** Contenu d'un média déjà déposé sur le serveur (EF-MSG-02 à 05). */
    fun media(message: Message): ByteArray {
        val piece = requireNotNull((message.contenu as? ContenuMessage.Media)?.piece) { "Pas un média : ${message.id}" }
        require(message.sortant && !message.supprimePourTous) { "Seul un média sortant non supprimé s'envoie" }
        val idServeur = requireNotNull(piece.idServeur) { "Média pas encore déposé : ${message.id}" }
        return FormatContenu.encoder(
            base(message.id, message.conversation, message.creeLe).copy(
                reponseA = message.reponseA?.valeur,
                pieceJointe = ContenuClair.PieceJointe(
                    type = when (piece.type) {
                        TypeMedia.Image -> ContenuClair.TypeMedia.Image
                        TypeMedia.Gif -> ContenuClair.TypeMedia.Gif
                        TypeMedia.Video -> ContenuClair.TypeMedia.Video
                        TypeMedia.Vocal -> ContenuClair.TypeMedia.Vocal
                    },
                    media = idServeur,
                    cle = piece.cle,
                    empreinte = piece.empreinte,
                    mime = piece.mime,
                    taille = piece.taille,
                    dureeMs = piece.dureeMs,
                    largeur = piece.largeur,
                    hauteur = piece.hauteur,
                    vignette = piece.vignette,
                    onde = piece.onde,
                ),
            ),
        )
    }

    fun reaction(id: IdMessage, conversation: IdConversation, cible: IdMessage, emoji: String?, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(reaction = ContenuClair.Reaction(cible.valeur, emoji)))

    fun suppression(id: IdMessage, conversation: IdConversation, cible: IdMessage, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(suppression = ContenuClair.Suppression(cible.valeur)))

    /** Nouveau texte de [cible], qui remplace l'ancien chez le destinataire sans historique. */
    fun modification(id: IdMessage, conversation: IdConversation, cible: IdMessage, texte: String, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(modification = ContenuClair.Modification(cible.valeur, texte)))

    fun accuse(id: IdMessage, conversation: IdConversation, type: TypeAccuse, cibles: List<IdMessage>, le: Instant): ByteArray {
        require(cibles.isNotEmpty()) { "Accusé sans message" }
        val genre = when (type) {
            TypeAccuse.Recu -> ContenuClair.TypeAccuse.Recu
            TypeAccuse.Lu -> ContenuClair.TypeAccuse.Lu
        }
        return FormatContenu.encoder(base(id, conversation, le).copy(accuse = ContenuClair.Accuse(genre, cibles.map { it.valeur })))
    }

    fun ecriture(id: IdMessage, conversation: IdConversation, enCours: Boolean, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(ecriture = ContenuClair.Ecriture(enCours)))

    /** Le trousseau des clés de couple (ENF-SEC-01), pour l'autre membre. */
    fun clesCouple(id: IdMessage, conversation: IdConversation, cles: List<CleCouple>, le: Instant): ByteArray {
        require(cles.isNotEmpty()) { "Trousseau vide" }
        return FormatContenu.encoder(
            base(id, conversation, le).copy(clesCouple = ContenuClair.ClesCouple(cles.map { ContenuClair.CleCouple(it.id, it.cle) })),
        )
    }

    /** Prénom, sexe, couleur et photo de ce téléphone, pour les autres membres (EF-CPT-05, EF-ONB-05). */
    fun profil(
        id: IdMessage,
        conversation: IdConversation,
        prenom: String,
        sexe: ContenuClair.Sexe,
        le: Instant,
        couleur: String? = null,
        photo: ByteArray? = null,
    ): ByteArray {
        require(prenom.isNotBlank()) { "Prénom vide" }
        require(photo == null || photo.size <= PHOTO_MAX) { "Photo de profil trop lourde" }
        return FormatContenu.encoder(base(id, conversation, le).copy(profil = ContenuClair.Profil(prenom, sexe, couleur, photo)))
    }

    /** Besoins du jour et humeur, ou leur retrait si [humeur] est effacée (EF-NTF-08 à 11). */
    fun humeur(id: IdMessage, conversation: IdConversation, humeur: ContenuClair.Humeur, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(humeur = humeur))

    /** Résumé filtré du cycle (EF-CYC-12), ou son effacement si [resume] est coupé. */
    fun resumeCycle(id: IdMessage, conversation: IdConversation, resume: ContenuClair.ResumeCycle, le: Instant): ByteArray =
        FormatContenu.encoder(base(id, conversation, le).copy(resumeCycle = resume))

    /** Un temps d'une alerte S.O.S (EF-SOS-03 à 10) : début, position, accusé ou fin. */
    fun sos(id: IdMessage, conversation: IdConversation, sos: ContenuClair.Sos, le: Instant): ByteArray {
        require(sos.alerte.isNotBlank()) { "Alerte sans identifiant" }
        return FormatContenu.encoder(base(id, conversation, le).copy(sos = sos))
    }

    /**
     * Lit un contenu déchiffré venu de l'appareil de [auteur] (connu par la session Signal, jamais
     * par le contenu lui-même). Un contenu illisible ou d'un type inconnu devient [EvenementRecu.Ignore].
     */
    fun lire(octets: ByteArray, auteur: IdMembre): EvenementRecu {
        val contenu = try {
            FormatContenu.decoder(octets)
        } catch (e: ContenuInvalide) {
            return EvenementRecu.Ignore(e.message.orEmpty())
        }
        val clair = contenu.clair
        val conversation = IdConversation(clair.conversation)
        val le = Instant.ofEpochMilli(clair.creeLe)
        return when (contenu) {
            is Contenu.Texte -> EvenementRecu.NouveauMessage(
                MessageEntrant(IdMessage(clair.id), conversation, auteur, contenu.corps, clair.reponseA?.let(::IdMessage), le),
            )
            is Contenu.PieceJointe -> {
                val p = contenu.piece
                if (p.media.isBlank() || p.media.length > ALERTE_MAX || p.mime.length > MIME_MAX || !p.mime.contains('/')) {
                    return EvenementRecu.Ignore("Pièce jointe mal formée")
                }
                val piece = PieceJointe(
                    type = when (p.type) {
                        ContenuClair.TypeMedia.Image -> TypeMedia.Image
                        ContenuClair.TypeMedia.Gif -> TypeMedia.Gif
                        ContenuClair.TypeMedia.Video -> TypeMedia.Video
                        ContenuClair.TypeMedia.Vocal -> TypeMedia.Vocal
                    },
                    mime = p.mime,
                    taille = p.taille,
                    cle = p.cle,
                    empreinte = p.empreinte,
                    // Nom local choisi ici : jamais un chemin venu de l'expéditeur.
                    fichier = UUID.randomUUID().toString(),
                    etat = EtatPieceJointe.ATelecharger,
                    idServeur = p.media,
                    dureeMs = p.dureeMs.coerceAtLeast(0),
                    largeur = p.largeur.coerceAtLeast(0),
                    hauteur = p.hauteur.coerceAtLeast(0),
                    vignette = p.vignette?.takeIf { it.size <= LimitesMedias.VIGNETTE_MAX },
                    onde = p.onde?.takeIf { it.size <= LimitesMedias.ONDE_MAX },
                )
                EvenementRecu.NouveauMessage(
                    MessageEntrant(IdMessage(clair.id), conversation, auteur, "", clair.reponseA?.let(::IdMessage), le, piece),
                )
            }
            is Contenu.Reaction -> EvenementRecu.Reaction(IdMessage(contenu.cible), auteur, contenu.emoji)
            is Contenu.Suppression -> EvenementRecu.Suppression(IdMessage(contenu.cible), auteur)
            is Contenu.Modification -> EvenementRecu.Modification(IdMessage(contenu.cible), auteur, contenu.corps, le)
            is Contenu.Accuse -> EvenementRecu.Accuse(
                cibles = contenu.cibles.map(::IdMessage),
                membre = auteur,
                type = when (contenu.type) {
                    ContenuClair.TypeAccuse.Recu -> TypeAccuse.Recu
                    ContenuClair.TypeAccuse.Lu -> TypeAccuse.Lu
                },
                le = le,
            )
            is Contenu.Ecriture -> EvenementRecu.Ecriture(conversation, auteur, contenu.enCours)
            is Contenu.ClesCouple -> EvenementRecu.ClesCouple(contenu.cles.map { CleCouple(it.id, it.cle) }, auteur)
            is Contenu.Profil -> EvenementRecu.Profil(
                auteur = auteur,
                prenom = contenu.prenom.trim().take(PRENOM_MAX),
                sexe = contenu.sexe,
                couleur = contenu.couleur?.take(COULEUR_MAX),
                // Seulement un JPEG de taille raisonnable : le reste est ignoré, pas affiché.
                photo = contenu.photo?.takeIf { estUnJpeg(it) && it.size <= PHOTO_MAX },
            )
            is Contenu.Humeur -> EvenementRecu.Humeur(
                auteur = auteur,
                puces = contenu.humeur.puces,
                texte = contenu.humeur.texte?.take(TEXTE_HUMEUR_MAX),
                efface = contenu.humeur.efface,
                le = le,
            )
            is Contenu.ResumeCycle -> EvenementRecu.ResumeCycle(auteur, contenu.resume, le)
            is Contenu.Sos ->
                if (contenu.sos.alerte.isBlank() || contenu.sos.alerte.length > ALERTE_MAX) {
                    EvenementRecu.Ignore("Alerte S.O.S sans identifiant valable")
                } else {
                    EvenementRecu.Sos(auteur, contenu.sos, le)
                }
            is Contenu.Inconnu -> EvenementRecu.Ignore("Type de contenu inconnu (version ${clair.version})")
        }
    }

    private fun base(id: IdMessage, conversation: IdConversation, le: Instant) =
        ContenuClair(id = id.valeur, conversation = conversation.valeur, creeLe = le.toEpochMilli())

    /** Bornes appliquées à la réception : un expéditeur ne peut pas remplir l'écran de l'autre. */
    const val PRENOM_MAX = 30
    const val COULEUR_MAX = 24

    /** Photo de profil : 512 px en JPEG (section 10), bien en dessous de l'enveloppe de 256 Kio du serveur. */
    const val PHOTO_MAX = 200 * 1024

    private fun estUnJpeg(octets: ByteArray) =
        octets.size > 3 && octets[0] == 0xFF.toByte() && octets[1] == 0xD8.toByte() && octets[2] == 0xFF.toByte()
    const val TEXTE_HUMEUR_MAX = 120
    const val ALERTE_MAX = 64
    const val MIME_MAX = 64
}

/** Ce qu'un contenu reçu demande de faire. */
sealed interface EvenementRecu {
    data class NouveauMessage(val message: MessageEntrant) : EvenementRecu
    data class Reaction(val cible: IdMessage, val membre: IdMembre, val emoji: String?) : EvenementRecu
    data class Suppression(val cible: IdMessage, val auteur: IdMembre) : EvenementRecu

    /** Nouveau texte d'un message de [auteur], daté [le] par son horloge. */
    data class Modification(val cible: IdMessage, val auteur: IdMembre, val texte: String, val le: Instant) : EvenementRecu
    data class Accuse(val cibles: List<IdMessage>, val membre: IdMembre, val type: TypeAccuse, val le: Instant) : EvenementRecu

    /** Éphémère : jamais stocké, l'écran l'affiche quelques secondes. */
    data class Ecriture(val conversation: IdConversation, val membre: IdMembre, val enCours: Boolean) : EvenementRecu

    /** Clés de couple reçues : pour les notes, pas pour la conversation (rien n'est rangé ici). */
    class ClesCouple(val cles: List<CleCouple>, val auteur: IdMembre) : EvenementRecu

    /** Profil d'un membre (EF-ONB-05) : rangé par l'appli, pas dans la conversation. */
    data class Profil(
        val auteur: IdMembre,
        val prenom: String,
        val sexe: ContenuClair.Sexe,
        val couleur: String? = null,
        val photo: ByteArray? = null,
    ) : EvenementRecu

    /** Besoins du jour et humeur d'un membre (EF-NTF-08) : rangés par l'appli, pas dans la conversation. */
    data class Humeur(
        val auteur: IdMembre,
        val puces: List<String>,
        val texte: String?,
        val efface: Boolean,
        val le: Instant,
    ) : EvenementRecu

    /** Résumé du cycle d'une partenaire (EF-CYC-12) : rangé par l'appli, pas dans la conversation. */
    data class ResumeCycle(val auteur: IdMembre, val resume: ContenuClair.ResumeCycle, val le: Instant) : EvenementRecu

    /** Alerte S.O.S d'un membre, ou accusé de la sienne (EF-SOS) : rangée par l'appli, pas dans la conversation. */
    data class Sos(val auteur: IdMembre, val sos: ContenuClair.Sos, val le: Instant) : EvenementRecu

    data class Ignore(val raison: String) : EvenementRecu
}

/** Une clé de couple AES-256 et son identifiant (ENF-SEC-01). */
class CleCouple(val id: String, val cle: ByteArray) {
    override fun equals(other: Any?) = other is CleCouple && other.id == id && other.cle.contentEquals(cle)
    override fun hashCode() = 31 * id.hashCode() + cle.contentHashCode()
}

/** Range un événement reçu dans le dépôt. Renvoie un résultat par message touché. */
suspend fun MessagerieRepository.appliquer(evenement: EvenementRecu): List<ResultatMessagerie> = when (evenement) {
    is EvenementRecu.NouveauMessage -> listOf(recevoir(evenement.message))
    is EvenementRecu.Reaction -> listOf(recevoirReaction(evenement.cible, evenement.membre, evenement.emoji))
    is EvenementRecu.Suppression -> listOf(recevoirSuppression(evenement.cible, evenement.auteur))
    is EvenementRecu.Modification -> listOf(recevoirModification(evenement.cible, evenement.auteur, evenement.texte, evenement.le))
    is EvenementRecu.Accuse -> evenement.cibles.map { appliquerAccuse(it, evenement.membre, evenement.type, evenement.le) }
    is EvenementRecu.Ecriture, is EvenementRecu.Ignore, is EvenementRecu.ClesCouple,
    is EvenementRecu.Profil, is EvenementRecu.Humeur, is EvenementRecu.ResumeCycle, is EvenementRecu.Sos,
    -> emptyList()
}
