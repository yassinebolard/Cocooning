package fr.agdc.cocooning.core.medias.transcription

import kotlin.math.abs

/**
 * Remet le volume d'une note à niveau avant la transcription : retire le décalage continu du
 * micro, puis amplifie pour que les pointes atteignent [CRETE]. Whisper reconnaît moins bien une
 * voix enregistrée doucement ou loin du téléphone. Le gain est plafonné à [GAIN_MAX] pour ne pas
 * transformer un souffle en parole. Pur Kotlin, testé sans Android.
 */
internal object Normalisation {
    const val CRETE = 0.9f
    const val GAIN_MAX = 10f

    fun appliquer(son: FloatArray): FloatArray {
        if (son.isEmpty()) return son
        val moyenne = son.average().toFloat()
        var pointe = 0f
        for (v in son) pointe = maxOf(pointe, abs(v - moyenne))
        if (pointe == 0f) return FloatArray(son.size)
        val gain = minOf(CRETE / pointe, GAIN_MAX)
        return FloatArray(son.size) { ((son[it] - moyenne) * gain).coerceIn(-1f, 1f) }
    }
}
