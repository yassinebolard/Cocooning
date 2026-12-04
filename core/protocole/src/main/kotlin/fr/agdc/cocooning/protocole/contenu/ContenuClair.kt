package fr.agdc.cocooning.protocole.contenu

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber

/*
 * Contenu en clair d'un message, avant le chiffrement Signal (ADR 0003, section 4) : c'est ce
 * que :core:messagerie produit et que :core:chiffrement chiffre, octet pour octet.
 *
 * Protocol Buffers : compact, et extensible. Un champ ajouté plus tard avec un nouveau numéro est
 * ignoré par une ancienne version de l'appli, qui voit alors un contenu inconnu au lieu de planter.
 * Ne jamais réutiliser ni renuméroter un numéro de champ.
 *
 * L'auteur n'est pas dans le contenu : c'est l'appareil dont la session Signal a déchiffré le
 * message, ce qu'un expéditeur ne peut pas falsifier.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ContenuClair(
    @ProtoNumber(1) val version: Int = VERSION,
    /** Identifiant du message (UUID créé par l'auteur), même pour un accusé ou une réaction. */
    @ProtoNumber(2) val id: String,
    @ProtoNumber(3) val conversation: String,
    /** Heure de l'auteur, en millisecondes depuis 1970 (UTC). */
    @ProtoNumber(4) val creeLe: Long,
    /** Message cité (EF-MSG-08), pour un texte. */
    @ProtoNumber(5) val reponseA: String? = null,
    // Un seul des champs suivants est rempli.
    @ProtoNumber(10) val texte: Texte? = null,
    @ProtoNumber(11) val reaction: Reaction? = null,
    @ProtoNumber(12) val suppression: Suppression? = null,
    @ProtoNumber(13) val accuse: Accuse? = null,
    @ProtoNumber(14) val ecriture: Ecriture? = null,
    /** Photo, GIF, vidéo ou note vocale (EF-MSG-02 à 05), chiffrée à part (ENF-SEC-03). */
    @ProtoNumber(15) val pieceJointe: PieceJointe? = null,
    /** Nouveau texte d'un message de l'auteur, qui remplace l'ancien sans historique. */
    @ProtoNumber(16) val modification: Modification? = null,
    // 17 à 19 : libres.
    /** Clés de couple des données partagées (ENF-SEC-01), envoyées à l'autre membre par Signal. */
    @ProtoNumber(20) val clesCouple: ClesCouple? = null,
    /** Prénom et sexe de l'expéditeur (EF-ONB-05) : le serveur ne les connaît pas. */
    @ProtoNumber(21) val profil: Profil? = null,
    /** Besoins du jour et humeur de l'expéditeur (EF-NTF-08 à 11). */
    @ProtoNumber(22) val humeur: Humeur? = null,
    /** Résumé filtré du cycle de l'expéditrice (EF-CYC-12), jamais ses données brutes. */
    @ProtoNumber(23) val resumeCycle: ResumeCycle? = null,
    /** Alerte S.O.S : déclenchement, position, accusés et fin (EF-SOS-03 à 10). */
    @ProtoNumber(24) val sos: Sos? = null,
) {
    /**
     * Un temps d'une alerte S.O.S. Tous les messages d'une même alerte portent son [alerte]
     * (UUID créé par l'émetteur) : le récepteur range chacun dans la bonne alerte et ignore les
     * doublons.
     *
     * @param declencheeLe heure du déclenchement chez l'émetteur (ms depuis 1970, UTC), répétée
     *   dans chaque message : un récepteur qui a manqué le début sait depuis quand l'alerte dure.
     * @param test alerte d'essai (EF-SOS-10), marquée « TEST » partout.
     * @param batterie niveau de batterie de l'émetteur, en pourcentage.
     * @param temoinCode témoin Argon2id du code d'annulation de l'émetteur (cahier 6.8), figé au
     *   déclenchement : le téléphone du partenaire vérifie le code saisi sans le connaître. Nul si
     *   l'émetteur n'a pas créé de code.
     * @param arretDemande l'émetteur a touché « Arrêter » sur son téléphone : son écran s'est fermé
     *   mais l'alerte continue en silence (cahier 6.8). Le partenaire le voit.
     * @param finProgrammeeLe heure de fin programmée par la phrase de sauvegarde de l'émetteur
     *   (cahier 6.8), 0 sinon. Le partenaire peut la refuser avec [TypeSos.Maintenue].
     * @param sansRepli l'émetteur a choisi qu'elle ne s'éteigne jamais seule au bout de 72 h.
     */
    @Serializable
    data class Sos(
        @ProtoNumber(1) val alerte: String,
        @ProtoNumber(2) val type: TypeSos,
        @ProtoNumber(3) val test: Boolean = false,
        @ProtoNumber(4) val declencheeLe: Long = 0,
        @ProtoNumber(5) val position: PositionSos? = null,
        @ProtoNumber(6) val batterie: Int? = null,
        @ProtoNumber(7) val temoinCode: String? = null,
        @ProtoNumber(8) val arretDemande: Boolean = false,
        @ProtoNumber(9) val finProgrammeeLe: Long = 0,
        @ProtoNumber(10) val sansRepli: Boolean = false,
    )

    @Serializable
    enum class TypeSos {
        /** L'émetteur déclenche l'alerte (EF-SOS-03). */
        @ProtoNumber(0) Debut,

        /** Nouvelle position de l'émetteur, toutes les 10 s (EF-SOS-04). */
        @ProtoNumber(1) Position,

        /** Accusé du récepteur : l'alerte est arrivée et sonne (EF-SOS-07). */
        @ProtoNumber(2) Recue,

        /** Accusé du récepteur : « J'ai vu » touché (EF-SOS-07). */
        @ProtoNumber(3) Vue,

        /**
         * L'alerte est finie (EF-SOS-09) : close par le partenaire avec le code d'annulation, fin
         * programmée par la phrase de sauvegarde, repli automatique, ou arrêt d'une alerte d'essai.
         */
        @ProtoNumber(4) Fin,

        /** Du partenaire à l'émetteur : le code d'annulation a été saisi et vérifié, l'alerte est close (cahier 6.8). */
        @ProtoNumber(5) Close,

        /** Du partenaire à l'émetteur : il refuse la fin programmée par la phrase de sauvegarde (cahier 6.8). */
        @ProtoNumber(6) Maintenue,
    }

    /**
     * Un point GPS de l'émetteur (cahier, section 6.3).
     *
     * @param precision rayon de précision en mètres.
     * @param mesureeLe heure de la mesure (ms depuis 1970, UTC).
     * @param vitesse en mètres par seconde, si le capteur la donne.
     */
    @Serializable
    data class PositionSos(
        @ProtoNumber(1) val latitude: Double,
        @ProtoNumber(2) val longitude: Double,
        @ProtoNumber(3) val precision: Float,
        @ProtoNumber(4) val mesureeLe: Long,
        @ProtoNumber(5) val vitesse: Float? = null,
    )

    /**
     * Ce que madame partage aujourd'hui de son cycle, déjà filtré sur son téléphone. Dates en jours
     * depuis 1970. Un contenu [coupe] efface le résumé chez le destinataire.
     */
    @Serializable
    data class ResumeCycle(
        @ProtoNumber(1) val phase: PhaseCycle? = null,
        @ProtoNumber(2) val conseil: Boolean = false,
        @ProtoNumber(3) val reglesDu: Long? = null,
        @ProtoNumber(4) val reglesAu: Long? = null,
        @ProtoNumber(5) val reglesImminentes: Boolean = false,
        @ProtoNumber(6) val coupe: Boolean = false,
        /** Projet bébé (EF-CYC-15) : fenêtre fertile et jours favorables, si madame les partage. */
        @ProtoNumber(7) val fertileDu: Long? = null,
        @ProtoNumber(8) val fertileAu: Long? = null,
        @ProtoNumber(9) val favorableDu: Long? = null,
        @ProtoNumber(10) val favorableAu: Long? = null,
        /**
         * Prochaines règles prévues jour par jour, pour l'agenda de monsieur (EF-CAL-06), si madame
         * l'accepte à part. Vide dans un résumé d'une version plus ancienne.
         */
        @ProtoNumber(11) val reglesPrevues: List<PeriodeRegles> = emptyList(),
    )

    /** Une période de règles prévue, du premier au dernier jour compris, en jours depuis 1970. */
    @Serializable
    data class PeriodeRegles(
        @ProtoNumber(1) val du: Long,
        @ProtoNumber(2) val au: Long,
    )

    @Serializable
    enum class PhaseCycle {
        @ProtoNumber(0) Menstruelle,
        @ProtoNumber(1) Folliculaire,
        @ProtoNumber(2) Ovulatoire,
        @ProtoNumber(3) Luteale,
    }

    @Serializable
    /**
     * Profil d'un membre (EF-CPT-05, EF-ONB-05).
     *
     * @param couleur code stable de la couleur choisie (« lavande »…), nul si aucune.
     * @param photo photo de profil en JPEG (512 px, 200 Ko au plus), nulle si aucune.
     */
    data class Profil(
        @ProtoNumber(1) val prenom: String,
        @ProtoNumber(2) val sexe: Sexe,
        @ProtoNumber(3) val couleur: String? = null,
        @ProtoNumber(4) val photo: ByteArray? = null,
    ) {
        override fun equals(other: Any?): Boolean = other is Profil && prenom == other.prenom && sexe == other.sexe &&
            couleur == other.couleur && photo.contentEquals(other.photo)

        override fun hashCode(): Int = listOf(prenom, sexe, couleur, photo?.contentHashCode()).hashCode()
    }

    @Serializable
    enum class Sexe {
        @ProtoNumber(0) Femme,
        @ProtoNumber(1) Homme,
    }

    /**
     * L'envoi actif de l'expéditeur, qui remplace le précédent (EF-NTF-11).
     *
     * @param puces codes stables des besoins et humeurs choisis (« calme », « fatigue »…) : chaque
     *   téléphone écrit le libellé lui-même, accordé au sexe de l'expéditeur (EF-NTF-09).
     * @param efface vrai quand l'expéditeur retire son envoi.
     */
    @Serializable
    data class Humeur(
        @ProtoNumber(1) val puces: List<String> = emptyList(),
        @ProtoNumber(2) val texte: String? = null,
        @ProtoNumber(3) val efface: Boolean = false,
    )

    @Serializable
    data class Texte(@ProtoNumber(1) val corps: String)

    /**
     * Un média chiffré par `ChiffreurMedia`, rangé sur le serveur sous [media].
     *
     * @param cle clé AES-256 du blob, 32 octets : seul ce message chiffré la porte.
     * @param empreinte SHA-256 du blob chiffré, vérifiée après le téléchargement.
     * @param taille taille du blob chiffré, en octets.
     * @param dureeMs durée d'une vidéo ou d'une note vocale.
     * @param vignette aperçu JPEG de 8 Ko au plus, affiché avant la fin du téléchargement.
     * @param onde forme d'onde d'une note vocale : un volume de 0 à 255 par octet, 128 au plus.
     */
    @Serializable
    class PieceJointe(
        @ProtoNumber(1) val type: TypeMedia,
        @ProtoNumber(2) val media: String,
        @ProtoNumber(3) val cle: ByteArray,
        @ProtoNumber(4) val empreinte: ByteArray,
        @ProtoNumber(5) val mime: String,
        @ProtoNumber(6) val taille: Long,
        @ProtoNumber(7) val dureeMs: Long = 0,
        @ProtoNumber(8) val largeur: Int = 0,
        @ProtoNumber(9) val hauteur: Int = 0,
        @ProtoNumber(10) val vignette: ByteArray? = null,
        @ProtoNumber(11) val onde: ByteArray? = null,
    )

    @Serializable
    enum class TypeMedia {
        @ProtoNumber(0) Image,
        @ProtoNumber(1) Gif,
        @ProtoNumber(2) Video,
        @ProtoNumber(3) Vocal,
    }

    /** @param emoji nul pour retirer sa réaction. */
    @Serializable
    data class Reaction(@ProtoNumber(1) val cible: String, @ProtoNumber(2) val emoji: String? = null)

    /**
     * Modification d'un texte de l'auteur : [corps] remplace le texte de [cible]. Le destinataire
     * ne garde pas l'ancien texte, il affiche seulement « Modifié ».
     */
    @Serializable
    data class Modification(@ProtoNumber(1) val cible: String, @ProtoNumber(2) val corps: String)

    /** Suppression pour tous d'un message de l'auteur (EF-MSG-09). */
    @Serializable
    data class Suppression(@ProtoNumber(1) val cible: String)

    /** Accusé de réception ou de lecture de plusieurs messages d'un coup (EF-MSG-07). */
    @Serializable
    data class Accuse(@ProtoNumber(1) val type: TypeAccuse, @ProtoNumber(2) val cibles: List<String>)

    @Serializable
    enum class TypeAccuse {
        @ProtoNumber(0) Recu,
        @ProtoNumber(1) Lu,
    }

    /** « En train d'écrire » : éphémère, envoyé par la WebSocket seulement. */
    @Serializable
    data class Ecriture(@ProtoNumber(1) val enCours: Boolean)

    /**
     * Le trousseau des clés de couple connues de l'expéditeur (AES-256, 32 octets chacune). Le
     * destinataire ajoute celles qu'il ne connaît pas ; la plus petite [CleCouple.id] chiffre.
     */
    @Serializable
    class ClesCouple(@ProtoNumber(1) val cles: List<CleCouple>)

    @Serializable
    class CleCouple(@ProtoNumber(1) val id: String, @ProtoNumber(2) val cle: ByteArray)

    companion object {
        const val VERSION = 1
    }
}

