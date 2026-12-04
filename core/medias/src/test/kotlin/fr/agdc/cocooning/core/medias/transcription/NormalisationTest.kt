package fr.agdc.cocooning.core.medias.transcription

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalisationTest {

    @Test
    fun amplifieUneVoixFaible() {
        val son = Normalisation.appliquer(floatArrayOf(0.1f, -0.1f, 0.05f, -0.05f))
        assertEquals(0.9f, son.maxOrNull()!!, 1e-6f)
        assertEquals(-0.9f, son.minOrNull()!!, 1e-6f)
    }

    @Test
    fun plafonneLeGainSurUnSouffle() {
        val son = Normalisation.appliquer(floatArrayOf(0.001f, -0.001f))
        assertEquals(0.01f, son[0], 1e-6f)
    }

    @Test
    fun retireLeDecalageDuMicro() {
        val son = Normalisation.appliquer(floatArrayOf(0.6f, 0.4f, 0.6f, 0.4f))
        assertEquals(0f, son.average().toFloat(), 1e-6f)
        assertEquals(0.9f, son[0], 1e-6f)
    }

    @Test
    fun laisseLeSilenceMuet() {
        assertArrayEquals(FloatArray(3), Normalisation.appliquer(floatArrayOf(0.2f, 0.2f, 0.2f)), 0f)
    }
}
