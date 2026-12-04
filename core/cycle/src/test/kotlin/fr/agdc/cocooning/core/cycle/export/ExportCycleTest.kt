package fr.agdc.cocooning.core.cycle.export

import fr.agdc.cocooning.core.cycle.domaine.Antidouleur
import fr.agdc.cocooning.core.cycle.domaine.Concentration
import fr.agdc.cocooning.core.cycle.domaine.CycleSaisi
import fr.agdc.cocooning.core.cycle.domaine.Emotion
import fr.agdc.cocooning.core.cycle.domaine.Flux
import fr.agdc.cocooning.core.cycle.domaine.Humeur
import fr.agdc.cocooning.core.cycle.domaine.Journee
import fr.agdc.cocooning.core.cycle.domaine.SigneCorps
import fr.agdc.cocooning.core.cycle.domaine.Sommeil
import fr.agdc.cocooning.core.cycle.domaine.TestLh
import fr.agdc.cocooning.core.cycle.domaine.ZoneDouleur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExportCycleTest {

    private val aujourdhui = LocalDate.of(2026, 12, 1)
    private val le = aujourdhui.atTime(9, 30)

    private fun d(mois: Int, jour: Int, annee: Int = 2026) = LocalDate.of(annee, mois, jour)

    /** Cycles de 28, 30, 70 (début oublié), 26 jours, puis le cycle en cours. */
    private val historique = listOf(
        CycleSaisi(1, d(4, 1), d(4, 5)),
        CycleSaisi(2, d(4, 29), d(5, 4)),
        CycleSaisi(3, d(5, 29), d(6, 2)),
        CycleSaisi(4, d(8, 7), null),
        CycleSaisi(5, d(9, 2), d(9, 7)),
        CycleSaisi(6, d(11, 20), d(11, 24)),
    )

    @Test
    fun `le resume exclut le cycle en cours et les durees improbables`() {
        val c = ExportCycle.preparer(historique, emptyList(), PeriodeExport.Tout, aujourdhui, le)
        val r = c.resume
        assertEquals(6, r.cycles)
        assertEquals(5, r.cyclesComplets)
        // Retenus : 28, 30, 26. Les durées de 70 et 79 jours (règles non saisies) sont exclues.
        assertEquals(listOf(28, 30, 70, 26, 79, null), c.cycles.map { it.dureeCycle })
        assertEquals(28.0, r.dureeMoyenne!!, 0.0)
        assertEquals(26, r.plusCourt)
        assertEquals(30, r.plusLong)
        // Règles : 5, 6, 5, (non notée), 6, 5.
        assertEquals(listOf(5, 6, 5, null, 6, 5), c.cycles.map { it.dureeRegles })
        assertEquals(5.4, r.dureeMoyenneRegles!!, 0.0)
    }

    @Test
    fun `sans cycle complet les durees sont nulles`() {
        val r = ExportCycle.resumer(listOf(LigneCycle(d(11, 20), null, null)))
        assertEquals(1, r.cycles)
        assertEquals(0, r.cyclesComplets)
        assertNull(r.dureeMoyenne)
        assertNull(r.plusCourt)
        assertNull(r.plusLong)
        assertNull(r.dureeMoyenneRegles)
    }

    @Test
    fun `la periode filtre cycles et jours mais garde la duree jusqu'au cycle suivant`() {
        val journees = listOf(
            Journee(d(8, 30), flux = Flux.Leger),
            Journee(d(9, 2), flux = Flux.Abondant),
            Journee(d(11, 21), intensiteDouleur = 4),
        )
        val c = ExportCycle.preparer(historique, journees, PeriodeExport.TroisMois, aujourdhui, le)
        assertEquals(d(9, 2), c.du)
        assertEquals(listOf(d(9, 2), d(11, 20)), c.cycles.map { it.debut })
        assertEquals(79, c.cycles.first().dureeCycle)
        assertEquals(listOf(d(9, 2), d(11, 21)), c.jours.map { it.date })

        val six = ExportCycle.preparer(historique, journees, PeriodeExport.SixMois, aujourdhui, le)
        assertEquals(d(6, 2), six.du)
        assertEquals(3, six.cycles.size)

        val douze = ExportCycle.preparer(historique, journees, PeriodeExport.DouzeMois, aujourdhui, le)
        assertEquals(d(12, 2, 2025), douze.du)
        assertEquals(6, douze.cycles.size)
    }

    @Test
    fun `tout commence a la premiere donnee`() {
        val journees = listOf(Journee(d(3, 20), intensiteDouleur = 2))
        assertEquals(d(3, 20), ExportCycle.preparer(historique, journees, PeriodeExport.Tout, aujourdhui, le).du)
        assertEquals(d(4, 1), ExportCycle.preparer(historique, emptyList(), PeriodeExport.Tout, aujourdhui, le).du)
    }

    @Test
    fun `les donnees exclues ne sont pas dans les jours`() {
        val journees = listOf(
            // Rien de médical : jour absent.
            Journee(d(11, 25), humeur = Humeur.Mal, emotions = setOf(Emotion.Triste), besoins = setOf("besoin.calin"), sommeil = Sommeil.Mal, energie = 2),
            // Libido seule : jour absent.
            Journee(d(11, 26), corps = setOf(SigneCorps.Libido)),
            Journee(
                d(11, 21),
                humeur = Humeur.Mal,
                flux = Flux.TresAbondant,
                caillots = true,
                intensiteDouleur = 7,
                antidouleur = Antidouleur.Non,
                douleurs = setOf(ZoneDouleur.Ventre, ZoneDouleur.Dos),
                corps = setOf(SigneCorps.Libido, SigneCorps.Nausees),
                concentration = Concentration.Oui,
                testLh = TestLh.Negatif,
            ),
        )
        val c = ExportCycle.preparer(historique, journees, PeriodeExport.TroisMois, aujourdhui, le)
        assertEquals(1, c.jours.size)
        val j = c.jours.single()
        assertEquals(2, j.jourCycle)
        assertNull(j.humeur)
        assertEquals(listOf("Douleur au ventre", "Douleur au dos", "Nausées", "Mal à se concentrer"), j.symptomes)
        assertEquals("Très abondant, caillots", ExportCycle.flux(j))
        assertEquals("test LH négatif", ExportCycle.ovulation(j))
        assertTrue(c.avecAntidouleur)
        assertTrue(c.avecSignesOvulation)
    }

    @Test
    fun `l'humeur n'entre que si madame la demande`() {
        val journees = listOf(Journee(d(11, 25), humeur = Humeur.Bien))
        assertTrue(ExportCycle.preparer(historique, journees, PeriodeExport.TroisMois, aujourdhui, le).jours.isEmpty())
        val avec = ExportCycle.preparer(historique, journees, PeriodeExport.TroisMois, aujourdhui, le, avecHumeur = true)
        assertEquals(Humeur.Bien, avec.jours.single().humeur)
    }

    @Test
    fun `un jour avant le premier cycle n'a pas de jour de cycle`() {
        val c = ExportCycle.preparer(historique, listOf(Journee(d(3, 20), intensiteDouleur = 3)), PeriodeExport.Tout, aujourdhui, le)
        assertNull(c.jours.single().jourCycle)
    }

    @Test
    fun `sans donnee l'export est vide`() {
        val c = ExportCycle.preparer(emptyList(), emptyList(), PeriodeExport.SixMois, aujourdhui, le)
        assertTrue(c.vide)
        assertFalse(c.avecSignesOvulation)
    }

    @Test
    fun `le nom du fichier ne contient ni prenom ni donnee`() {
        assertEquals("suivi-cycle-2026-12-01.pdf", ExportCycle.nomFichier(FormatExport.Pdf, aujourdhui))
        assertEquals("suivi-cycle-2026-12-01.csv", ExportCycle.nomFichier(FormatExport.Csv, aujourdhui))
    }

    @Test
    fun `formats francais`() {
        assertEquals("36,55 °C", ExportCycle.temperature(3655))
        assertEquals("36,05 °C", ExportCycle.temperature(3605))
        assertEquals("28", ExportCycle.nombre(28.0))
        assertEquals("5,4", ExportCycle.nombre(5.4))
        assertEquals("01/12/2026 à 09:30", ExportCycle.generation(le))
    }
}
