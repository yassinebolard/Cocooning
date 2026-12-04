package fr.agdc.cocooning.core.agenda.domaine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class OccurrencesTest {
    private val paris = ZoneId.of("Europe/Paris")

    private fun evenement(
        horaire: Horaire,
        frequence: Frequence = Frequence.Aucune,
        rappel: Int? = null,
        participants: List<String> = listOf(Participants.TOUS),
    ) = Evenement("e", "Dentiste", "", horaire, frequence, rappel, CouleurEvenement.Ciel, participants, false, "a", "a", 0)

    private fun heures(debut: String, fin: String, zone: ZoneId = paris) =
        Horaire.heures(LocalDateTime.parse(debut), LocalDateTime.parse(fin), zone)

    @Test
    fun `un evenement simple apparait seulement dans sa fenetre`() {
        val e = evenement(heures("2026-12-03T14:30", "2026-12-03T15:30"))
        val jour = LocalDate.parse("2026-12-03")
        assertEquals(1, Occurrences.entre(e, jour.atStartOfDay(), jour.plusDays(1).atStartOfDay(), paris).size)
        assertTrue(Occurrences.entre(e, jour.plusDays(1).atStartOfDay(), jour.plusDays(2).atStartOfDay(), paris).isEmpty())
    }

    @Test
    fun `hebdomadaire, deplie meme loin dans le futur`() {
        val e = evenement(heures("2026-01-05T19:00", "2026-01-05T20:00"), Frequence.Hebdomadaire)
        val de = LocalDateTime.parse("2030-03-01T00:00")
        val liste = Occurrences.entre(e, de, de.plusDays(14), paris)
        assertEquals(2, liste.size)
        assertTrue(liste.all { it.debut.dayOfWeek == DayOfWeek.MONDAY && it.debut.hour == 19 })
    }

    @Test
    fun `mensuel du 31 saute les mois qui n'en ont pas`() {
        val e = evenement(heures("2026-01-31T10:00", "2026-01-31T11:00"), Frequence.Mensuelle)
        val liste = Occurrences.entre(e, LocalDateTime.parse("2026-01-01T00:00"), LocalDateTime.parse("2026-06-01T00:00"), paris)
        assertEquals(listOf(1, 3, 5), liste.map { it.debut.monthValue })
    }

    @Test
    fun `une journee sur plusieurs jours touche chacun de ses jours`() {
        val e = evenement(Horaire.journees(LocalDate.parse("2026-12-24"), LocalDate.parse("2026-12-26"), paris))
        val occ = Occurrences.entre(e, LocalDateTime.parse("2026-12-25T00:00"), LocalDateTime.parse("2026-12-26T00:00"), paris).single()
        assertTrue(occ.journee)
        assertTrue(occ.touche(LocalDate.parse("2026-12-24")) && occ.touche(LocalDate.parse("2026-12-26")))
        assertFalse(occ.touche(LocalDate.parse("2026-12-27")))
    }

    @Test
    fun `l'heure suit le fuseau de l'auteur`() {
        val e = evenement(heures("2026-12-03T14:00", "2026-12-03T15:00", paris))
        val montreal = ZoneId.of("America/Montreal")
        val occ = Occurrences.entre(e, LocalDateTime.parse("2026-12-03T00:00"), LocalDateTime.parse("2026-12-04T00:00"), montreal).single()
        assertEquals(8, occ.debut.hour)
    }

    @Test
    fun `rappels seulement pour les membres concernes, une journee se rappelle depuis 9 h`() {
        val pourMyla = evenement(heures("2026-12-03T14:00", "2026-12-03T15:00"), rappel = 60, participants = listOf("myla"))
        val apres = LocalDateTime.parse("2026-12-03T00:00").atZone(paris).toInstant()
        val jusqua = apres.plusSeconds(86_400)
        assertEquals(1, Rappels.entre(listOf(pourMyla), "myla", apres, jusqua, paris).size)
        assertTrue(Rappels.entre(listOf(pourMyla), "yassine", apres, jusqua, paris).isEmpty())

        val journee = evenement(Horaire.journees(LocalDate.parse("2026-12-04"), LocalDate.parse("2026-12-04"), paris), rappel = 24 * 60)
        val rappel = Rappels.entre(listOf(journee), "yassine", apres, jusqua, paris).single()
        assertEquals(LocalDateTime.parse("2026-12-03T09:00").atZone(paris).toInstant(), rappel.quand)
        assertTrue("déjà notifié", Rappels.entre(listOf(journee), "yassine", rappel.quand, jusqua, paris).isEmpty())
    }

    @Test
    fun `heures a la francaise`() {
        assertEquals("14 h", FormatsAgenda.heure(java.time.LocalTime.of(14, 0)))
        assertEquals("9 h 05", FormatsAgenda.heure(java.time.LocalTime.of(9, 5)))
    }
}
