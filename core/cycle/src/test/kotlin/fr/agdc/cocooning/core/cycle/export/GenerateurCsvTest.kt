package fr.agdc.cocooning.core.cycle.export

import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Glaire
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GenerateurCsvTest {

    private val aujourdhui = LocalDate.of(2026, 12, 1)
    private val historique = listOf(
        CycleSaisi(1, LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 7)),
        CycleSaisi(2, LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 4)),
        CycleSaisi(3, LocalDate.of(2026, 11, 28)),
    )
    private val journees = listOf(
        Journee(
            LocalDate.of(2026, 10, 31),
            humeur = Humeur.TresMal,
            emotions = setOf(Emotion.Triste),
            besoins = setOf("besoin.calin", "besoin.chocolat"),
            flux = Flux.Abondant,
            intensiteDouleur = 8,
            antidouleur = Antidouleur.Non,
            douleurs = setOf(ZoneDouleur.Ventre),
            corps = setOf(SigneCorps.Libido, SigneCorps.Ballonnements),
        ),
        Journee(LocalDate.of(2026, 11, 14), temperature = 3672, glaire = Glaire.Filante),
    )

    private fun csv(avecHumeur: Boolean = false, prenom: String = ""): String = GenerateurCsv.generer(
        ExportCycle.preparer(historique, journees, PeriodeExport.TroisMois, aujourdhui, aujourdhui.atTime(8, 5), avecHumeur, prenom),
    )

    @Test
    fun `utf8 avec BOM, point-virgule, CRLF et dates francaises`() {
        val texte = csv()
        assertTrue(texte.startsWith("﻿"))
        assertTrue(texte.startsWith("﻿Suivi du cycle\r\n"))
        assertTrue(texte.contains("\r\nPériode;02/09/2026 au 01/12/2026\r\n"))
        assertTrue(texte.contains("\r\nDébut des règles;Durée des règles (jours);Durée du cycle (jours)\r\n"))
        assertTrue(texte.contains("\r\n03/10/2026;5;28\r\n"))
        assertTrue(texte.contains("\r\n28/11/2026;;en cours\r\n"))
        assertTrue(texte.contains("\r\n31/10/2026;J1;Abondant;8;Douleur au ventre, Ballonnements;Pas calmée;;;\r\n"))
        assertTrue(texte.contains("\r\n14/11/2026;J15;;;;;36,72 °C;Filante;\r\n"))
        assertTrue(texte.contains("Généré le;01/12/2026 à 08:05"))
        assertTrue(texte.trimEnd().endsWith(ExportCycle.PIED_DE_PAGE))
        // Pas de retour à la ligne nu.
        assertFalse(Regex("[^\r]\n").containsMatchIn(texte))
        // Encodage : les accents passent en UTF-8.
        val octets = texte.toByteArray(Charsets.UTF_8)
        assertEquals(0xEF.toByte(), octets[0])
        assertEquals(0xBB.toByte(), octets[1])
        assertEquals(0xBF.toByte(), octets[2])
    }

    @Test
    fun `les donnees exclues sont absentes`() {
        val texte = csv()
        listOf("besoin", "calin", "chocolat", "Triste", "Libido", "Très mal", "Humeur", "Prénom").forEach {
            assertFalse("« $it » ne doit pas apparaître", texte.contains(it))
        }
    }

    @Test
    fun `humeur et prenom seulement sur demande`() {
        val texte = csv(avecHumeur = true, prenom = "  Alex ")
        assertTrue(texte.contains("\r\nPrénom;Alex\r\n"))
        assertTrue(texte.contains(";Humeur\r\n"))
        assertTrue(texte.contains(";Très mal\r\n"))
        assertFalse(texte.contains("Triste"))
    }

    @Test
    fun `echappement des guillemets, separateurs, retours a la ligne et formules`() {
        assertEquals("simple", GenerateurCsv.echapper("simple"))
        assertEquals("\"a;b\"", GenerateurCsv.echapper("a;b"))
        assertEquals("\"il a dit \"\"non\"\"\"", GenerateurCsv.echapper("il a dit \"non\""))
        assertEquals("\"ligne 1\nligne 2\"", GenerateurCsv.echapper("ligne 1\nligne 2"))
        assertEquals("\"a\r\nb\"", GenerateurCsv.echapper("a\r\nb"))
        assertEquals("'=SOMME(A1)", GenerateurCsv.echapper("=SOMME(A1)"))
        assertEquals("\"'=A;B\"", GenerateurCsv.echapper("=A;B"))
        // Un prénom piégé reste une seule cellule.
        val texte = csv(prenom = "Ma\"ry;\nX")
        assertTrue(texte.contains("\r\nPrénom;\"Ma\"\"ry;\nX\"\r\n"))
    }
}
