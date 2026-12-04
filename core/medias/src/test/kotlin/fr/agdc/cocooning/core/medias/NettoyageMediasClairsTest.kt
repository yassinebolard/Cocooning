package fr.agdc.cocooning.core.medias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NettoyageMediasClairsTest {

    @get:Rule
    val dossier = TemporaryFolder()

    @Test
    fun `les notes vocales et videos en clair oubliees sont effacees, le reste est garde`() {
        val cache = dossier.root
        val vocal = File(cache, "vocal-1234.ogg").apply { writeText("x") }
        val video = File(cache, "video-5678.mp4").apply { writeText("x") }
        val autre = File(cache, "image_manager_disk_cache").apply { writeText("x") }
        val exports = File(cache, "exports").apply { mkdirs() }
        val export = File(exports, "cycle.pdf").apply { writeText("x") }

        assertEquals(2, NettoyageMediasClairs.nettoyer(cache))
        assertFalse(vocal.exists())
        assertFalse(video.exists())
        assertTrue(autre.exists())
        assertTrue(export.exists())
    }

    @Test
    fun `une prise de vue recente est gardee, une ancienne est effacee`() {
        val capture = File(dossier.root, "capture").apply { mkdirs() }
        val maintenant = 10 * NettoyageMediasClairs.AGE_MIN_CAPTURE_MS
        val recente = File(capture, "recente.jpg").apply { writeText("x"); setLastModified(maintenant - 60_000) }
        val ancienne = File(capture, "ancienne.jpg").apply {
            writeText("x")
            setLastModified(maintenant - 2 * NettoyageMediasClairs.AGE_MIN_CAPTURE_MS)
        }

        assertEquals(1, NettoyageMediasClairs.nettoyer(dossier.root, maintenant))
        assertTrue(recente.exists())
        assertFalse(ancienne.exists())
    }

    @Test
    fun `un cache absent ne pose pas de probleme`() {
        assertEquals(0, NettoyageMediasClairs.nettoyer(File(dossier.root, "absent")))
    }
}
