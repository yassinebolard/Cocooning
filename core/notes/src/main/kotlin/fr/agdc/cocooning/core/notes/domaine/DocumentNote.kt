package fr.agdc.cocooning.core.notes.domaine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Format 2 des notes (refonte « façon Samsung Notes », ADR 0006) : une note est une suite de
 * blocs ordonnés (paragraphe mis en forme, case, image, dessin, vocal), rangée dans un dossier,
 * avec une corbeille. Chaque champ garde sa dernière écriture, bloc par bloc : deux
 * modifications faites hors ligne sur des blocs différents se gardent toutes les deux, et les
 * deux téléphones finissent toujours pareil (EF-NOT-06).
 *
 * Le format est complet dès le lot 1 (pièces jointes, transcription...) même si les écrans ne
 * s'en servent qu'aux lots suivants : un téléphone qui ignorerait un champ le perdrait en
 * renvoyant la note.
 */

/**
 * Le moment d'une écriture : heure de l'auteur en millisecondes, puis l'auteur pour départager
 * deux écritures de la même milliseconde. L'ordre est total : les deux téléphones choisissent
 * toujours le même gagnant (EF-NOT-06).
 */
@Serializable
data class Estampille(val temps: Long, val auteur: String) : Comparable<Estampille> {
    override fun compareTo(other: Estampille): Int =
        compareValuesBy(this, other, Estampille::temps, Estampille::auteur)
}

/** Un champ qui garde sa dernière écriture : à la fusion, la plus récente gagne. */
@Serializable
data class Registre<T>(val valeur: T, val le: Estampille) {
    fun ecrire(nouvelle: T, quand: Estampille): Registre<T> = if (nouvelle == valeur) this else Registre(nouvelle, quand)

    fun fusionner(autre: Registre<T>): Registre<T> = when {
        autre.le > le -> autre
        autre.le < le -> this
        // Même estampille, valeurs différentes : n'arrive pas en pratique, mais les deux
        // téléphones doivent tout de même choisir la même.
        else -> if (autre.valeur.toString() > valeur.toString()) autre else this
    }
}

/** Fusion de deux registres facultatifs : celui qui manque d'un côté est pris de l'autre. */
internal fun <T> Registre<T>?.fusionnerAvec(autre: Registre<T>?): Registre<T>? = when {
    this == null -> autre
    autre == null -> this
    else -> fusionner(autre)
}

/**
 * Une mise en forme sur les caractères [debut] (inclus) à [fin] (exclu). [genre] vaut l'une des
 * constantes de [GenreStyle] ; [valeur] précise la taille ou la couleur. Un genre inconnu (version
 * plus récente en face) est gardé tel quel et simplement pas affiché.
 */
@Serializable
data class Style(val debut: Int, val fin: Int, val genre: String, val valeur: String? = null)

object GenreStyle {
    const val GRAS = "gras"
    const val ITALIQUE = "italique"
    const val SOULIGNE = "souligne"
    const val BARRE = "barre"
    const val SURLIGNE = "surligne"
    const val TAILLE = "taille"
    const val COULEUR = "couleur"
}

/** Du texte et ses mises en forme. */
@Serializable
data class TexteRiche(val texte: String = "", val styles: List<Style> = emptyList()) {
    /** Le même texte remplacé par [nouveau] : les styles qui dépassent sont recoupés. */
    fun avecTexte(nouveau: String): TexteRiche = if (nouveau == texte) {
        this
    } else {
        TexteRiche(
            nouveau,
            styles.mapNotNull { s -> s.copy(fin = minOf(s.fin, nouveau.length)).takeIf { it.debut < it.fin } },
        )
    }
}

/**
 * Un fichier chiffré attaché à un bloc (image, dessin, vocal), rangé sur le serveur sous [media]
 * et chiffré par sa propre [cle] AES-256 (Base64). La clé ne voyage que dans la note, elle-même
 * chiffrée par la clé de couple. [empreinte] : SHA-256 du blob chiffré, en hexadécimal, vérifiée au téléchargement.
 */
@Serializable
data class PieceJointe(
    val media: String,
    val cle: String,
    val empreinte: String,
    val type: String,
    val taille: Long,
    val largeur: Int? = null,
    val hauteur: Int? = null,
    val dureeMs: Long? = null,
    val vignette: PieceJointe? = null,
)

object TypeBloc {
    const val PARAGRAPHE = "paragraphe"
    const val CASE = "case"
    const val IMAGE = "image"
    const val DESSIN = "dessin"
    const val VOCAL = "vocal"
}

object FormeParagraphe {
    const val NORMAL = "normal"
    const val TITRE1 = "titre1"
    const val TITRE2 = "titre2"
    const val PUCE = "puce"
    const val NUMERO = "numero"
}

/**
 * Un bloc d'une note. Son [type] est fixé à la création ; les autres champs se fusionnent un par
 * un, et seuls ceux utiles à son type sont remplis. [position] est un nombre entre ceux de ses
 * voisins, pour insérer sans renuméroter. Un bloc supprimé reste, marqué [supprime], pour que la
 * suppression gagne aussi sur l'autre téléphone.
 */
