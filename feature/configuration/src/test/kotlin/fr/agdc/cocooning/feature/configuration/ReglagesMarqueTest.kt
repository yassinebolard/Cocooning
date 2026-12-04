package fr.agdc.cocooning.feature.configuration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglagesMarqueTest {
    @Test
    fun `la marque se lit sans tenir compte de la casse`() {
        assertEquals(FamilleTelephone.Samsung, MarqueTelephone.depuis("samsung", "samsung").famille)
        assertEquals(FamilleTelephone.Oppo, MarqueTelephone.depuis("OPPO", "OPPO").famille)
        assertEquals(FamilleTelephone.Xiaomi, MarqueTelephone.depuis("Xiaomi", "Redmi").famille)
        assertEquals(FamilleTelephone.Xiaomi, MarqueTelephone.depuis("Xiaomi", "POCO").famille)
        assertEquals(FamilleTelephone.Huawei, MarqueTelephone.depuis("HUAWEI", "HUAWEI").famille)
        assertEquals(FamilleTelephone.Vivo, MarqueTelephone.depuis("vivo", "iQOO").famille)
    }

    @Test
    fun `OnePlus et realme suivent ColorOS sous leur propre nom`() {
        assertEquals(MarqueTelephone(FamilleTelephone.Oppo, "OnePlus"), MarqueTelephone.depuis("OnePlus", "OnePlus"))
        assertEquals(MarqueTelephone(FamilleTelephone.Oppo, "realme"), MarqueTelephone.depuis("realme", "realme"))
        assertEquals(MarqueTelephone(FamilleTelephone.Huawei, "Honor"), MarqueTelephone.depuis("HONOR", "HONOR"))
    }

    @Test
    fun `Pixel, Fairphone et marque inconnue retombent sur Android d'origine`() {
        assertEquals(MarqueTelephone.Autre, MarqueTelephone.depuis("Google", "google"))
        assertEquals(MarqueTelephone.Autre, MarqueTelephone.depuis("Fairphone", "Fairphone"))
        assertEquals(MarqueTelephone.Autre, MarqueTelephone.depuis(null, null))
        assertEquals(MarqueTelephone.Autre, MarqueTelephone.depuis("", ""))
    }

    @Test
    fun `chaque marque sauf Samsung garde les exceptions Ne pas deranger de l'ADR 0001`() {
        FamilleTelephone.entries.filter { it != FamilleTelephone.Samsung }.forEach { famille ->
            val ids = CatalogueReglagesMarque.pour(MarqueTelephone(famille, famille.name)).map { it.id }
            assertTrue("$famille : Cocooning", "dnd_cocooning" in ids)
            assertTrue("$famille : Alarmes", "dnd_alarmes" in ids)
        }
    }

    @Test
    fun `Android d'origine ne demande que le Ne pas deranger`() {
        val ids = CatalogueReglagesMarque.pour(MarqueTelephone.Autre).map { it.id }
        assertEquals(listOf("dnd_cocooning", "dnd_alarmes"), ids)
    }

    @Test
    fun `Samsung n'a aucun reglage en plus, la section disparait`() {
        assertTrue(CatalogueReglagesMarque.pour(MarqueTelephone.depuis("samsung", "samsung")).isEmpty())
    }

    @Test
    fun `ColorOS garde ses reglages propres`() {
        val oppo = CatalogueReglagesMarque.pour(MarqueTelephone.depuis("OPPO", "OPPO")).map { it.id }
        assertTrue("oppo_demarrage_auto" in oppo)
        assertTrue("oppo_arriere_plan" in oppo)
        assertTrue("verrou_recentes" in oppo)
    }

    @Test
    fun `identifiants uniques et repli sur la fiche de l'appli`() {
        FamilleTelephone.entries.forEach { famille ->
            val reglages = CatalogueReglagesMarque.pour(MarqueTelephone(famille, famille.name))
            assertEquals("$famille : doublon", reglages.size, reglages.map { it.id }.toSet().size)
            reglages.filter { r -> r.cibles.any { it is CibleReglage.Composant } }.forEach {
                assertEquals("${it.id} : dernier recours", CibleReglage.FicheAppli, it.cibles.last())
            }
        }
    }

    @Test
    fun `textes courts et sans tiret cadratin`() {
        FamilleTelephone.entries.forEach { famille ->
            CatalogueReglagesMarque.pour(MarqueTelephone(famille, famille.name)).forEach { r ->
                assertTrue("${r.id} : libellé trop long", r.libelle.split(' ').size <= 4)
                assertTrue("${r.id} : aide vide", r.etapes.isNotEmpty())
                (r.etapes + r.libelle).forEach { assertFalse("${r.id} : tiret cadratin", '\u2014' in it) }
            }
        }
        (TextesSosMarque.AIDE + TextesSosMarque.titre(MarqueTelephone.Autre)).forEach { assertFalse('\u2014' in it) }
    }
}
