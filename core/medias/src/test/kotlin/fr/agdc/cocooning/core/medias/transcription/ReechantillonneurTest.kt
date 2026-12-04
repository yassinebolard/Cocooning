package fr.agdc.cocooning.core.medias.transcription

import org.junit.Assert.assertEquals
import org.junit.Test

class ReechantillonneurTest {

    @Test
    fun ramene48kHzA16kHzEnMoyennant() {
        val r = Reechantillonneur(48_000, 1)
        r.ajouter(shortArrayOf(0, 16_384, -16_384, 32_767, 32_767, 32_767))
        val son = r.terminer()
        assertEquals(2, son.size)
        assertEquals(0f, son[0], 1e-6f)
        assertEquals(32_767f / 32_768f, son[1], 1e-6f)
    }

    @Test
    fun melangeLesCanauxEnMono() {
        val r = Reechantillonneur(16_000, 2)
        r.ajouter(shortArrayOf(16_384, -16_384, 16_384, 16_384))
        val son = r.terminer()
        assertEquals(2, son.size)
        assertEquals(0f, son[0], 1e-6f)
        assertEquals(0.5f, son[1], 1e-6f)
    }

    @Test
    fun garde16kHzParMorceauxSansPerte() {
        val r = Reechantillonneur(16_000, 1)
        repeat(3) { r.ajouter(ShortArray(10_000) { 8_192 }) }
        val son = r.terminer()
        assertEquals(30_000, son.size)
        assertEquals(0.25f, son.last(), 1e-6f)
    }

    @Test
    fun uneSecondeA44100DonneUneSecondeA16k() {
        val r = Reechantillonneur(44_100, 1)
        r.ajouter(ShortArray(44_100))
        assertEquals(16_000, r.terminer().size)
    }

    @Test
    fun double8kHzSansTrou() {
        val r = Reechantillonneur(8_000, 1)
        r.ajouter(shortArrayOf(16_384, -16_384))
        val son = r.terminer()
        assertEquals(listOf(0.5f, 0.5f, -0.5f, -0.5f), son.toList())
    }
}
