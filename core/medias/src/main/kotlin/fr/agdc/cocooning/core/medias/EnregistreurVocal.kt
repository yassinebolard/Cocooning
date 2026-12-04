package fr.agdc.cocooning.core.medias

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import fr.agdc.cocooning.protocole.media.LimitesMedias
import java.io.File
import java.util.UUID

/**
 * Note vocale (EF-MSG-02) : micro, Opus mono à 32 kbit/s dans un conteneur Ogg, 15 minutes au
 * plus (cahier, section 10). Le fichier en clair vit dans le cache le temps de l'enregistrement,
 * puis [PreparateurMedias.preparerVocal] le chiffre et l'efface.
 *
 * La permission RECORD_AUDIO doit être accordée avant [demarrer].
 */
class EnregistreurVocal(private val context: Context) {
    private var enregistreur: MediaRecorder? = null
    private var fichier: File? = null
    private var debut = 0L
    @Volatile private var limiteAtteinte = false

    /** Appelé quand les 15 minutes sont atteintes : l'écran envoie alors la note. */
    var surLimite: () -> Unit = {}

    val enCours: Boolean get() = enregistreur != null

    /** Durée depuis le début, en millisecondes. */
    val duree: Long get() = if (enCours) SystemClock.elapsedRealtime() - debut else 0

    /** Commence ; faux si le micro est indisponible (pris par un appel, par exemple). */
    fun demarrer(): Boolean {
        annuler()
        val sortie = File(context.cacheDir, "vocal-${UUID.randomUUID()}.ogg")
        val nouveau = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            nouveau.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.OGG)
                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                setAudioChannels(1)
                setAudioSamplingRate(48_000)
                setAudioEncodingBitRate(LimitesMedias.DEBIT_VOCAL)
                setMaxDuration(LimitesMedias.DUREE_VOCAL_MS.toInt())
                setOutputFile(sortie.path)
                setOnInfoListener { _, quoi, _ ->
                    if (quoi == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        limiteAtteinte = true
                        surLimite()
                    }
                }
                prepare()
                start()
            }
            enregistreur = nouveau
            limiteAtteinte = false
            fichier = sortie
            debut = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            nouveau.release()
            sortie.delete()
            false
        }
    }

    /** Niveau du micro depuis l'appel précédent, de 0 à 1, pour animer l'écran. */
    fun niveau(): Float = try {
        (enregistreur?.maxAmplitude ?: 0) / 32_767f
    } catch (e: IllegalStateException) {
        0f
    }

    /**
     * Termine. Renvoie le fichier et sa durée, ou nul si l'enregistrement est trop court pour
     * contenir quelque chose (moins d'une demi-seconde) ou a échoué.
     */
    fun arreter(): Pair<File, Long>? {
        val actuel = enregistreur ?: return null
        val sortie = fichier
        val dureeMs = minOf(duree, LimitesMedias.DUREE_VOCAL_MS)
        enregistreur = null
        fichier = null
        val ok = try {
            actuel.stop()
            true
        } catch (e: RuntimeException) {
            // stop() échoue si rien n'a été enregistré, ou si la limite l'a déjà arrêté.
            limiteAtteinte
        } finally {
            actuel.release()
        }
        if (!ok || sortie == null || dureeMs < DUREE_MIN_MS || !sortie.isFile) {
            sortie?.delete()
            return null
        }
        return sortie to dureeMs
    }

    /** Abandonne l'enregistrement en cours et efface le fichier. */
    fun annuler() {
        enregistreur?.let { runCatching { it.stop() }; it.release() }
        enregistreur = null
        fichier?.delete()
        fichier = null
    }

    companion object {
        const val DUREE_MIN_MS = 500L
    }
}
