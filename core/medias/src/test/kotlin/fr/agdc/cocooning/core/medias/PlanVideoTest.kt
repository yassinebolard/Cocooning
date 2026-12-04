package fr.agdc.cocooning.core.medias

import androidx.media3.transformer.Composition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanVideoTest {

    @Test
    fun `chaque tentative convertit le HDR en SDR, jamais ne le garde`() {
        for (sdk in listOf(30, 31, 33, 37)) {
            val tentatives = PlanVideo.tentatives(sdk)
            assertTrue(tentatives.isNotEmpty())
            assertTrue(tentatives.none { it.hdr == Composition.HDR_MODE_KEEP_HDR })
            assertTrue(tentatives.none { it.hdr == Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR })
        }
    }

    @Test
    fun `OpenGL d'abord, MediaCodec seulement a partir d'Android 12, puis sans limite d'images`() {
        assertEquals(
            listOf(
                TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = true),
                TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = false),
            ),
            PlanVideo.tentatives(30),
        )
        assertEquals(
            listOf(
                TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = true),
                TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC, limiterImages = true),
                TentativeVideo(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, limiterImages = false),
            ),
            PlanVideo.tentatives(33),
        )
    }

    @Test
    fun `seul le H264 est accepte en sortie`() {
        assertTrue(PlanVideo.sortieAcceptable("video/avc"))
        // Ce que produisait le S25+ avant le correctif : HEVC 10 bits HLG, illisible sur l'émulateur.
        assertFalse(PlanVideo.sortieAcceptable("video/hevc"))
        assertFalse(PlanVideo.sortieAcceptable("video/x-vnd.on2.vp9"))
        assertFalse(PlanVideo.sortieAcceptable(null))
    }

    @Test
    fun `reduction au-dela de 720p ou si la taille est inconnue`() {
        assertTrue(PlanVideo.reduire(1080))
        assertTrue(PlanVideo.reduire(null))
        assertFalse(PlanVideo.reduire(720))
        assertFalse(PlanVideo.reduire(480))
    }
}
