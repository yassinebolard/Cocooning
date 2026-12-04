package fr.agdc.cocooning.core.medias

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import fr.agdc.cocooning.core.messagerie.domaine.EtatPieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.PieceJointe
import fr.agdc.cocooning.core.messagerie.domaine.TypeMedia
import fr.agdc.cocooning.protocole.media.ChiffreurMedia
import fr.agdc.cocooning.protocole.media.LecteurMediaChiffre
import fr.agdc.cocooning.protocole.media.MediaInvalide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Affiche les médias sans jamais les écrire en clair sur le disque (ENF-SEC-03) : une image est
 * déchiffrée en mémoire, une vidéo ou une note vocale est lue segment par segment
 * ([sourceLecture]). Seul « Enregistrer » en fait une copie en clair, dans la galerie, à la
 * demande de l'utilisateur.
 */
class LecteurMedias(private val context: Context, private val dossier: File) {

    /** Images déjà décodées, par fichier et taille : défiler la conversation ne redéchiffre pas tout. */
    private val images = object : LruCache<String, Bitmap>(TAILLE_CACHE) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    private val decodageGifs = Dispatchers.IO.limitedParallelism(2)

    fun fichier(piece: PieceJointe) = File(dossier, piece.fichier)

    fun disponible(piece: PieceJointe) = piece.etat == EtatPieceJointe.Prete || piece.etat == EtatPieceJointe.ATeleverser

    /** Vignette reçue avec le message, affichée avant le fichier. */
    fun vignette(piece: PieceJointe): Bitmap? = piece.vignette?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    /** Photo déchiffrée et réduite à [coteMax] pixels sur le grand côté ; nulle si illisible. */
    suspend fun image(piece: PieceJointe, coteMax: Int): Bitmap? {
        val cle = "${piece.fichier}:$coteMax"
        images.get(cle)?.let { return it }
        if (!disponible(piece)) return null
        return withContext(Dispatchers.IO) {
            val octets = clair(piece) ?: return@withContext null
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(octets))) { decodeur, info, _ ->
                    val cote = max(info.size.width, info.size.height)
                    if (cote > coteMax) {
                        val e = coteMax.toFloat() / cote
                        decodeur.setTargetSize(max(1, (info.size.width * e).roundToInt()), max(1, (info.size.height * e).roundToInt()))
                    }
                }
            }.getOrNull()?.also { images.put(cle, it) }
        }
    }

    /**
     * GIF animé déchiffré en mémoire (AnimatedImageDrawable, à démarrer par l'appelant). Avec
     * [largeurMin] et [hauteurMin], il est décodé réduit à la plus petite taille qui couvre encore
     * ce cadre. Deux au plus à la fois, pour ne pas charger le téléphone pendant un défilement.
     */
    suspend fun gif(piece: PieceJointe, largeurMin: Int = 0, hauteurMin: Int = 0): Drawable? {
        if (!disponible(piece)) return null
        return withContext(decodageGifs) {
            val octets = clair(piece) ?: return@withContext null
            runCatching {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(octets))) { decodeur, info, _ ->
                    tailleCouvrante(info.size.width, info.size.height, largeurMin, hauteurMin)
                        ?.let { (l, h) -> decodeur.setTargetSize(l, h) }
                }
            }.getOrNull()
        }
    }

    /** Source Media3 qui déchiffre la vidéo ou la note vocale au fil de la lecture. */
    @OptIn(UnstableApi::class)
    fun sourceLecture(piece: PieceJointe): MediaSource {
        val fichier = fichier(piece)
        return ProgressiveMediaSource.Factory(DataSource.Factory { SourceDechiffree(fichier, piece.cle) })
            .createMediaSource(MediaItem.fromUri(Uri.fromFile(fichier)))
    }

    /**
     * Copie en clair dans la galerie (Pictures/Cocooning ou Movies/Cocooning), seulement sur
     * demande. Renvoie faux si le média n'est pas là ou si l'écriture échoue.
     */
    suspend fun enregistrerDansGalerie(piece: PieceJointe): Boolean = withContext(Dispatchers.IO) {
        if (!disponible(piece) || piece.type == TypeMedia.Vocal) return@withContext false
        val video = piece.type == TypeMedia.Video
        val extension = when (piece.mime) {
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "video/mp4" -> "mp4"
            else -> "bin"
        }
        val valeurs = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "cocooning-${System.currentTimeMillis()}.$extension")
            put(MediaStore.MediaColumns.MIME_TYPE, piece.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Cocooning")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val resolveur = context.contentResolver
        val uri = resolveur.insert(collection, valeurs) ?: return@withContext false
        try {
            resolveur.openOutputStream(uri)?.use { sortie ->
                fichier(piece).inputStream().buffered().use { ChiffreurMedia.dechiffrer(it, sortie, piece.cle) }
            } ?: throw IOException("Galerie inaccessible")
            resolveur.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolveur.delete(uri, null, null)
            false
        }
    }

    private fun clair(piece: PieceJointe): ByteArray? = try {
        ByteArrayOutputStream().also { sortie ->
            fichier(piece).inputStream().buffered().use { ChiffreurMedia.dechiffrer(it, sortie, piece.cle) }
        }.toByteArray()
    } catch (e: IOException) {
        null
    } catch (e: MediaInvalide) {
        null
    }

    private companion object {
        const val TAILLE_CACHE = 24 * 1024 * 1024
    }
}

/**
 * Taille réduite, aux mêmes proportions, qui couvre encore un cadre de [largeurMin] sur
 * [hauteurMin] (recadrage au centre). Nulle s'il ne faut pas réduire : jamais d'agrandissement.
 */
internal fun tailleCouvrante(largeur: Int, hauteur: Int, largeurMin: Int, hauteurMin: Int): Pair<Int, Int>? {
    if (largeur <= 0 || hauteur <= 0 || largeurMin <= 0 || hauteurMin <= 0) return null
    val echelle = max(largeurMin.toFloat() / largeur, hauteurMin.toFloat() / hauteur)
    if (echelle >= 1f) return null
    return max(1, (largeur * echelle).roundToInt()) to max(1, (hauteur * echelle).roundToInt())
}

/** [DataSource] Media3 qui lit le clair d'un blob chiffré à n'importe quelle position. */
@OptIn(UnstableApi::class)
private class SourceDechiffree(private val fichier: File, private val cle: ByteArray) : BaseDataSource(false) {
    private var lecteur: LecteurMediaChiffre? = null
    private var uri: Uri? = null
    private var position = 0L
    private var restant = 0L

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val ouvert = try {
            LecteurMediaChiffre(RandomAccessFile(fichier, "r"), cle)
        } catch (e: Exception) {
            throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        }
        lecteur = ouvert
        position = dataSpec.position
        if (position > ouvert.tailleClaire) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        restant = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else ouvert.tailleClaire - position
        transferStarted(dataSpec)
        return restant
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (restant == 0L) return C.RESULT_END_OF_INPUT
        val n = try {
            checkNotNull(lecteur).lire(position, buffer, offset, minOf(length.toLong(), restant).toInt())
        } catch (e: MediaInvalide) {
            throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        }
        if (n < 0) return C.RESULT_END_OF_INPUT
        position += n
        restant -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        lecteur?.close()
        lecteur = null
        if (uri != null) {
            uri = null
            transferEnded()
        }
    }
}
