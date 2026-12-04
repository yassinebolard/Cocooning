package fr.agdc.cocooning.feature.accueil

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Mise en forme des dates et heures de l'accueil, en français. Espaces insécables autour de « h ». */

private val Francais: Locale = Locale.FRENCH
private val JourComplet = DateTimeFormatter.ofPattern("EEEE d MMMM", Francais)
private val JourMois = DateTimeFormatter.ofPattern("d MMMM", Francais)

/** « Vendredi 27 novembre ». */
internal fun jourComplet(date: LocalDate): String =
    JourComplet.format(date).replaceFirstChar { it.titlecase(Francais) }

/** « 8 h 12 », « 19 h 30 », « 9 h ». */
internal fun heure(h: LocalTime): String =
    if (h.minute == 0) "${h.hour} h" else "${h.hour} h %02d".format(h.minute)

/** « entre le 3 et le 6 décembre », ou « entre le 30 novembre et le 2 décembre ». */
internal fun fourchette(plage: ClosedRange<LocalDate>): String {
    val debut = plage.start
    val fin = plage.endInclusive
    val texteDebut = if (debut.month == fin.month) debut.dayOfMonth.toString() else JourMois.format(debut)
    return "entre le $texteDebut et le ${JourMois.format(fin)}"
}

/** « Aujourd'hui », « Demain » ou « Samedi 28 novembre ». */
internal fun jourRelatif(jour: LocalDate, aujourdhui: LocalDate): String = when (jour) {
    aujourdhui -> "Aujourd'hui"
    aujourdhui.plusDays(1) -> "Demain"
    else -> jourComplet(jour)
}

/**
 * Une ligne sous le titre de la carte de phase : le titre dit déjà la phase et le jour, le
 * bouton dit quoi faire. Toute prévision est dite estimée (risque R5).
 */
internal fun texteCycle(cycle: ResumeCycle.Suivi): String = when {
    cycle.reglesEnCours -> "Règles en cours"
    cycle.joursDeRetard > 0 -> "Règles attendues, pas encore indiquées"
    cycle.finOubliee -> "Fin des règles non indiquée"
    else -> "Prochaines règles estimées ${fourchette(cycle.prochainesRegles)}"
}


/** Titre de la carte chez monsieur : « Alex, phase lutéale », ou le prénom seul sans phase partagée. */
internal fun titrePartage(partage: ResumeCycle.Partage): String =
    partage.phase?.let { "${partage.prenom}, ${it.nom.replaceFirstChar { c -> c.lowercase(Francais) }}" } ?: partage.prenom

/** Ligne sous le titre chez monsieur : seulement les règles qu'elle partage, toujours estimées. */
internal fun textePartage(partage: ResumeCycle.Partage): String? = when {
    partage.reglesImminentes -> "Règles attendues d'un jour à l'autre"
    partage.prochainesRegles != null -> "Prochaines règles estimées ${fourchette(partage.prochainesRegles)}"
    else -> null
}

/** « 2 à 5 j », « 3 j » : l'écart en jours jusqu'à une fourchette, jamais négatif. */
internal fun dansJours(plage: ClosedRange<LocalDate>, aujourdhui: LocalDate): String {
    val debut = ChronoUnit.DAYS.between(aujourdhui, plage.start).coerceAtLeast(0)
    val fin = ChronoUnit.DAYS.between(aujourdhui, plage.endInclusive).coerceAtLeast(0)
    return if (debut == fin) "$debut j" else "$debut à $fin j"
}

/**
 * Pastille des règles sur l'accueil, en deux ou trois mots : « dans 2 à 5 j », « en cours »,
 * « attendues », « fin à noter ». La phrase entière ([texteCycle]) reste pour TalkBack.
 */
internal fun pastilleCycle(cycle: ResumeCycle.Suivi, aujourdhui: LocalDate): String = when {
    cycle.reglesEnCours -> "en cours"
    cycle.joursDeRetard > 0 -> "attendues"
    cycle.finOubliee -> "fin à noter"
    !aujourdhui.isBefore(cycle.prochainesRegles.start) -> "attendues"
    else -> "dans ${dansJours(cycle.prochainesRegles, aujourdhui)}"
}

/** Pastille chez le partenaire : « dans 3 à 6 j » ou « d'un jour à l'autre », nul sans règles partagées. */
internal fun pastillePartage(partage: ResumeCycle.Partage, aujourdhui: LocalDate): String? = when {
    partage.reglesImminentes -> "d'un jour à l'autre"
    partage.prochainesRegles != null -> "dans ${dansJours(partage.prochainesRegles, aujourdhui)}"
    else -> null
}
