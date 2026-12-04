package fr.agdc.cocooning.core.agenda.ics

import fr.agdc.cocooning.core.agenda.domaine.CouleurEvenement
import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.Frequence
import fr.agdc.cocooning.core.agenda.domaine.Horaire
import fr.agdc.cocooning.core.agenda.domaine.Participants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class IcsTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val horodatage = Instant.parse("2026-12-04T08:00:00Z")

    private fun evenement(
        id: String = "0b6d1f5e-3a1c-4c58-9d55-6a1f2f1b7c10",
        titre: String = "Dentiste",
        lieu: String = "",
        horaire: Horaire = Horaire.heures(LocalDateTime.of(2026, 12, 10, 14, 30), LocalDateTime.of(2026, 12, 10, 15, 0), paris),
        frequence: Frequence = Frequence.Aucune,
        rappel: Int? = null,
        prive: Boolean = false,
    ) = Evenement(id, titre, lieu, horaire, frequence, rappel, CouleurEvenement.parDefaut, listOf(Participants.TOUS), prive, "y", "y", 0)

    private fun lire(texte: String, zone: ZoneId = paris): ResultatIcs.Lu = AnalyseurIcs.analyser(texte, zone) as ResultatIcs.Lu

    private fun calendrier(vararg lignes: String) = (listOf("BEGIN:VCALENDAR", "VERSION:2.0") + lignes + "END:VCALENDAR").joinToString("\r\n")

    @Test
    fun `aller et retour garde tout ce que Cocooning sait representer`() {
        val origine = listOf(
            evenement(lieu = "Cabinet, 2e étage; porte B", rappel = 60, frequence = Frequence.Hebdomadaire),
            evenement(
                id = "7f1c2a9e-1111-4c58-9d55-6a1f2f1b7c10",
                titre = "Vacances à Noël",
                horaire = Horaire.journees(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 27), paris),
                rappel = 24 * 60,
                frequence = Frequence.Annuelle,
            ),
        )
        val texte = GenerateurIcs.generer(origine, horodatage)
        val relus = lire(texte).evenements.associateBy { it.id }
        assertEquals(2, relus.size)
        origine.forEach { e ->
            val r = relus.getValue(e.id)
            assertEquals(e.titre, r.brouillon.titre)
            assertEquals(e.lieu, r.brouillon.lieu)
            assertEquals(e.horaire, r.brouillon.horaire)
            assertEquals(e.frequence, r.brouillon.frequence)
            assertEquals(e.rappelMinutes, r.brouillon.rappelMinutes)
            assertTrue(r.avertissements.isEmpty())
        }
    }

    @Test
    fun `journee entiere - DTEND exclu et rappel compte depuis 9 h`() {
        val e = evenement(horaire = Horaire.journees(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 24), paris), rappel = 10)
        val texte = GenerateurIcs.generer(listOf(e), horodatage)
        assertTrue(texte.contains("DTSTART;VALUE=DATE:20261224\r\n"))
        assertTrue(texte.contains("DTEND;VALUE=DATE:20261225\r\n"))
        assertTrue(texte.contains("TRIGGER:PT8H50M\r\n"))
        assertFalse(texte.contains("VTIMEZONE"))
    }

    @Test
    fun `fuseau - TZID et VTIMEZONE avec heure d'ete`() {
        val texte = GenerateurIcs.generer(listOf(evenement()), horodatage)
        assertTrue(texte.contains("DTSTART;TZID=Europe/Paris:20261210T143000\r\n"))
        assertTrue(texte.contains("BEGIN:VTIMEZONE\r\nTZID:Europe/Paris\r\n"))
        assertTrue(texte.contains("RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=-1SU"))
        assertTrue(texte.contains("TZOFFSETFROM:+0100\r\nTZOFFSETTO:+0200"))
    }

    @Test
    fun `fuseau - UTC ramene au telephone, TZID garde, Outlook reconnu, inconnu signale`() {
        val utc = lire(calendrier("BEGIN:VEVENT", "UID:a", "SUMMARY:A", "DTSTART:20260710T120000Z", "DTEND:20260710T130000Z", "END:VEVENT"))
        assertEquals(Horaire("2026-07-10T14:00", "2026-07-10T15:00", false, "Europe/Paris"), utc.evenements.single().brouillon.horaire)

        val ny = lire(calendrier("BEGIN:VEVENT", "UID:b", "SUMMARY:B", "DTSTART;TZID=\"America/New_York\":20261210T090000", "DURATION:PT1H30M", "END:VEVENT"))
        assertEquals(Horaire("2026-12-10T09:00", "2026-12-10T10:30", false, "America/New_York"), ny.evenements.single().brouillon.horaire)

        val outlook = lire(calendrier("BEGIN:VEVENT", "UID:c", "SUMMARY:C", "DTSTART;TZID=Romance Standard Time:20261210T090000", "END:VEVENT"))
        assertEquals("Europe/Paris", outlook.evenements.single().brouillon.horaire.fuseau)

        val inconnu = lire(calendrier("BEGIN:VEVENT", "UID:d", "SUMMARY:D", "DTSTART;TZID=Planete Mars:20261210T090000", "END:VEVENT"))
        assertEquals(setOf(AvertissementIcs.Fuseau), inconnu.evenements.single().avertissements)
        assertEquals("2026-12-10T09:00", inconnu.evenements.single().brouillon.horaire.debut)
    }

    @Test
    fun `repetition - simple reprise, complexe signalee`() {
        fun avec(rrule: String) = lire(
            calendrier("BEGIN:VEVENT", "UID:r", "SUMMARY:R", "DTSTART;VALUE=DATE:20261203", "RRULE:$rrule", "END:VEVENT"),
        ).evenements.single()
        assertEquals(Frequence.Hebdomadaire, avec("FREQ=WEEKLY;BYDAY=TH;WKST=MO").brouillon.frequence)
        assertEquals(Frequence.Mensuelle, avec("FREQ=MONTHLY;BYMONTHDAY=3").brouillon.frequence)
        listOf("FREQ=WEEKLY;COUNT=4", "FREQ=DAILY;INTERVAL=2", "FREQ=WEEKLY;BYDAY=MO,TH", "FREQ=MONTHLY;UNTIL=20270101").forEach { r ->
            val e = avec(r)
            assertEquals(r, Frequence.Aucune, e.brouillon.frequence)
            assertEquals(r, setOf(AvertissementIcs.Repetition), e.avertissements)
        }
    }

    @Test
    fun `accents, echappements et lignes longues pliees`() {
        val titre = "Réunion « école » : goûter, déguisements; et café ☕ " + "é".repeat(80)
        val texte = GenerateurIcs.generer(listOf(evenement(titre = titre, lieu = "Ligne 1\nLigne 2")), horodatage)
        texte.split("\r\n").forEach { ligne -> assertTrue(ligne, ligne.toByteArray(Charsets.UTF_8).size <= 75) }
        assertTrue(LignesIcs.deplier(texte).joinToString("").contains("""goûter\, déguisements\; et"""))
        val relu = lire(texte).evenements.single().brouillon
        assertEquals(titre.trim(), relu.titre)
        assertEquals("Ligne 1\nLigne 2", relu.lieu)
    }

    @Test
    fun `pliage ne coupe jamais un caractere`() {
        val ligne = "SUMMARY:" + "😀".repeat(40)
        val plie = LignesIcs.plier(ligne)
        assertEquals(ligne, LignesIcs.deplier(plie).single())
        plie.split("\r\n").forEach { assertTrue(it.toByteArray(Charsets.UTF_8).size <= 75) }
    }

    @Test
    fun `fichier tolerant - LF seuls, minuscules, BOM`() {
        val texte = "\uFEFFbegin:vcalendar\nbegin:vevent\nuid:x\nsummary:Pique\n -nique\ndtstart;value=date:20261212\nend:vevent\nend:vcalendar\n"
        val e = lire(texte).evenements.single()
        assertEquals("Pique-nique", e.brouillon.titre)
        assertTrue(e.brouillon.horaire.journee)
    }

    @Test
    fun `ignores - annule, exception de serie, sans date, doublons d'UID fusionnes`() {
        val lu = lire(
            calendrier(
                "BEGIN:VEVENT", "UID:1", "SUMMARY:Ok", "DTSTART;VALUE=DATE:20261201", "END:VEVENT",
                "BEGIN:VEVENT", "UID:1", "SUMMARY:Ok bis", "DTSTART;VALUE=DATE:20261201", "END:VEVENT",
                "BEGIN:VEVENT", "UID:2", "SUMMARY:Annulé", "STATUS:CANCELLED", "DTSTART;VALUE=DATE:20261201", "END:VEVENT",
                "BEGIN:VEVENT", "UID:1", "RECURRENCE-ID;VALUE=DATE:20261208", "DTSTART;VALUE=DATE:20261209", "END:VEVENT",
                "BEGIN:VEVENT", "UID:3", "SUMMARY:Sans date", "END:VEVENT",
            ),
        )
        assertEquals("Ok bis", lu.evenements.single().brouillon.titre)
        assertEquals(4, lu.ignores)
    }

    @Test
    fun `erreurs claires`() {
        assertEquals(ResultatIcs.Echec(ErreurIcs.PasUnCalendrier), AnalyseurIcs.analyser("BEGIN:VCARD\nFN:Myla\nEND:VCARD", paris))
        assertEquals(ResultatIcs.Echec(ErreurIcs.Vide), AnalyseurIcs.analyser(calendrier(), paris))
        assertEquals(ResultatIcs.Echec(ErreurIcs.TropGros), AnalyseurIcs.analyser("x".repeat(AnalyseurIcs.TAILLE_MAX + 1), paris))
    }

    @Test
    fun `UID - un export Cocooning garde son identifiant, un autre UID donne toujours le meme`() {
        val id = "0b6d1f5e-3a1c-4c58-9d55-6a1f2f1b7c10"
        assertEquals(id, IdentifiantsIcs.idDepuisUid(IdentifiantsIcs.uid(id)))
        assertEquals(IdentifiantsIcs.idDepuisUid("abc@google.com"), IdentifiantsIcs.idDepuisUid("abc@google.com"))
        assertFalse(IdentifiantsIcs.idDepuisUid("abc@google.com") == IdentifiantsIcs.idDepuisUid("abd@google.com"))
    }

    @Test
    fun `rappels - arrondis au delai propose, apres le debut ignore`() {
        fun rappel(trigger: String, date: String = "DTSTART:20261210T100000") = lire(
            calendrier("BEGIN:VEVENT", "UID:t", "SUMMARY:T", date, "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:$trigger", "END:VALARM", "END:VEVENT"),
        ).evenements.single().brouillon.rappelMinutes
        assertEquals(10, rappel("-PT15M"))
        assertEquals(60, rappel("-PT2H"))
        assertEquals(24 * 60, rappel("-P1D"))
        assertNull(rappel("PT5M"))
        assertEquals(24 * 60, rappel("-PT15H", "DTSTART;VALUE=DATE:20261210"))
    }

    @Test
    fun `durees iCalendar`() {
        assertEquals("-PT10M", LignesIcs.duree(-10))
        assertEquals("PT8H50M", LignesIcs.duree(530))
        assertEquals("-P1D", LignesIcs.duree(-1440))
        assertEquals("PT0M", LignesIcs.duree(0))
        assertEquals(-10080L, LignesIcs.dureeMinutes("-P1W"))
        assertNull(LignesIcs.dureeMinutes("demain"))
    }

    @Test
    fun `prive marque CLASS PRIVATE, sans participants ni auteur`() {
        val texte = GenerateurIcs.generer(listOf(evenement(prive = true)), horodatage)
        assertTrue(texte.contains("CLASS:PRIVATE"))
        assertFalse(texte.contains("ATTENDEE") || texte.contains("ORGANIZER"))
    }
}
