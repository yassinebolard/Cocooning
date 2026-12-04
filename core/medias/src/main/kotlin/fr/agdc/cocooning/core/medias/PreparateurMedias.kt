package fr.agdc.cocooning.core.medias

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.protocole.contenu.ContenuClair
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import fr.agdc.cocooning.protocole.media.LimitesMedias
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Ce que donne la préparation d'un média. */
sealed interface MediaPrepare {
    /** Chiffré dans le dossier des médias, prêt à joindre à un message. */
    data class Pret(val piece: PieceJointe) : MediaPrepare

    /** Au-delà de la limite de la section 10, même après compression (EF-MSG-06). */
    data class TropGros(val type: TypeMedia) : MediaPrepare

    /** Format non pris en charge, fichier illisible, ou compression impossible. */
    data class Echec(val cause: Throwable?) : MediaPrepare {
        /** La vidéo n'a pas pu être convertie dans un format lisible par tous les téléphones. */
        val videoNonConvertie: Boolean get() = cause is ConversionVideoImpossible
    }
}

/**
 * Compresse puis chiffre un média choisi par l'utilisateur (cahier, section 10) :
 *
 * - photo : réduite à 2560 px sur le grand côté, WebP qualité 85. Le réencodage retire toutes
 *   les métadonnées EXIF, dont la position GPS de la prise de vue ;
 * - GIF : gardé tel quel, 15 Mo au plus ;
 * - vidéo : recompressée en H.264 720p à 2,5 Mbit/s ([TranscodeurVideo]), 100 Mo au plus ;
 * - note vocale : déjà en Opus 32 kbit/s ([EnregistreurVocal]).
 *
 * Le résultat est chiffré dans [dossier] avec une clé neuve ; les copies en clair passées par
 * le cache sont effacées aussitôt.
 */
class PreparateurMedias(private val context: Context, private val dossier: File) {

    suspend fun preparer(uri: Uri): MediaPrepare = protege {
        val mime = context.contentResolver.getType(uri).orEmpty()
        when {
            mime == "image/gif" -> gif(uri)
            mime.startsWith("image/") -> image(uri)
            mime.startsWith("video/") -> video(uri)
            else -> MediaPrepare.Echec(IllegalArgumentException("Type non pris en charge : $mime"))
        }
    }

    /** Note vocale enregistrée par [EnregistreurVocal] ; le fichier en clair est effacé. */
    suspend fun preparerVocal(fichier: File, dureeMs: Long, onde: ByteArray? = null): MediaPrepare = protege {
        try {
            if (dureeMs > LimitesMedias.DUREE_VOCAL_MS + 1_000) return@protege MediaPrepare.TropGros(TypeMedia.Vocal)
            fichier.inputStream().use {
                chiffrer(it, fichier.length(), TypeMedia.Vocal, MIME_VOCAL, dureeMs = dureeMs, onde = onde?.take(LimitesMedias.ONDE_MAX)?.toByteArray())
            }
        } finally {
            fichier.delete()
        }
    }

