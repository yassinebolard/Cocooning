package fr.agdc.cocooning.core.medias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TailleCouvranteTest {

    @Test
    fun `un grand GIF est reduit en couvrant le cadre`() {
        assertEquals(800 to 450, tailleCouvrante(1920, 1080, 600, 450))
        assertEquals(600 to 1200, tailleCouvrante(1000, 2000, 600, 450))
    }

    @Test
    fun `un petit GIF n'est jamais agrandi`() {
        assertNull(tailleCouvrante(498, 280, 600, 450))
        assertNull(tailleCouvrante(600, 450, 600, 450))
        assertNull(tailleCouvrante(2000, 300, 600, 450))
    }

    @Test
    fun `sans cadre ou sans dimensions, rien n'est reduit`() {
        assertNull(tailleCouvrante(1920, 1080, 0, 0))
        assertNull(tailleCouvrante(0, 0, 600, 450))
    }
}
