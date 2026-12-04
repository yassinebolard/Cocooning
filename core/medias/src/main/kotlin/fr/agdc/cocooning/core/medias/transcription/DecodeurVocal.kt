package fr.agdc.cocooning.core.medias.transcription

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import fr.agdc.cocooning.protocole.media.LecteurMediaChiffre
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder

/**
 * Décode une note vocale chiffrée (Opus dans Ogg, [fr.agdc.cocooning.core.medias.EnregistreurVocal])
 * en son mono à 16 kHz pour la transcription. Le fichier est déchiffré au fil de la lecture,
 * en mémoire seulement : aucune copie en clair n'est écrite (ENF-SEC-03).
 */
internal object DecodeurVocal {

    /** Son de la note, ou une exception si le fichier est illisible. */
    fun pcm16k(fichier: File, cle: ByteArray): FloatArray {
        val extracteur = MediaExtractor()
        val source = SourceClaire(fichier, cle)
        var decodeur: MediaCodec? = null
        try {
            extracteur.setDataSource(source)
            val piste = (0 until extracteur.trackCount).firstOrNull {
                extracteur.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("Aucune piste audio")
            extracteur.selectTrack(piste)
            val format = extracteur.getTrackFormat(piste)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decodeur = codec
            codec.configure(format, null, null, 0)
            codec.start()
            return decoder(extracteur, codec, format)
        } finally {
            runCatching { decodeur?.stop() }
            decodeur?.release()
            extracteur.release()
            source.close()
        }
    }

    private fun decoder(extracteur: MediaExtractor, codec: MediaCodec, format: MediaFormat): FloatArray {
        var frequence = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var canaux = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var reechantillonneur: Reechantillonneur? = null
        val info = MediaCodec.BufferInfo()
        var finEntree = false
        var tampon = ShortArray(0)
        while (true) {
            if (!finEntree) {
                val indice = codec.dequeueInputBuffer(ATTENTE_US)
                if (indice >= 0) {
                    val entree = codec.getInputBuffer(indice)!!
                    val lu = extracteur.readSampleData(entree, 0)
                    if (lu < 0) {
                        codec.queueInputBuffer(indice, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        finEntree = true
                    } else {
                        codec.queueInputBuffer(indice, 0, lu, extracteur.sampleTime, 0)
                        extracteur.advance()
                    }
                }
            }
            val sortie = codec.dequeueOutputBuffer(info, ATTENTE_US)
            when {
                sortie == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val reel = codec.outputFormat
                    frequence = reel.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    canaux = reel.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (reel.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        reel.getInteger(MediaFormat.KEY_PCM_ENCODING) != android.media.AudioFormat.ENCODING_PCM_16BIT
                    ) {
                        throw IOException("Sortie audio non prise en charge")
                    }
                }
                sortie >= 0 -> {
                    val octets = codec.getOutputBuffer(sortie)!!
                    if (info.size > 0) {
                        octets.position(info.offset)
                        octets.limit(info.offset + info.size)
                        val courts = octets.order(ByteOrder.nativeOrder()).asShortBuffer()
                        if (tampon.size < courts.remaining()) tampon = ShortArray(courts.remaining())
                        val nombre = courts.remaining()
                        courts.get(tampon, 0, nombre)
                        val r = reechantillonneur ?: Reechantillonneur(frequence, canaux).also { reechantillonneur = it }
                        r.ajouter(tampon, 0, nombre / canaux)
                    }
                    codec.releaseOutputBuffer(sortie, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        return reechantillonneur?.terminer() ?: FloatArray(0)
                    }
                }
            }
        }
    }

    private const val ATTENTE_US = 10_000L
}

/** Le clair d'un média chiffré, lu à la demande par [MediaExtractor]. */
private class SourceClaire(fichier: File, cle: ByteArray) : MediaDataSource() {
    private val lecteur = LecteurMediaChiffre(RandomAccessFile(fichier, "r"), cle)

    override fun getSize(): Long = lecteur.tailleClaire

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        var total = 0
        while (total < size) {
            val n = lecteur.lire(position + total, buffer, offset + total, size - total)
            if (n < 0) break
            total += n
        }
        return if (total == 0) -1 else total
    }

    override fun close() = lecteur.close()
}
