package fr.agdc.cocooning.feature.calendrier

import fr.agdc.cocooning.core.agenda.domaine.Horaire
import fr.agdc.cocooning.core.agenda.domaine.Participants
import fr.agdc.cocooning.core.agenda.domaine.Occurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class CalendrierFeatureTest {
    private val jeudi = LocalDate.of(2026, 12, 3)

    @Test
    fun `fenetres des quatre vues`() {
        val (deMois, aMois) = Position(VueCalendrier.Mois, jeudi).fenetre(jeudi)
        assertEquals(LocalDate.of(2026, 11, 30), deMois)
        assertEquals(DayOfWeek.MONDAY, deMois.dayOfWeek)
        assertEquals(42, java.time.temporal.ChronoUnit.DAYS.between(deMois, aMois))

        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2026, 12, 7), Position(VueCalendrier.Semaine, jeudi).fenetre(jeudi))
        assertEquals(jeudi to jeudi.plusDays(1), Position(VueCalendrier.Jour, jeudi).fenetre(jeudi))
        assertEquals(jeudi to jeudi.plusDays(60), Position(VueCalendrier.Liste, jeudi.plusMonths(3)).fenetre(jeudi))
    }

    @Test
    fun `navigation par periode`() {
        assertEquals(LocalDate.of(2027, 1, 1), Position(VueCalendrier.Mois, jeudi).suivante(1).jour)
        assertEquals(jeudi.minusWeeks(1), Position(VueCalendrier.Semaine, jeudi).suivante(-1).jour)
        assertEquals(jeudi.plusDays(1), Position(VueCalendrier.Jour, jeudi).suivante(1).jour)
    }

    @Test
    fun `saisie - changer le debut garde la duree, controles`() {
        val s = SaisieEvenement(titre = "Dentiste", premierJour = jeudi, heureDebut = LocalTime.of(14, 0), heureFin = LocalTime.of(15, 30))
        val decalee = s.avecDebut(jeudi.plusDays(1), LocalTime.of(23, 0))
        assertEquals(jeudi.plusDays(2), decalee.dernierJour)
        assertEquals(LocalTime.of(0, 30), decalee.heureFin)
        assertNull(s.probleme)
        assertEquals("Titre manquant", s.copy(titre = " ").probleme)
        assertEquals("Fin avant le début", s.copy(heureFin = LocalTime.of(13, 0)).probleme)
    }

    @Test
    fun `saisie - aller et retour par un brouillon`() {
        val zone = ZoneId.of("Europe/Paris")
        val s = SaisieEvenement(titre = "Vacances", journee = true, premierJour = jeudi, dernierJour = jeudi.plusDays(3))
        val b = s.versBrouillon(zone)
        assertEquals(Horaire.journees(jeudi, jeudi.plusDays(3), zone), b.horaire)
    }

    @Test
    fun `pour qui, du point de vue de ce telephone`() {
        val alex = Membre("m", "Alex")
        assertEquals("Nous deux", libelleParticipants(listOf(Participants.TOUS), "y", alex))
        assertEquals("Moi", libelleParticipants(listOf("y"), "y", alex))
        assertEquals("Alex", libelleParticipants(listOf("m"), "y", alex))
        assertNull(libelleParticipants(emptyList(), "y", alex))
    }

    @Test
    fun `horaires lisibles`() {
        val occ = Occurrence("a", "a", "Soirée", "", LocalDateTime.of(2026, 12, 3, 20, 0), LocalDateTime.of(2026, 12, 4, 1, 0), false, 0)
        assertEquals("Dès 20 h", TextesCalendrier.horaire(occ, jeudi))
        assertEquals("Jusqu'à 1 h", TextesCalendrier.horaire(occ, jeudi.plusDays(1)))
        assertEquals("20 h à minuit", TextesCalendrier.horaire(occ.copy(fin = jeudi.plusDays(1).atStartOfDay()), jeudi))
        assertEquals("Aujourd'hui", TextesCalendrier.jourRelatif(jeudi, jeudi))
        assertTrue(TextesCalendrier.mois(jeudi).startsWith("Décembre"))
    }
}
