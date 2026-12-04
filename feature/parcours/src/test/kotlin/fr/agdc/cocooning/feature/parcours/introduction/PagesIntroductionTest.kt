package fr.agdc.cocooning.feature.parcours.introduction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesIntroductionTest {

    private val pages = PagesIntroduction.toutes

    @Test
    fun `six cartes, une par sujet, la derniere pour le couple`() {
        assertEquals(6, pages.size)
        assertEquals(Sujet.entries.toSet(), pages.map { it.sujet }.toSet())
        assertEquals(Sujet.Couple, pages.last().sujet)
    }

    @Test
    fun `libelles courts, lisibles a 200 pour cent`() {
        pages.forEach {
            assertTrue("Titre trop long : ${it.titre}", it.titre.length <= 20)
            assertTrue("Ligne trop longue : ${it.ligne}", it.ligne.length <= 70)
        }
    }

    @Test
    fun `aucun tiret cadratin`() {
        pages.forEach { assertFalse(it.titre.contains('—') || it.ligne.contains('—')) }
    }

    @Test
    fun `mouvement reduit, ouverture courte et sans etapes`() {
        assertEquals(ChronologieOuverture.PAUSE_REDUITE, ChronologieOuverture.totale(animationsCoupees = true))
        assertTrue(ChronologieOuverture.totale(animationsCoupees = false) in 2500..4000)
    }

    @Test
    fun `chaque illustration a sa description pour TalkBack, et les cartes s'inclinent tour a tour`() {
        Sujet.entries.forEach { assertTrue(descriptionIllustration(it).startsWith("Exemple : ")) }
        assertEquals(-inclinaisonIllustration(0), inclinaisonIllustration(1), 0f)
        assertTrue(kotlin.math.abs(inclinaisonIllustration(0)) in 2f..6f)
    }
}
