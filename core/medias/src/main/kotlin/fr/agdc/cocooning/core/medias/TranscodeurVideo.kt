package fr.agdc.cocooning.core.medias

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import fr.agdc.cocooning.protocole.media.LimitesMedias
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Aucune des façons de recompresser n'a donné une vidéo H.264 lisible partout. */
class ConversionVideoImpossible(cause: Throwable?) : IOException("Vidéo impossible à convertir en H.264", cause)

/**
 * Une façon de recompresser, essayée tant que les précédentes ont échoué ([PlanVideo]).
 *
 * @param hdr mode HDR de Media3 (`Composition.HDR_MODE_*`) : toujours une conversion en SDR.
 * @param limiterImages ramène les vidéos à 60 images par seconde à 30.
 */
data class TentativeVideo(val hdr: Int, val limiterImages: Boolean)

/**
 * Règles de la conversion, sans Android, pour les tests.
 *
 * Une vidéo filmée en HDR (HLG ou HDR10, 10 bits : le réglage par défaut du Galaxy S25+) ne peut
 * pas rester en H.264 : Media3 garde alors le HDR et bascule en HEVC 10 bits, que beaucoup de
 * téléphones (et l'émulateur) ne savent pas lire. On demande donc toujours une conversion en SDR,
 * et on refuse tout fichier produit qui n'est pas en H.264.
 */
@OptIn(UnstableApi::class)
object PlanVideo {
    const val IMAGES_PAR_SECONDE = 30f

    /** Android 12 : première version où MediaCodec sait convertir le HDR en SDR. */
    private const val SDK_CONVERSION_MEDIACODEC = 31

    /** Les façons d'essayer, dans l'ordre. La conversion par MediaCodec n'existe qu'à partir d'Android 12. */
    fun tentatives(versionSdk: Int): List<TentativeVideo> = buildList {
        add(TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = true))
        if (versionSdk >= SDK_CONVERSION_MEDIACODEC) {
            add(TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC, limiterImages = true))
        }
        // Dernier essai sans le filtre d'images, au cas où c'est lui qui bloque.
        add(TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = false))
    }

    /** Faut-il réduire une vidéo dont le petit côté mesure [petitCote] pixels (nul : inconnu) ? */
    fun reduire(petitCote: Int?): Boolean = petitCote == null || petitCote > LimitesMedias.HAUTEUR_VIDEO

    /** Le fichier produit est-il lisible partout : piste vidéo en H.264, jamais en HEVC ? */
    fun sortieAcceptable(mimeVideo: String?): Boolean = mimeVideo == MimeTypes.VIDEO_H264
}

/**
 * Recompresse une vidéo en H.264 720p à environ 2,5 Mbit/s, 30 images par seconde au plus, son en
 * AAC (cahier, section 10), avec Media3 Transformer et les encodeurs du téléphone. Une vidéo HDR est
 * convertie en SDR. Une vidéo déjà plus petite que 720p n'est pas agrandie. Le conteneur MP4 produit
 * ne garde ni la position ni le modèle du téléphone de la vidéo d'origine.
 *
 * Si une façon échoue, la suivante de [PlanVideo.tentatives] est essayée ; si aucune ne marche,
 * [ConversionVideoImpossible]. La vidéo d'origine n'est jamais envoyée telle quelle (elle peut
 * contenir la position de la prise de vue).
 */
@OptIn(UnstableApi::class)
class TranscodeurVideo(private val context: Context) {

    suspend fun transcoder(source: Uri, sortie: File) {
        val reduire = PlanVideo.reduire(withContext(Dispatchers.IO) { petitCote(source) })
        var derniere: Throwable? = null
        for (tentative in PlanVideo.tentatives(Build.VERSION.SDK_INT)) {
            try {
                exporter(source, sortie, reduire, tentative)
                val mime = withContext(Dispatchers.IO) { mimeVideo(sortie) }
                if (PlanVideo.sortieAcceptable(mime)) return
                derniere = IllegalStateException("Piste vidéo produite en $mime")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                derniere = e
            }
            Log.w(TAG, "Conversion vidéo refusée ($tentative)", derniere)
            sortie.delete()
        }
        throw ConversionVideoImpossible(derniere)
    }

    private suspend fun exporter(source: Uri, sortie: File, reduire: Boolean, tentative: TentativeVideo) {
        val effetsVideo = buildList<Effect> {
            if (reduire) add(Presentation.createForShortSide(LimitesMedias.HAUTEUR_VIDEO))
            if (tentative.limiterImages) add(FrameDropEffect.createDefaultFrameDropEffect(PlanVideo.IMAGES_PAR_SECONDE))
        }
        val element = EditedMediaItem.Builder(MediaItem.fromUri(source))
            .setEffects(Effects(emptyList(), effetsVideo))
            .build()
        val composition = Composition.Builder(EditedMediaItemSequence.Builder(element).build())
            .setHdrMode(tentative.hdr)
            .build()
        // Transformer exige un fil avec une boucle de messages : le fil principal.
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { suite ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(
                        DefaultEncoderFactory.Builder(context)
                            .setRequestedVideoEncoderSettings(
                                VideoEncoderSettings.Builder().setBitrate(LimitesMedias.DEBIT_VIDEO).build(),
                            )
                            .build(),
                    )
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (suite.isActive) suite.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            sortie.delete()
                            if (suite.isActive) suite.resumeWithException(exportException)
                        }
                    })
                    .build()
                try {
                    transformer.start(composition, sortie.path)
                } catch (e: RuntimeException) {
                    sortie.delete()
                    suite.resumeWithException(e)
                    return@suspendCancellableCoroutine
                }
                suite.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post {
                        transformer.cancel()
                        sortie.delete()
                    }
                }
            }
        }
    }

    private fun petitCote(source: Uri): Int? = try {
        MediaMetadataRetriever().run {
            try {
                setDataSource(context, source)
                val l = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                if (l == null || h == null) null else minOf(l, h)
            } finally {
                release()
            }
        }
    } catch (e: RuntimeException) {
        null
    }

    /** Type de la piste vidéo d'un fichier ; nul s'il n'y en a pas ou s'il est illisible. */
    private fun mimeVideo(fichier: File): String? {
        val extracteur = MediaExtractor()
        return try {
            extracteur.setDataSource(fichier.path)
            (0 until extracteur.trackCount)
                .map { extracteur.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
                .firstOrNull { it?.startsWith("video/") == true }
        } catch (e: IOException) {
            null
        } finally {
            extracteur.release()
        }
    }

    private companion object {
        const val TAG = "TranscodeurVideo"
    }
}
