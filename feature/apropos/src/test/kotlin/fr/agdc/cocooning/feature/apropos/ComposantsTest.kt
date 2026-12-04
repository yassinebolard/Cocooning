package fr.agdc.cocooning.feature.apropos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComposantsTest {

    /** Les textes rangés dans le module, plus ceux que la tâche copierLicences y ajoute. */
    private val disponibles: Set<String> = run {
        val module = File("src/main/assets/licences").listFiles().orEmpty().map { it.name }
        val polices = File("../../core/designsystem/licences").listFiles().orEmpty().map { it.name.lowercase() }
        val cocooning = if (File("../../LICENSE").isFile) listOf(Cocooning.FICHIER_LICENCE) else emptyList()
        (module + polices + cocooning).toSet()
    }

    @Test
    fun `chaque licence affichee a son texte dans l'appli`() {
        val manquants = fichiersLicences - disponibles
        assertTrue("Textes de licence absents : $manquants", manquants.isEmpty())
    }

    @Test
    fun `la licence de Cocooning est bien l'AGPL 3`() {
        val texte = File("../../LICENSE").readText()
        assertTrue(texte.contains("GNU AFFERO GENERAL PUBLIC LICENSE"))
        assertTrue(texte.contains("Version 3, 19 November 2007"))
    }

    @Test
    fun `chaque composant est complet et son lien est en https`() {
        composantsTiers.forEach {
            assertTrue(it.nom, listOf(it.nom, it.role, it.auteurs, it.licence).all(String::isNotBlank))
            assertTrue(it.nom, it.adresse.startsWith("https://"))
        }
        assertEquals("un composant par nom", composantsTiers.size, composantsTiers.map { it.nom }.toSet().size)
    }

    @Test
    fun `elision devant une voyelle`() {
        assertEquals("d'osmdroid", de("osmdroid"))
        assertEquals("d'Android Jetpack", de("Android Jetpack"))
        assertEquals("de libsignal", de("libsignal"))
    }

    @Test
    fun `les paragraphes ignorent le BOM, les fins de ligne Windows et l'indentation`() {
        val bom = Char(0xFEFF)
        val crlf = "" + Char(13) + Char(10)
        val texte = "${bom}Copyright 2019$crlf$crlf      Ligne 1$crlf  Ligne 2$crlf$crlf$crlf"
        assertEquals(listOf("Copyright 2019", "Ligne 1 Ligne 2"), paragraphes(texte))
    }

    @Test
    fun `les filets de tirets disparaissent sans couper le paragraphe`() {
        val n = Char(10)
        val texte = "-----${n}SIL OPEN FONT LICENSE${n}-----${n}${n}PREAMBLE"
        assertEquals(listOf("SIL OPEN FONT LICENSE", "PREAMBLE"), paragraphes(texte))
    }
}