    private fun image(uri: Uri): MediaPrepare {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decodeur, info, _ ->
            val cote = max(info.size.width, info.size.height)
            if (cote > LimitesMedias.COTE_IMAGE) {
                val echelle = LimitesMedias.COTE_IMAGE.toFloat() / cote
                decodeur.setTargetSize((info.size.width * echelle).roundToInt(), (info.size.height * echelle).roundToInt())
            }
            decodeur.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val octets = ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, LimitesMedias.QUALITE_IMAGE, it)
        }.toByteArray()
        val vignette = vignette(bitmap)
        val (largeur, hauteur) = bitmap.width to bitmap.height
        bitmap.recycle()
        return chiffrer(octets.inputStream(), octets.size.toLong(), TypeMedia.Image, "image/webp", largeur, hauteur, vignette = vignette)
    }

    /** GIF trouvé par la recherche (EF-MSG-04), déjà en mémoire. */
    suspend fun preparerGif(octets: ByteArray): MediaPrepare = protege { gif(octets) }

    private fun gif(uri: Uri): MediaPrepare {
        val max = LimitesMedias.clairMax(ContenuClair.TypeMedia.Gif)
        val octets = context.contentResolver.openInputStream(uri)?.use { lireAuPlus(it, max + 1) }
            ?: return MediaPrepare.Echec(null)
        return gif(octets)
    }

    private fun gif(octets: ByteArray): MediaPrepare {
        val max = LimitesMedias.clairMax(ContenuClair.TypeMedia.Gif)
        if (octets.size > max) return MediaPrepare.TropGros(TypeMedia.Gif)
        if (!(octets.size > 6 && String(octets, 0, 3, Charsets.US_ASCII) == "GIF")) return MediaPrepare.Echec(null)
        val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(octets, 0, octets.size, bornes)
        val premiere = BitmapFactory.decodeByteArray(octets, 0, octets.size)
        val vignette = premiere?.let(::vignette)
        premiere?.recycle()
        return chiffrer(octets.inputStream(), octets.size.toLong(), TypeMedia.Gif, "image/gif", bornes.outWidth, bornes.outHeight, vignette = vignette)
    }

    private suspend fun video(uri: Uri): MediaPrepare {
        val sortie = File(context.cacheDir, "video-${UUID.randomUUID()}.mp4")
        try {
            TranscodeurVideo(context).transcoder(uri, sortie)
            if (sortie.length() > LimitesMedias.clairMax(ContenuClair.TypeMedia.Video)) return MediaPrepare.TropGros(TypeMedia.Video)
            val infos = MediaMetadataRetriever()
            val duree: Long
            var largeur: Int
            var hauteur: Int
            val vignette: ByteArray?
            try {
                infos.setDataSource(sortie.path)
                duree = infos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                largeur = infos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                hauteur = infos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rotation = infos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rotation == 90 || rotation == 270) largeur = hauteur.also { hauteur = largeur }
                val image = infos.getFrameAtTime(0)
                vignette = image?.let(::vignette)
                image?.recycle()
            } finally {
                infos.release()
            }
            return sortie.inputStream().use {
                chiffrer(it, sortie.length(), TypeMedia.Video, "video/mp4", largeur, hauteur, duree, vignette)
            }
        } finally {
            sortie.delete()
        }
    }

    /** Chiffre [entree] ([taille] octets en clair) dans un nouveau fichier du dossier des médias. */
    private fun chiffrer(
        entree: InputStream,
        taille: Long,
        type: TypeMedia,
        mime: String,
        largeur: Int = 0,
        hauteur: Int = 0,
        dureeMs: Long = 0,
        vignette: ByteArray? = null,
        onde: ByteArray? = null,
    ): MediaPrepare {
        if (taille > LimitesMedias.clairMax(type.versProtocole())) return MediaPrepare.TropGros(type)
        dossier.mkdirs()
        val nom = UUID.randomUUID().toString()
        val fichier = File(dossier, nom)
        val cle = ChiffreurMedia.nouvelleCle()
        val resultat = try {
            fichier.outputStream().buffered().use { ChiffreurMedia.chiffrer(entree, it, cle) }
        } catch (e: Exception) {
            fichier.delete()
            throw e
        }
        return MediaPrepare.Pret(
            PieceJointe(
                type = type,
                mime = mime,
                taille = resultat.taille,
                cle = cle,
                empreinte = resultat.empreinte,
                fichier = nom,
                etat = EtatPieceJointe.ATeleverser,
                dureeMs = dureeMs,
                largeur = largeur,
                hauteur = hauteur,
                vignette = vignette,
                onde = onde,
            ),
        )
    }

    private suspend fun protege(bloc: suspend () -> MediaPrepare): MediaPrepare = withContext(Dispatchers.IO) {
        try {
            bloc()
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            MediaPrepare.Echec(e)
        } catch (e: Exception) {
            MediaPrepare.Echec(e)
        }
    }

    companion object {
        const val MIME_VOCAL = "audio/ogg"

        /** Vignette JPEG de 96 px au plus, sous 8 Ko : la qualité baisse jusqu'à tenir. */
        fun vignette(image: Bitmap): ByteArray? {
            val echelle = LimitesMedias.COTE_VIGNETTE.toFloat() / max(image.width, image.height)
            val petite = if (echelle < 1f) {
                Bitmap.createScaledBitmap(image, max(1, (image.width * echelle).roundToInt()), max(1, (image.height * echelle).roundToInt()), true)
            } else {
                image
            }
            var qualite = 70
            while (qualite >= 10) {
                val octets = ByteArrayOutputStream().also { petite.compress(Bitmap.CompressFormat.JPEG, qualite, it) }.toByteArray()
                if (octets.size <= LimitesMedias.VIGNETTE_MAX) {
                    if (petite !== image) petite.recycle()
                    return octets
                }
                qualite -= 20
            }
            if (petite !== image) petite.recycle()
            return null
        }

        private fun lireAuPlus(entree: InputStream, max: Long): ByteArray {
            val sortie = ByteArrayOutputStream()
            val tampon = ByteArray(64 * 1024)
            var total = 0L
            while (total < max) {
                val n = entree.read(tampon, 0, minOf(tampon.size.toLong(), max - total).toInt())
                if (n < 0) break
                sortie.write(tampon, 0, n)
                total += n
            }
            return sortie.toByteArray()
        }
    }
}

fun TypeMedia.versProtocole(): ContenuClair.TypeMedia = when (this) {
    TypeMedia.Image -> ContenuClair.TypeMedia.Image
    TypeMedia.Gif -> ContenuClair.TypeMedia.Gif
    TypeMedia.Video -> ContenuClair.TypeMedia.Video
    TypeMedia.Vocal -> ContenuClair.TypeMedia.Vocal
}
