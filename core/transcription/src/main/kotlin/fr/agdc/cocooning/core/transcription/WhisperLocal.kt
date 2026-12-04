package fr.agdc.cocooning.core.transcription

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.AssetManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Transcription locale avec Whisper base (whisper.cpp, licence MIT), choisie le 03/12/2026 :
 * ponctuation et majuscules, même résultat sur tous les téléphones, aucun service Google.
 *
 * Le modèle ([MODELE], environ 57 Mo) est dans l'APK ; le son ne quitte jamais le téléphone.
 * Le contexte Whisper (quelques centaines de Mo) reste ouvert quelques minutes après une note,
 * puis il est libéré, ou dès que l'appli passe en arrière-plan.
 */
class WhisperLocal(context: Context) {
    private val ressources: AssetManager = context.applicationContext.assets
    private val verrou = Mutex()
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Contexte Whisper ouvert (pointeur natif), 0 s'il est libéré. Lu et écrit sous [verrou]. */
    private var contexte = 0L
    private var liberation: Job? = null

    init {
        // Appli passée en arrière-plan : la mémoire du modèle est rendue sans attendre.
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(niveau: Int) {
                if (niveau >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) liberer()
            }

            override fun onConfigurationChanged(configuration: Configuration) = Unit

            @Deprecated("Remplacé par onTrimMemory")
            override fun onLowMemory() = liberer()
        })
    }

    /** Faux si ce processeur ou cette version de l'appli ne peut pas transcrire. */
    val disponible: Boolean by lazy { processeurCompatible() && WhisperNatif.charger() && modelePresent() }

    /**
     * Texte de [son] (mono, 16 kHz, de -1 à 1), vide s'il n'y a pas de parole. Annuler la
     * coroutine interrompt le calcul en cours.
     *
     * Le modèle reste en mémoire [GARDE_MS] après la dernière note : la suivante ne le relit pas.
     */
    suspend fun transcrire(son: FloatArray): String {
        if (!disponible) throw IOException("Transcription indisponible sur ce téléphone")
        if (son.size < ECHANTILLONS_MIN) return ""
        val texte = verrou.withLock {
            liberation?.cancel()
            try {
                val ctx = ouvrir()
                withContext(Dispatchers.Default) {
                    suspendCancellableCoroutine { suite ->
                        suite.invokeOnCancellation { WhisperNatif.interrompre() }
                        val octets = try {
                            WhisperNatif.transcrire(ctx, son, LANGUE, CONSIGNE, fils())
                        } catch (e: Throwable) {
                            suite.resumeWithException(e)
                            return@suspendCancellableCoroutine
                        }
                        if (octets == null) {
                            suite.resumeWithException(IOException("Échec de whisper.cpp"))
                        } else {
                            suite.resume(String(octets, Charsets.UTF_8).trim())
                        }
                    }
                }
            } finally {
                liberation = portee.launch {
                    delay(GARDE_MS)
                    liberer()
                }
            }
        }
        if (texte.isEmpty()) Log.d(ETIQUETTE, "Aucune parole reconnue")
        return texte
    }

    /** Contexte déjà ouvert, ou lecture du modèle depuis l'APK (environ une seconde). Sous [verrou]. */
    private suspend fun ouvrir(): Long {
        if (contexte != 0L) return contexte
        val ouvert = withContext(Dispatchers.IO) { WhisperNatif.ouvrir(ressources, MODELE) }
        if (ouvert == 0L) throw IOException("Modèle Whisper illisible")
        contexte = ouvert
        return ouvert
    }

    /** Rend la mémoire du modèle ; attend la fin d'une transcription en cours. */
    private fun liberer() {
        portee.launch {
            verrou.withLock {
                if (contexte != 0L) {
                    WhisperNatif.liberer(contexte)
                    contexte = 0L
                }
            }
        }
    }

    private fun modelePresent() = try {
        ressources.open(MODELE).use { it.read() >= 0 }
    } catch (e: IOException) {
        Log.w(ETIQUETTE, "Modèle absent de l'APK")
        false
    }

    private fun fils() = Runtime.getRuntime().availableProcessors().coerceIn(1, FILS_MAX)

    companion object {
        private const val ETIQUETTE = "Transcription"

        /** Nom du modèle dans les ressources de l'APK (voir transcription.properties). */
        const val MODELE = "whisper/modele.bin"

        /** Les notes sont transcrites en français : la détection automatique se trompe sur les notes courtes. */
        const val LANGUE = "fr"

        /**
         * Phrase donnée à Whisper comme si elle venait d'être dite : elle fixe le style (français
         * parlé, ponctuation, chiffres en chiffres) sans imposer de mots. Courte, pour ne pas
         * ralentir ni être recopiée dans un silence.
         */
        const val CONSIGNE = "Allô ? Oui, d'accord. Rendez-vous à 19 h."

        /** Moins d'un tiers de seconde à 16 kHz : rien à transcrire. */
        private const val ECHANTILLONS_MIN = 16_000 / 3

        /** Durée pendant laquelle le modèle reste en mémoire après une note. */
        private const val GARDE_MS = 3 * 60_000L

        /** Au-delà, les cœurs lents du téléphone ralentissent le calcul au lieu de l'accélérer. */
        private const val FILS_MAX = 4

        /**
         * La bibliothèque arm64 est compilée pour ARMv8.2 avec demi-précision et produit scalaire
         * (CMakeLists.txt).
         * Un processeur plus ancien planterait au premier calcul : on ne la charge pas.
         */
        private fun processeurCompatible(): Boolean {
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: return false
            if (abi == "x86_64") return true
            if (abi != "arm64-v8a") return false
            val drapeaux = try {
                File("/proc/cpuinfo").useLines { lignes ->
                    lignes.firstOrNull { it.startsWith("Features") }?.substringAfter(':')?.trim()?.split(' ')?.toSet()
                }
            } catch (e: IOException) {
                null
            } ?: return false
            return "fphp" in drapeaux && "asimdhp" in drapeaux && "asimddp" in drapeaux
        }
    }
}

/** Fonctions de whisper_jni.cpp. */
internal object WhisperNatif {
    private var chargee: Boolean? = null

    @Synchronized
    fun charger(): Boolean = chargee ?: try {
        System.loadLibrary("cocooning_whisper")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w("Transcription", "Bibliothèque native absente", e)
        false
    }.also { chargee = it }

    /** Lit le modèle et renvoie le contexte Whisper (pointeur natif), 0 en cas d'échec. */
    @JvmStatic
    external fun ouvrir(ressources: AssetManager, modele: String): Long

    @JvmStatic
    external fun liberer(contexte: Long)

    /** Octets UTF-8 du texte, ou nul si le calcul échoue ou est interrompu. */
    @JvmStatic
    external fun transcrire(contexte: Long, son: FloatArray, langue: String, consigne: String, fils: Int): ByteArray?

    @JvmStatic
    external fun interrompre()
}