/** Ce qu'un contenu décodé représente. */
sealed interface Contenu {
    val clair: ContenuClair

    data class Texte(override val clair: ContenuClair, val corps: String) : Contenu
    class PieceJointe(override val clair: ContenuClair, val piece: ContenuClair.PieceJointe) : Contenu
    data class Reaction(override val clair: ContenuClair, val cible: String, val emoji: String?) : Contenu
    data class Suppression(override val clair: ContenuClair, val cible: String) : Contenu
    data class Modification(override val clair: ContenuClair, val cible: String, val corps: String) : Contenu
    data class Accuse(override val clair: ContenuClair, val type: ContenuClair.TypeAccuse, val cibles: List<String>) : Contenu
    data class Ecriture(override val clair: ContenuClair, val enCours: Boolean) : Contenu
    data class ClesCouple(override val clair: ContenuClair, val cles: List<ContenuClair.CleCouple>) : Contenu
    data class Profil(
        override val clair: ContenuClair,
        val prenom: String,
        val sexe: ContenuClair.Sexe,
        val couleur: String? = null,
        val photo: ByteArray? = null,
    ) : Contenu
    data class Humeur(override val clair: ContenuClair, val humeur: ContenuClair.Humeur) : Contenu
    data class ResumeCycle(override val clair: ContenuClair, val resume: ContenuClair.ResumeCycle) : Contenu
    data class Sos(override val clair: ContenuClair, val sos: ContenuClair.Sos) : Contenu

