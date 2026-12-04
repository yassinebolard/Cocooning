package fr.agdc.cocooning.feature.calendrier

import fr.agdc.cocooning.core.agenda.domaine.FormatsAgenda
import fr.agdc.cocooning.core.agenda.domaine.Occurrence
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Textes du calendrier, en français, sans abréviation lue par TalkBack. */
internal object TextesCalendrier {
    private val francais = Locale.FRENCH

    fun mois(jour: LocalDate): String = jour.format(DateTimeFormatter.ofPattern("MMMM yyyy", francais)).majuscule()

    /** « lundi 30 novembre ». */
    fun jourLong(jour: LocalDate): String = jour.format(DateTimeFormatter.ofPattern("EEEE d MMMM", francais))

    /** « Lun. 30 » pour les vues compactes. */
    fun jourCourt(jour: LocalDate): String =
        "${jour.dayOfWeek.getDisplayName(TextStyle.SHORT, francais).majuscule()} ${jour.dayOfMonth}"

    fun semaine(lundi: LocalDate): String {
        val dimanche = lundi.plusDays(6)
        return if (lundi.month == dimanche.month) {
            "${lundi.dayOfMonth} au ${dimanche.dayOfMonth} ${dimanche.format(DateTimeFormatter.ofPattern("MMMM", francais))}"
        } else {
            "${lundi.format(DateTimeFormatter.ofPattern("d MMM", francais))} au ${dimanche.format(DateTimeFormatter.ofPattern("d MMM", francais))}"
        }
    }

    /** « Aujourd'hui », « Demain » ou « jeudi 3 décembre ». */
    fun jourRelatif(jour: LocalDate, aujourdhui: LocalDate): String = when (jour) {
        aujourdhui -> "Aujourd'hui"
        aujourdhui.plusDays(1) -> "Demain"
        else -> jourLong(jour).majuscule()
    }

    /** Horaire d'une occurrence vue le jour [jour] : « 14 h à 15 h 30 », « Journée », « Jusqu'à 10 h ». */
    fun horaire(occ: Occurrence, jour: LocalDate): String {
        if (occ.journee) return "Journée"
        val commenceCeJour = occ.debut.toLocalDate() == jour
        val finitCeJour = occ.fin.toLocalDate() == jour || (occ.fin.toLocalDate() == jour.plusDays(1) && occ.fin.toLocalTime() == java.time.LocalTime.MIDNIGHT)
        val debut = FormatsAgenda.heure(occ.debut.toLocalTime())
        val fin = FormatsAgenda.heure(occ.fin.toLocalTime())
        return when {
            commenceCeJour && occ.fin == occ.debut -> debut
            commenceCeJour && finitCeJour -> "$debut à ${if (occ.fin.toLocalTime() == java.time.LocalTime.MIDNIGHT) "minuit" else fin}"
            commenceCeJour -> "Dès $debut"
            finitCeJour -> "Jusqu'à $fin"
            else -> "Journée"
        }
    }

    /** « Jeudi 10 décembre, 14 h 30 », « Jeudi 24 décembre au dimanche 27 décembre », vu de [zone]. */
    fun quand(horaire: fr.agdc.cocooning.core.agenda.domaine.Horaire, zone: java.time.ZoneId): String {
        if (horaire.journee) {
            val premier = jourLong(horaire.premierJour).majuscule()
            return if (horaire.dernierJour > horaire.premierJour) "$premier au ${jourLong(horaire.dernierJour)}" else premier
        }
        val debut = horaire.debutDansSonFuseau().withZoneSameInstant(zone).toLocalDateTime()
        return "${jourLong(debut.toLocalDate()).majuscule()}, ${FormatsAgenda.heure(debut.toLocalTime())}"
    }

    private fun String.majuscule() = replaceFirstChar { it.titlecase(francais) }
}
