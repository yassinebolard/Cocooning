package fr.agdc.cocooning.core.agenda.ics

import fr.agdc.cocooning.core.agenda.domaine.Evenement
import fr.agdc.cocooning.core.agenda.domaine.Rappels
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.zone.ZoneOffsetTransitionRule
import java.time.format.TextStyle
import java.util.Locale

/**
 * Export iCalendar (EF-CAL-07, RFC 5545). Un évènement à heures garde le fuseau de son auteur
 * (TZID et VTIMEZONE tirés des règles de Java) : un rendez-vous répété chaque semaine reste à
 * 14 h après le changement d'heure. Rien ne part sur Internet : le texte est rendu à l'appelant.
 *
 * Ni « Pour qui » ni l'auteur ne sont écrits : ce sont des identifiants internes, sans sens hors
 * de Cocooning.
 */
object GenerateurIcs {
    const val PRODID = "-//Cocooning//Calendrier//FR"
    const val TYPE_MIME = "text/calendar"

    fun generer(evenements: List<Evenement>, horodatage: Instant): String {
        val lignes = mutableListOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:$PRODID", "CALSCALE:GREGORIAN", "METHOD:PUBLISH")
        evenements.filterNot { it.horaire.journee }.map { it.horaire.fuseau }.distinct().sorted().forEach { fuseau ->
            lignes += fuseauHoraire(ZoneId.of(fuseau), horodatage)
        }
        evenements.forEach { lignes += evenement(it, horodatage) }
        lignes += "END:VCALENDAR"
        return lignes.joinToString("") { LignesIcs.plier(it) }
    }

    /** « cocooning-2026-12-04.ics ». */
    fun nomFichier(jour: java.time.LocalDate): String = "cocooning-$jour.ics"

    private fun evenement(e: Evenement, horodatage: Instant): List<String> {
        val h = e.horaire
        val l = mutableListOf("BEGIN:VEVENT", "UID:${IdentifiantsIcs.uid(e.id)}", "DTSTAMP:${LignesIcs.heureUtc(horodatage)}")
        if (e.modifieLe > 0) l += "LAST-MODIFIED:${LignesIcs.heureUtc(Instant.ofEpochMilli(e.modifieLe))}"
        l += "SUMMARY:${LignesIcs.echapper(e.titre)}"
        if (e.lieu.isNotBlank()) l += "LOCATION:${LignesIcs.echapper(e.lieu)}"
        if (h.journee) {
            l += "DTSTART;VALUE=DATE:${LignesIcs.jour(h.premierJour)}"
            l += "DTEND;VALUE=DATE:${LignesIcs.jour(maxOf(h.dernierJour, h.premierJour).plusDays(1))}"
        } else {
            l += "DTSTART;TZID=${h.fuseau}:${LignesIcs.heureLocale(LocalDateTime.parse(h.debut))}"
            l += "DTEND;TZID=${h.fuseau}:${LignesIcs.heureLocale(LocalDateTime.parse(h.fin))}"
        }
        e.frequence.rrule?.let { l += "RRULE:$it" }
        if (e.prive) l += "CLASS:PRIVATE"
        e.rappelMinutes?.let { minutes ->
            // Journée entière : Cocooning compte le rappel depuis 9 h, iCalendar depuis minuit.
            val decalage = if (h.journee) Rappels.HEURE_JOURNEE.toSecondOfDay() / 60L - minutes else -minutes.toLong()
            l += listOf("BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:${LignesIcs.echapper(e.titre)}", "TRIGGER:${LignesIcs.duree(decalage)}", "END:VALARM")
        }
        l += "END:VEVENT"
        return l
    }

    /** VTIMEZONE de [zone] : ses règles annuelles actuelles, ou son décalage fixe. */
    internal fun fuseauHoraire(zone: ZoneId, horodatage: Instant): List<String> {
        val regles = zone.rules
        val l = mutableListOf("BEGIN:VTIMEZONE", "TZID:${zone.id}")
        val annuelles = regles.transitionRules
        if (annuelles.isEmpty()) {
            val decalage = LignesIcs.decalage(regles.getOffset(horodatage))
            l += listOf("BEGIN:STANDARD", "DTSTART:19700101T000000", "TZOFFSETFROM:$decalage", "TZOFFSETTO:$decalage", "END:STANDARD")
        } else {
            annuelles.forEach { r ->
                val type = if (r.offsetAfter.totalSeconds > r.standardOffset.totalSeconds) "DAYLIGHT" else "STANDARD"
                l += listOf(
                    "BEGIN:$type",
                    "DTSTART:${LignesIcs.heureLocale(r.createTransition(1970).dateTimeBefore)}",
                    "TZOFFSETFROM:${LignesIcs.decalage(r.offsetBefore)}",
                    "TZOFFSETTO:${LignesIcs.decalage(r.offsetAfter)}",
                    "RRULE:${repetition(r)}",
                    "END:$type",
                )
            }
        }
        l += "END:VTIMEZONE"
        return l
    }

    private fun repetition(r: ZoneOffsetTransitionRule): String {
        val base = "FREQ=YEARLY;BYMONTH=${r.month.value}"
        val jour = r.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)?.take(2)?.uppercase()
        val indicateur = r.dayOfMonthIndicator
        return when {
            jour == null -> "$base;BYMONTHDAY=$indicateur"
            // « Le dernier dimanche » : Java l'écrit « le dimanche à partir du 25 » pour un mois de 31 jours.
            indicateur == -1 || (indicateur > 0 && indicateur + 6 == r.month.maxLength()) -> "$base;BYDAY=-1$jour"
            indicateur > 0 -> "$base;BYDAY=$jour;BYMONTHDAY=${(indicateur..minOf(indicateur + 6, 31)).joinToString(",")}"
            else -> "$base;BYDAY=$jour;BYMONTHDAY=${(indicateur downTo indicateur - 6).joinToString(",")}"
        }
    }
}