@Serializable
data class Bloc(
    val id: String,
    val type: String,
    val position: Registre<Double>,
    val supprime: Registre<Boolean>,
    /** Paragraphe et case. */
    val texte: Registre<TexteRiche>? = null,
    /** Paragraphe : une constante de [FormeParagraphe]. */
    val forme: Registre<String>? = null,
    /** Case. */
    val cochee: Registre<Boolean>? = null,
    /** Image, dessin, vocal : la pièce change en entier (nouvel identifiant de média), jamais en partie. */
    val piece: Registre<PieceJointe?>? = null,
    /** Vocal : texte transcrit sur le téléphone. */
    val transcription: Registre<String>? = null,
) {
    fun fusionner(autre: Bloc): Bloc = copy(
        // Le type ne change jamais ; s'ils différaient quand même, les deux côtés gardent le même.
        type = minOf(type, autre.type),
        position = position.fusionner(autre.position),
        supprime = supprime.fusionner(autre.supprime),
        texte = texte.fusionnerAvec(autre.texte),
        forme = forme.fusionnerAvec(autre.forme),
        cochee = cochee.fusionnerAvec(autre.cochee),
        piece = piece.fusionnerAvec(autre.piece),
        transcription = transcription.fusionnerAvec(autre.transcription),
    )

    internal fun registres(): List<Registre<*>> = listOfNotNull(position, supprime, texte, forme, cochee, piece, transcription)
}

/**
 * Ce que le carnet partagé contient et que la synchro échange : des notes et des dossiers. Sur
 * le serveur (table `notes2`), chacun est un document chiffré à part.
 */
@Serializable
sealed interface ObjetCarnet {
    val id: String

    /** La dernière écriture, tous champs confondus. */
    val derniereModification: Estampille
}

/** Fusion de deux versions du même objet : commutative, associative et idempotente. */
fun ObjetCarnet.fusionner(autre: ObjetCarnet): ObjetCarnet = when {
    this is DocumentNote && autre is DocumentNote -> fusionner(autre)
    this is DocumentDossier && autre is DocumentDossier -> fusionner(autre)
    else -> throw IllegalArgumentException("Une note et un dossier ne se fusionnent pas.")
}

/**
 * Une note du format 2.
 *
 * @property dossier identifiant du [DocumentDossier], ou null : sans dossier.
 * @property corbeilleLe heure de mise à la corbeille, null si la note n'y est pas. Restaurer
 *   l'écrit de nouveau à null : la plus récente des deux actions gagne.
 * @property supprimee suppression définitive (corbeille vidée, ou note laissée vide) : la note
 *   reste une pierre tombale et ne revient jamais.
 */
@Serializable
@SerialName("note")
data class DocumentNote(
    override val id: String,
    val creeLe: Estampille,
    val titre: Registre<String>,
    val couleur: Registre<String>,
    val dossier: Registre<String?>,
    val epinglee: Registre<Boolean>,
    val verrouillee: Registre<Boolean>,
    val corbeilleLe: Registre<Long?>,
    val supprimee: Registre<Boolean>,
    val blocs: Map<String, Bloc> = emptyMap(),
) : ObjetCarnet {
    fun fusionner(autre: DocumentNote): DocumentNote {
        require(autre.id == id) { "Deux notes différentes ne se fusionnent pas." }
        val ids = blocs.keys + autre.blocs.keys
        return copy(
            creeLe = minOf(creeLe, autre.creeLe),
            titre = titre.fusionner(autre.titre),
            couleur = couleur.fusionner(autre.couleur),
            dossier = dossier.fusionner(autre.dossier),
            epinglee = epinglee.fusionner(autre.epinglee),
            verrouillee = verrouillee.fusionner(autre.verrouillee),
            corbeilleLe = corbeilleLe.fusionner(autre.corbeilleLe),
            supprimee = supprimee.fusionner(autre.supprimee),
            blocs = ids.associateWith { id ->
                val a = blocs[id]
                val b = autre.blocs[id]
                when {
                    a == null -> b!!
                    b == null -> a
                    else -> a.fusionner(b)
                }
            },
        )
    }

    /** Ni à la corbeille, ni supprimée pour de bon. */
    val visible: Boolean get() = !supprimee.valeur && corbeilleLe.valeur == null

    /** Les blocs non supprimés, dans l'ordre d'affichage. */
    val blocsActifs: List<Bloc>
        get() = blocs.values
            .filterNot { it.supprime.valeur }
            .sortedWith(compareBy<Bloc> { it.position.valeur }.thenBy { it.id })

    /** Qui a modifié la note en dernier et quand (EF-NOT-07). */
    override val derniereModification: Estampille
        get() = (listOf(creeLe) + registres().map { it.le } + blocs.values.flatMap { b -> b.registres().map { it.le } }).max()

    private fun registres(): List<Registre<*>> =
        listOf(titre, couleur, dossier, epinglee, verrouillee, corbeilleLe, supprimee)
}

/** Un dossier de notes, partagé par le couple. */
@Serializable
@SerialName("dossier")
data class DocumentDossier(
    override val id: String,
    val creeLe: Estampille,
    val nom: Registre<String>,
    val couleur: Registre<String>,
    val position: Registre<Double>,
    val supprime: Registre<Boolean>,
) : ObjetCarnet {
    fun fusionner(autre: DocumentDossier): DocumentDossier {
        require(autre.id == id) { "Deux dossiers différents ne se fusionnent pas." }
        return copy(
            creeLe = minOf(creeLe, autre.creeLe),
            nom = nom.fusionner(autre.nom),
            couleur = couleur.fusionner(autre.couleur),
            position = position.fusionner(autre.position),
            supprime = supprime.fusionner(autre.supprime),
        )
    }

    override val derniereModification: Estampille
        get() = listOf(creeLe, nom.le, couleur.le, position.le, supprime.le).max()
}
