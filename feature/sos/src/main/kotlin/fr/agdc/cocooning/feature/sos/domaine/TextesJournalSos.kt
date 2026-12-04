package fr.agdc.cocooning.feature.sos.domaine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Libellés du journal des alertes (EF-SOS-11) : courts, sans jargon. */
object TextesJournalSos {
    private val jour = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
    private val jourAnnee = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
    private val heure = DateTimeFormatter.ofPattern("HH:mm")

    /** « 14:02 ». */
    fun heure(ms: Long, zone: ZoneId): String = heure.format(Instant.ofEpochMilli(ms).atZone(zone))

    /** « 3 déc., 14:02 », avec l'année si ce n'est pas celle d'aujourd'hui. */
    fun date(ms: Long, zone: ZoneId, aujourdhui: LocalDate = LocalDate.now(zone)): String {
        val quand = Instant.ofEpochMilli(ms).atZone(zone)
        val j = if (quand.year == aujourdhui.year) jour.format(quand) else jourAnnee.format(quand)
        return "$j, ${heure.format(quand)}"
    }

    /** « 45 s », « 12 min », « 1 h 05 ». */
    fun duree(ms: Long): String {
        val secondes = ms / 1_000
        return when {
            secondes < 60 -> "$secondes s"
            secondes < 3_600 -> "${secondes / 60} min"
            else -> "${secondes / 3_600} h %02d".format(Locale.FRENCH, (secondes % 3_600) / 60)
        }
    }

    /** « Envoyée » ou « De Léa ». */
    fun titre(entree: EntreeJournalSos, auteur: String): String = if (entree.emise) "Envoyée" else "De $auteur"

    /** Comment l'alerte a fini, vue de ce téléphone. */
    fun fin(entree: EntreeJournalSos, partenaire: String): String? = when {
        entree.closeLe != null -> "Close par toi"
        entree.raisonFin == RaisonFin.Essai -> "Essai arrêté"
        entree.raisonFin == RaisonFin.Partenaire -> "Close par $partenaire"
        entree.raisonFin == RaisonFin.Phrase -> "Phrase de sauvegarde"
        entree.raisonFin == RaisonFin.Repli -> "Arrêt auto"
        entree.finLe != null -> "Terminée"
        else -> null
    }

    /** Une étape de l'alerte : heure et libellé. */
    data class Etape(val ms: Long, val libelle: String)

    /** Les étapes connues, dans l'ordre. */
    fun etapes(entree: EntreeJournalSos, partenaire: String): List<Etape> = buildList {
        add(Etape(entree.declencheeLe, "Déclenchée"))
        if (entree.emise) {
            entree.recueLe?.let { add(Etape(it, "Reçue par $partenaire")) }
            entree.vueLe?.let { add(Etape(it, "Vue par $partenaire")) }
        } else {
            entree.recueLe?.let { add(Etape(it, "Reçue")) }
            entree.vueLe?.let { add(Etape(it, "Vue")) }
        }
        val finale = entree.closeLe ?: entree.finLe
        if (finale != null) add(Etape(finale, fin(entree, partenaire) ?: "Terminée"))
    }.sortedBy { it.ms }
}
