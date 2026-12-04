package fr.agdc.cocooning.feature.sos

import fr.agdc.cocooning.feature.sos.domaine.AlerteEmise
import fr.agdc.cocooning.feature.sos.domaine.AlerteRecueSos
import fr.agdc.cocooning.feature.sos.domaine.DureesSos
import fr.agdc.cocooning.feature.sos.domaine.EtatSos
import fr.agdc.cocooning.feature.sos.domaine.JournalSos
import fr.agdc.cocooning.feature.sos.domaine.PointSos
import fr.agdc.cocooning.feature.sos.domaine.RaisonFin
import fr.agdc.cocooning.feature.sos.domaine.ReglesJournalSos
import fr.agdc.cocooning.feature.sos.domaine.TextesJournalSos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class JournalSosTest {
    private val t0 = 1_800_000_000_000L

    private fun point(i: Int) = PointSos(45.0 + i / 1000.0, 4.0, 10f, t0 + i * 10_000L)

    private fun emise(fin: Long? = null, arret: Long? = null, derniere: PointSos? = null) =
        AlerteEmise(id = "e1", test = true, declencheeLe = t0, finLe = fin, arretDemandeLe = arret, derniere = derniere, raisonFin = fin?.let { RaisonFin.Essai })

    private fun recue(derniere: PointSos? = null, fin: Long? = null) =
        AlerteRecueSos(id = "r1", auteur = "lea", test = false, declencheeLe = t0, recueLe = t0 + 500, sonne = true, derniere = derniere, termineeLe = fin)

    @Test
    fun `une alerte emise en cours n'apparait pas, meme cachee par Arreter`() {
        var j = ReglesJournalSos.noter(JournalSos(), EtatSos(emise = emise(derniere = point(0))))
        j = ReglesJournalSos.noter(j, EtatSos(emise = emise(arret = t0 + 5_000, derniere = point(1))))
        assertTrue(j.entrees.isEmpty())
        assertEquals(2, j.tracesEnCours["e1"]?.size)
    }

    @Test
    fun `a sa fin, l'alerte emise entre au journal avec toute sa trace`() {
        var j = ReglesJournalSos.noter(JournalSos(), EtatSos(emise = emise(derniere = point(0))))
        j = ReglesJournalSos.noter(j, EtatSos(emise = emise(derniere = point(1))))
        j = ReglesJournalSos.noter(j, EtatSos(emise = emise(fin = t0 + 60_000, derniere = point(2))))
        val e = j.entrees.single()
        assertTrue(e.emise)
        assertEquals(listOf(point(0), point(1), point(2)), e.positions)
        assertEquals(RaisonFin.Essai, e.raisonFin)
        assertTrue(j.tracesEnCours.isEmpty())
        // L'état effacé ensuite (emise = null) ne retire rien.
        assertEquals(j, ReglesJournalSos.noter(j, EtatSos()))
    }

    @Test
    fun `une alerte recue garde ses positions et survit a sa fermeture`() {
        var j = ReglesJournalSos.noter(JournalSos(), EtatSos(recues = listOf(recue(point(0)))))
        j = ReglesJournalSos.noter(j, EtatSos(recues = listOf(recue(point(1)).copy(vueLe = t0 + 2_000))))
        j = ReglesJournalSos.noter(j, EtatSos(recues = listOf(recue(point(1), fin = t0 + 30_000))))
        j = ReglesJournalSos.noter(j, EtatSos())
        val r = j.entrees.single()
        assertEquals("lea", r.auteur)
        assertEquals(listOf(point(0), point(1)), r.positions)
        assertEquals(t0 + 2_000, r.vueLe)
        assertEquals(30_000L, r.dureeMs)
    }

    @Test
    fun `rien de change rend le meme journal`() {
        val j = ReglesJournalSos.noter(JournalSos(), EtatSos(recues = listOf(recue(point(0)))))
        assertSame(j, ReglesJournalSos.noter(j, EtatSos(recues = listOf(recue(point(0))))))
    }

    @Test
    fun `effacer retire une alerte finie et elle ne revient pas`() {
        val etat = EtatSos(recues = listOf(recue(point(0), fin = t0 + 1_000)))
        val j = ReglesJournalSos.noter(JournalSos(), etat)
        val apres = ReglesJournalSos.effacer(j, "r1", t0 + 2_000)
        assertTrue(apres.entrees.isEmpty())
        assertTrue(ReglesJournalSos.noter(apres, etat).entrees.isEmpty())
    }

    @Test
    fun `une alerte recue en cours ne s'efface pas`() {
        val j = ReglesJournalSos.noter(JournalSos(), EtatSos(recues = listOf(recue(point(0)))))
        assertEquals(j, ReglesJournalSos.effacer(j, "r1", t0 + 1_000))
        assertEquals(1, ReglesJournalSos.toutEffacer(j, t0 + 1_000).entrees.size)
        // Sans nouvelles au-delà de la durée maximale, elle compte comme finie.
        val tard = t0 + DureesSos.DUREE_MAX_MS + DureesSos.INTERVALLE_CRITIQUE_MS + 1
        assertTrue(ReglesJournalSos.toutEffacer(j, tard).entrees.isEmpty())
    }

    @Test
    fun `le journal garde les alertes les plus recentes`() {
        var j = JournalSos()
        repeat(ReglesJournalSos.ALERTES_MAX + 5) { i ->
            j = ReglesJournalSos.noter(j, EtatSos(recues = listOf(recue().copy(id = "r$i", declencheeLe = t0 + i))))
        }
        assertEquals(ReglesJournalSos.ALERTES_MAX, j.entrees.size)
        assertEquals("r${ReglesJournalSos.ALERTES_MAX + 4}", j.entrees.first().id)
    }

    @Test
    fun `une longue trace est allegee en gardant le premier et le dernier point`() {
        val points = (0..ReglesJournalSos.POINTS_MAX).map(::point)
        val allegee = ReglesJournalSos.alleger(points)
        assertTrue(allegee.size <= ReglesJournalSos.POINTS_MAX)
        assertEquals(points.first(), allegee.first())
        assertEquals(points.last(), allegee.last())
    }

    @Test
    fun `textes du journal`() {
        val zone = ZoneOffset.UTC
        assertEquals("45 s", TextesJournalSos.duree(45_000))
        assertEquals("12 min", TextesJournalSos.duree(12 * 60_000L))
        assertEquals("1 h 05", TextesJournalSos.duree(65 * 60_000L))
        val ms = LocalDate.of(2026, 12, 3).atTime(14, 2).toInstant(zone).toEpochMilli()
        assertEquals("3 déc., 14:02", TextesJournalSos.date(ms, zone, LocalDate.of(2026, 12, 4)))
        assertEquals("3 déc. 2026, 14:02", TextesJournalSos.date(ms, zone, LocalDate.of(2027, 1, 4)))

        val j = ReglesJournalSos.noter(JournalSos(), EtatSos(emise = emise(fin = t0 + 60_000).copy(recueLe = t0 + 1_000, vueLe = t0 + 3_000)))
        val e = j.entrees.single()
        assertEquals("Envoyée", TextesJournalSos.titre(e, "Léa"))
        assertEquals(
            listOf("Déclenchée", "Reçue par Léa", "Vue par Léa", "Essai arrêté"),
            TextesJournalSos.etapes(e, "Léa").map { it.libelle },
        )
        assertNull(TextesJournalSos.fin(ReglesJournalSos.noter(JournalSos(), EtatSos(recues = listOf(recue()))).entrees.single(), "Léa"))
    }
}