    /** Type venu d'une version plus récente de l'appli : à ignorer, sans erreur. */
    data class Inconnu(override val clair: ContenuClair) : Contenu
}

@OptIn(ExperimentalSerializationApi::class)
object FormatContenu {
    private val protobuf = ProtoBuf

    fun encoder(contenu: ContenuClair): ByteArray {
        require(contenu.remplis() == 1) { "Un contenu porte exactement un type : ${contenu.remplis()} trouvés" }
        return protobuf.encodeToByteArray(contenu)
    }

    /**
     * Décode un contenu déchiffré. Lève [ContenuInvalide] si les octets ne sont pas un contenu,
     * s'il en porte plusieurs à la fois, ou s'il manque l'identifiant ou la conversation.
     */
    fun decoder(octets: ByteArray): Contenu {
        val clair = try {
            protobuf.decodeFromByteArray<ContenuClair>(octets)
        } catch (e: SerializationException) {
            throw ContenuInvalide("Contenu illisible", e)
        } catch (e: IllegalArgumentException) {
            throw ContenuInvalide("Contenu illisible", e)
        }
        if (clair.id.isBlank() || clair.conversation.isBlank()) throw ContenuInvalide("Identifiant ou conversation vide")
        return when {
            clair.remplis() > 1 -> throw ContenuInvalide("Plusieurs types dans un même contenu")
            clair.texte != null -> Contenu.Texte(clair, clair.texte.corps)
            clair.pieceJointe != null -> Contenu.PieceJointe(clair, clair.pieceJointe)
            clair.reaction != null -> Contenu.Reaction(clair, clair.reaction.cible, clair.reaction.emoji)
            clair.suppression != null -> Contenu.Suppression(clair, clair.suppression.cible)
            clair.modification != null -> Contenu.Modification(clair, clair.modification.cible, clair.modification.corps)
            clair.accuse != null -> Contenu.Accuse(clair, clair.accuse.type, clair.accuse.cibles)
            clair.ecriture != null -> Contenu.Ecriture(clair, clair.ecriture.enCours)
            clair.clesCouple != null -> Contenu.ClesCouple(clair, clair.clesCouple.cles)
            clair.profil != null -> Contenu.Profil(clair, clair.profil.prenom, clair.profil.sexe, clair.profil.couleur, clair.profil.photo)
            clair.humeur != null -> Contenu.Humeur(clair, clair.humeur)
            clair.resumeCycle != null -> Contenu.ResumeCycle(clair, clair.resumeCycle)
            clair.sos != null -> Contenu.Sos(clair, clair.sos)
            else -> Contenu.Inconnu(clair)
        }
    }

    private fun ContenuClair.remplis() =
        listOfNotNull(texte, pieceJointe, reaction, suppression, modification, accuse, ecriture, clesCouple, profil, humeur, resumeCycle, sos).size
}

class ContenuInvalide(message: String, cause: Throwable? = null) : Exception(message, cause)
